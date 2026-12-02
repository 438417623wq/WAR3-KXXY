param(
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [ValidateSet('F9','ESC','NONE')][string]$Key='NONE',
    [int]$ClickSeconds=-1,
    [int]$ClickX=0,
    [int]$ClickY=0,
    [string]$Map='Maps\FrozenThrone\Campaign\NightElfX01.w3x',
    [int]$SnapshotTick=2700,
    [int]$OpenQuestAtTick=2600,
    [int]$TimeoutSeconds=300
)
# Opens the quest dialog through the real F9 entry point, then injects one real key press
# into the game window. If the panel closes the simulation unpauses and the snapshot fires;
# if it stays open the tick freezes and the run times out (negative control).
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$output=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
if(Test-Path -LiteralPath $output){throw "Evidence directory already exists: $output"}
New-Item -ItemType Directory -Path $output | Out-Null
Copy-Item -LiteralPath (Join-Path $root 'diagnostics/campaign-crash/desktop-run/probe.ini') -Destination (Join-Path $output 'probe.ini')
$cp=[System.IO.File]::ReadAllText((Join-Path $root 'diagnostics/campaign-crash/desktop-run/cp.txt')).Trim()
$frozen=Join-Path $output 'classpath';New-Item -ItemType Directory -Path $frozen | Out-Null
$entries=@();$index=0
foreach($entry in $cp.Split(';')){
    if(!(Test-Path -LiteralPath $entry)){continue}
    $target=Join-Path $frozen ($index.ToString()+'-'+(Split-Path $entry -Leaf));$index++
    Copy-Item -LiteralPath $entry -Destination $target -Recurse
    $entries+=$target
}
$cp=$entries -join ';'
$java=Join-Path $env:JAVA_HOME 'bin/java.exe'
$env:PATH=(Join-Path $root '.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+';'+$env:PATH
$args=@('-Xmx1500m','-Dfile.encoding=UTF-8','-Dwarsmash.mpq.backend=storm',
    ('-Djava.library.path='+(Join-Path $root 'native/build-windows')),
    ('-Dwarsmash.probe.exitAtSnapshot=true'),('-Dwarsmash.probe.snapshotTicks='+$SnapshotTick),
    ('-Dwarsmash.diag.openQuestDialogAtTick='+$OpenQuestAtTick),
    '-cp',$cp,'com.etheller.warsmash.desktop.DesktopLauncher','-window','-ini',(Join-Path $output 'probe.ini'),'-loadfile',$Map)
$quoted=@($args | ForEach-Object {if($_.Contains('"')){throw 'Embedded quote'}; '"'+$_+'"'})
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class R3KeyWindow {
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr window);
    [DllImport("user32.dll")] public static extern bool ShowWindowAsync(IntPtr window, int command);
    [DllImport("user32.dll")] public static extern bool BringWindowToTop(IntPtr window);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint flags, uint dx, uint dy, uint data, UIntPtr extra);
    [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc proc, IntPtr param);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr window, out uint pid);
    delegate bool EnumProc(IntPtr window, IntPtr param);
    public static IntPtr FindWindow(int processId){
        IntPtr found=IntPtr.Zero;
        EnumWindows((h,p)=>{ uint pid; GetWindowThreadProcessId(h,out pid);
            if(pid==(uint)processId && IsWindowVisible(h)){ found=h; return false; } return true; },IntPtr.Zero);
        return found;
    }
}
'@
$proc=Start-Process -FilePath $java -ArgumentList $quoted -WorkingDirectory $output -PassThru
$trace=Join-Path $output 'key-trace.log'
# The launcher keeps its log open with a write lock; read it shared instead of ReadAllText.
function ReadShared([string]$path){
    try{
        $stream=[System.IO.File]::Open($path,[System.IO.FileMode]::Open,[System.IO.FileAccess]::Read,[System.IO.FileShare]::ReadWrite)
        try{ $reader=New-Object System.IO.StreamReader($stream); return $reader.ReadToEnd() } finally { $stream.Dispose() }
    }catch{ return '' }
}
$started=Get-Date
$sent=$false
$vk=if($Key -eq 'F9'){0x78}else{0x1B}
while(((Get-Date)-$started).TotalSeconds -lt $TimeoutSeconds){
    if($proc.HasExited){break}
    if(!$sent -and ($Key -ne 'NONE' -or $ClickSeconds -ge 0)){
        $logs=Get-ChildItem -LiteralPath (Join-Path $output 'Logs') -Filter '*.out.log' -ErrorAction SilentlyContinue
        $opened=$false
        foreach($l in $logs){ if((ReadShared $l.FullName).Contains('QUEST_DIALOG_OPENED')){$opened=$true;break} }
        if($ClickSeconds -ge 0 -and ((Get-Date)-$started).TotalSeconds -ge $ClickSeconds){
            $hwnd=[R3KeyWindow]::FindWindow($proc.Id)
            if($hwnd -ne [IntPtr]::Zero){
                [void][R3KeyWindow]::ShowWindowAsync($hwnd,9)
                [void][R3KeyWindow]::BringWindowToTop($hwnd)
                [void][R3KeyWindow]::SetForegroundWindow($hwnd)
                Start-Sleep -Milliseconds 250
                [void][R3KeyWindow]::SetCursorPos($ClickX,$ClickY)
                Start-Sleep -Milliseconds 150
                [R3KeyWindow]::mouse_event(0x0002,0,0,0,[UIntPtr]::Zero)
                Start-Sleep -Milliseconds 80
                [R3KeyWindow]::mouse_event(0x0004,0,0,0,[UIntPtr]::Zero)
                ('{0:o} clicked {1},{2} hwnd={3}' -f (Get-Date),$ClickX,$ClickY,$hwnd) | Out-File -Encoding utf8 -Append $trace
                $sent=$true
            }
        }
        if($opened -and $Key -ne 'NONE'){
            Start-Sleep -Milliseconds 800
            $hwnd=[R3KeyWindow]::FindWindow($proc.Id)
            if($hwnd -ne [IntPtr]::Zero){
                [void][R3KeyWindow]::ShowWindowAsync($hwnd,9)
                [void][R3KeyWindow]::BringWindowToTop($hwnd)
                [void][R3KeyWindow]::SetForegroundWindow($hwnd)
                Start-Sleep -Milliseconds 250
                [R3KeyWindow]::keybd_event($vk,0,0,[UIntPtr]::Zero)
                Start-Sleep -Milliseconds 60
                [R3KeyWindow]::keybd_event($vk,0,2,[UIntPtr]::Zero)
                $sent=$true
                ('{0:o} sent {1} hwnd={2}' -f (Get-Date),$Key,$hwnd) | Out-File -Encoding utf8 -Append $trace
            }
        }
    }
}
$timedOut=!$proc.HasExited
if($timedOut){Stop-Process -Id $proc.Id -Force}
$logText=''
foreach($log in Get-ChildItem -LiteralPath (Join-Path $output 'Logs') -Filter '*.log' -ErrorAction SilentlyContinue){
    $logText += (ReadShared $log.FullName)+"`n"
}
$failures=@{}
foreach($s in @('FATAL EXCEPTION','Exception in thread','OutOfMemoryError','SCREENSHOT_ALL_BLACK')){
    $failures[$s]=([regex]::Matches($logText,[regex]::Escape($s))).Count
}
@{key=$Key;keySent=$sent;timedOut=$timedOut;elapsedSeconds=((Get-Date)-$started).TotalSeconds;
  markerPresent=$logText.Contains('SNAPSHOT_'+$SnapshotTick);
  questOpenedTick=([regex]::Match($logText,'QUEST_DIALOG_OPENED tick=(\d+)').Groups[1].Value);
  screenshot=(Test-Path -LiteralPath (Join-Path $output 'diag/maps/probe.png'));
  failures=$failures;classpathFiles=$entries} |
  ConvertTo-Json -Depth 6 | Out-File -Encoding utf8 (Join-Path $output 'result.json')
Write-Output ("key=$Key sent=$sent snapshot=$($logText.Contains('SNAPSHOT_'+$SnapshotTick)) timeout=$timedOut")
