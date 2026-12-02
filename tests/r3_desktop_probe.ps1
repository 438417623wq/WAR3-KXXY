param(
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [ValidateSet('java','storm')][string]$Backend='java',
    [string]$Map,
    [int]$SnapshotTick=300,
    [int]$TimeoutSeconds=60,
    [switch]$KeepWindowVisible,
    [string[]]$Properties=@('warsmash.diag.startup=true','warsmash.diag.openMainMenuOptions=true')
)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$output=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
if(Test-Path -LiteralPath $output){throw "Evidence directory already exists: $output"}
New-Item -ItemType Directory -Path $output | Out-Null
$ini=Join-Path $root 'diagnostics/campaign-crash/desktop-run/probe.ini'
Copy-Item -LiteralPath $ini -Destination (Join-Path $output 'probe.ini')
$cpFile=Join-Path $root 'diagnostics/campaign-crash/desktop-run/cp.txt'
$cp=[System.IO.File]::ReadAllText($cpFile).Trim()
$frozenDirectory=Join-Path $output 'classpath'
New-Item -ItemType Directory -Path $frozenDirectory | Out-Null
$frozenEntries=@();$entryIndex=0
foreach($entry in $cp.Split(';')){
    if(!(Test-Path -LiteralPath $entry)){continue}
    $target=Join-Path $frozenDirectory ($entryIndex.ToString()+'-'+(Split-Path $entry -Leaf));$entryIndex++
    Copy-Item -LiteralPath $entry -Destination $target -Recurse
    $frozenEntries+=$target
}
$cp=$frozenEntries -join ';'
$java=Join-Path $env:JAVA_HOME 'bin/java.exe'
$arguments=@('-Xmx1500m')
foreach($propertyGroup in $Properties){foreach($property in $propertyGroup.Split(';')){if($property){$arguments+=('-D'+$property)}}}
if($Backend -eq 'storm'){
    $arguments+=@('-Dwarsmash.mpq.backend=storm',('-Djava.library.path='+ (Join-Path $root 'native/build-windows')))
    $env:PATH=(Join-Path $root '.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+';'+$env:PATH
}
if($Map){$arguments+=@('-Dwarsmash.probe.exitAtSnapshot=true',('-Dwarsmash.probe.snapshotTicks='+$SnapshotTick))}
$arguments+=@('-cp',$cp,'com.etheller.warsmash.desktop.DesktopLauncher','-window','-ini',(Join-Path $output 'probe.ini'))
if($Map){$arguments+=@('-loadfile',$Map)}
# Quote each argument for Windows CreateProcess; reject embedded quotes because paths/properties need none.
$quoted=@($arguments | ForEach-Object {if($_.Contains('"')){throw 'Embedded quote in argument'}; '"'+$_+'"'})
$identity=@()
foreach($entry in $cp.Split(';')){
    if(Test-Path -LiteralPath $entry -PathType Leaf){
        $file=Get-Item -LiteralPath $entry
        $identity+=@{path=$entry;bytes=$file.Length;sha256=(Get-FileHash -LiteralPath $entry -Algorithm SHA256).Hash.ToLowerInvariant()}
    }
}
@{backend=$Backend;keepWindowVisible=[bool]$KeepWindowVisible;map=$Map;properties=$Properties;command=@($java)+$arguments;classpathFiles=$identity;startedAt=(Get-Date).ToString('o')} |
    ConvertTo-Json -Depth 8 | Out-File -Encoding utf8 (Join-Path $output 'identity.json')
$started=Get-Date
# Keep the launcher's direct Logs files. Start-Process redirected pipes can block a verbose render thread.
if($KeepWindowVisible){
    Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class R3ProbeWindow {
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr window);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll")] public static extern bool ShowWindowAsync(IntPtr window, int command);
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr window, IntPtr after, int x, int y, int width, int height, uint flags);
}
'@
}
$process=Start-Process -FilePath $java -ArgumentList $quoted -WorkingDirectory $output -PassThru
$windowHandle=[IntPtr]::Zero
$windowLog=Join-Path $output 'window-visibility.log'
$windowDeadline=$started.AddSeconds($TimeoutSeconds)
while(!$process.WaitForExit(1000)){
    if((Get-Date) -ge $windowDeadline){break}
    if($KeepWindowVisible){
        $process.Refresh();$candidate=$process.MainWindowHandle
        if($candidate -ne [IntPtr]::Zero){
            if($windowHandle -ne $candidate){
                $windowHandle=$candidate
                ('{0:o} pid={1} hwnd={2} visible={3} minimized={4}' -f (Get-Date),$process.Id,$candidate,[R3ProbeWindow]::IsWindowVisible($candidate),[R3ProbeWindow]::IsIconic($candidate)) | Out-File -Encoding utf8 -Append $windowLog
                [void][R3ProbeWindow]::SetWindowPos($candidate,[IntPtr](-1),0,0,0,0,0x0013)
            }
            if([R3ProbeWindow]::IsIconic($candidate) -or ![R3ProbeWindow]::IsWindowVisible($candidate)){
                ('{0:o} restore pid={1} minimized={2}' -f (Get-Date),$process.Id,[R3ProbeWindow]::IsIconic($candidate)) | Out-File -Encoding utf8 -Append $windowLog
                [void][R3ProbeWindow]::ShowWindowAsync($candidate,9)
            }
        }
    }
}
$timedOut=!$process.HasExited
if($timedOut){
    & (Join-Path $env:JAVA_HOME 'bin/jcmd.exe') $process.Id Thread.print 2>&1 | Out-File -Encoding utf8 (Join-Path $output 'threads-timeout.log')
    Stop-Process -Id $process.Id
}
$questScreenshot=$arguments.Contains('-Dwarsmash.diag.questScreenshot=true')
$escScreenshot=$arguments.Contains('-Dwarsmash.diag.escMenuScreenshot=true')
$marker=if($questScreenshot){'QUEST_DIALOG_SCREENSHOT_SAVED'}elseif($escScreenshot){'ESC_MENU_SCREENSHOT_SAVED'}elseif($Map){'SNAPSHOT_'+$SnapshotTick}else{'MAIN_MENU_OPTIONS_SCREENSHOT_SAVED'}
$logText=''
foreach($log in Get-ChildItem -LiteralPath (Join-Path $output 'Logs') -Filter '*.log'){
    $logText += [System.IO.File]::ReadAllText($log.FullName)+"`n"
}
$image=Join-Path $output $(if($questScreenshot){'diag/maps/quests.png'}elseif($escScreenshot){'diag/maps/escmenu.png'}elseif($Map){'diag/maps/probe.png'}else{'diag/maps/menu-options.png'})
$fatalSignatures=@('FATAL EXCEPTION','Exception in thread','OutOfMemoryError','SCREENSHOT_ALL_BLACK')
$failures=@{}
foreach($signature in $fatalSignatures){$failures[$signature]=([regex]::Matches($logText,[regex]::Escape($signature))).Count}
$accepted=(!$timedOut) -and $logText.Contains($marker) -and (Test-Path -LiteralPath $image) -and !(($failures.Values | Measure-Object -Sum).Sum)
@{timedOut=$timedOut;exitCode=$process.ExitCode;elapsedSeconds=((Get-Date)-$started).TotalSeconds;pid=$process.Id;marker=$marker;accepted=$accepted;failures=$failures} |
    ConvertTo-Json | Out-File -Encoding utf8 (Join-Path $output 'result.json')
if($timedOut){exit 124}
if(!$accepted){exit 1}
# LWJGL forceExit uses System.exit(-1); acceptance requires the requested marker and PNG.
