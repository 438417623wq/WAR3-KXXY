param(
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [string]$Map='Maps\FrozenThrone\Campaign\NightElfX03.w3x',
    [int]$HotkeyAtSeconds=40,
    [int]$RunSeconds=110,
    [string]$RenderDocCmd='.tools/renderdoc-1.47/RenderDoc_1.47_64/renderdoccmd.exe'
)
# Captures one frame of a live LWGJL/OpenGL session. renderdoccmd has no "capture frame N"
# switch, so the frame is triggered with the in-application F12 hotkey after the map is up.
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
$javaArgs=@('-Xmx1500m','-Dfile.encoding=UTF-8','-Dwarsmash.mpq.backend=storm',
    ('-Djava.library.path='+(Join-Path $root 'native/build-windows')),
    '-Dwarsmash.diag.probe=true',
    '-cp',$cp,'com.etheller.warsmash.desktop.DesktopLauncher','-window','-ini',(Join-Path $output 'probe.ini'),'-loadfile',$Map)
$rdocArgs=@('capture','-c',(Join-Path $output 'frame'),'-d',$output,'-w','--opt-disallow-vsync',$java)+$javaArgs
Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
public static class R3CaptureWindow {
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr window);
    [DllImport("user32.dll")] public static extern bool ShowWindowAsync(IntPtr window, int command);
    [DllImport("user32.dll")] public static extern bool BringWindowToTop(IntPtr window);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
    [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc proc, IntPtr param);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr window, out uint pid);
    delegate bool EnumProc(IntPtr window, IntPtr param);
    // LWJGL windows are not always reported as Process.MainWindowHandle, so enumerate by owner pid.
    public static IntPtr FindVisibleWindow(int processId){
        var found = IntPtr.Zero;
        EnumWindows((h,p)=>{ uint pid; GetWindowThreadProcessId(h, out pid);
            if(pid==(uint)processId && IsWindowVisible(h)){ found=h; return false; } return true; }, IntPtr.Zero);
        return found;
    }
}
'@
$log=Join-Path $output 'capture-trace.log'
$started=Get-Date
# Start-Process joins ArgumentList with spaces, so any argument containing a space must be quoted here.
$quotedArgs=@($rdocArgs | ForEach-Object { if($_ -match '\s'){ '"'+$_+'"' } else { $_ } })
$rdoc=Start-Process -FilePath (Join-Path $root $RenderDocCmd) -ArgumentList $quotedArgs -WorkingDirectory $output -PassThru
$pressed=$false
while(((Get-Date)-$started).TotalSeconds -lt $RunSeconds){
    $elapsed=((Get-Date)-$started).TotalSeconds
    $game=Get-Process -Name java -ErrorAction SilentlyContinue | Sort-Object StartTime | Select-Object -Last 1
    $hwnd=[IntPtr]::Zero
    if($game){$hwnd=[R3CaptureWindow]::FindVisibleWindow($game.Id)}
    if(!$pressed -and $elapsed -ge $HotkeyAtSeconds -and $hwnd -ne [IntPtr]::Zero){
        [void][R3CaptureWindow]::ShowWindowAsync($hwnd,9)
        [void][R3CaptureWindow]::BringWindowToTop($hwnd)
        [void][R3CaptureWindow]::SetForegroundWindow($hwnd)
        Start-Sleep -Milliseconds 300
        [R3CaptureWindow]::keybd_event(0x7B,0,0,[UIntPtr]::Zero)
        Start-Sleep -Milliseconds 80
        [R3CaptureWindow]::keybd_event(0x7B,0,2,[UIntPtr]::Zero)
        $pressed=$true
        ('{0:o} F12 pid={1} hwnd={2} at {3:n1}s' -f (Get-Date),$game.Id,$hwnd,$elapsed) | Out-File -Encoding utf8 -Append $log
        Start-Sleep -Seconds 12
    }
    if($rdoc.HasExited){break}
    Start-Sleep -Milliseconds 500
}
$captures=@(Get-ChildItem -LiteralPath $output -Filter '*.rdc' -ErrorAction SilentlyContinue)
if(!$rdoc.HasExited){Stop-Process -Id $rdoc.Id -Force -ErrorAction SilentlyContinue}
Get-Process -Name java -ErrorAction SilentlyContinue | Where-Object {$_.StartTime -gt $started} | Stop-Process -Force -ErrorAction SilentlyContinue
@{pressedF12=$pressed;captures=@($captures|ForEach-Object{@{name=$_.Name;bytes=$_.Length}});map=$Map;classpathFiles=$entries;elapsedSeconds=((Get-Date)-$started).TotalSeconds;renderDocExit=$rdoc.ExitCode} |
    ConvertTo-Json -Depth 6 | Out-File -Encoding utf8 (Join-Path $output 'result.json')
Write-Output ("captures="+$captures.Count)
