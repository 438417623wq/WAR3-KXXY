param(
    [Parameter(Mandatory=$true)][string]$ConfigPath,
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [string]$MapPath = 'E:\deepseek-harness\WAR3\_maps\All-Units.w3x',
    [int]$TimeoutSeconds = 420,
    [switch]$Hidden,
    [string]$ClasspathFile,
    [string]$JavaHome = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
)
# Runs a ScenarioProbe config in the real desktop engine (same probe code path as the device runner).
# The copy of the config kept in the run directory has exitWhenDone=true so the game closes itself.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $ClasspathFile) { $ClasspathFile = Join-Path $root 'diagnostics\desktop-runtime-classpath.json' }
$config = (Resolve-Path -LiteralPath $ConfigPath).Path
$map = (Resolve-Path -LiteralPath $MapPath).Path
if (Test-Path -LiteralPath $OutputDirectory) { throw 'Output directory must be new' }
$run = [IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $run | Out-Null
$game = 'E:\deepseek-harness\WAR3\war3data'
$sources = @()
foreach ($name in @('war3.mpq','War3x.mpq','War3xLocal.mpq','war3patch.mpq')) { $sources += ,@('MPQ', (Join-Path $game $name)) }
$sources += ,@('Folder', (Join-Path $root 'resources'))
$ini = "[DataSources]`nCount=$($sources.Count)`n"
for ($i = 0; $i -lt $sources.Count; $i++) {
    $ini += ('Type{0:D2}={1}' -f $i, $sources[$i][0]) + "`n"
    $ini += ('Path{0:D2}="{1}"' -f $i, ($sources[$i][1] -replace '\\','/')) + "`n"
}
$ini += "[GamingNetwork]`nServer=warsmash.net`n[Emulator]`nMaxPlayers=16`nGameVersion=1`nCatchCursor=0`nEnableMusic=0`nInputHotkeyMode=1`n"
[IO.File]::WriteAllText((Join-Path $run 'probe.ini'), $ini, (New-Object Text.UTF8Encoding($false)))
$spec = Get-Content -LiteralPath $config -Raw -Encoding UTF8 | ConvertFrom-Json
$exitWhenDone = $spec.exitWhenDone
$spec.exitWhenDone = $true
# The off-screen window renders a frame only every few seconds, and the probe waits for the frame of
# every screenshot. Visual evidence comes from the device runs, so desktop copies drop screenshots.
foreach ($action in $spec.actions) { $action.PSObject.Properties.Remove('screenshot') }
[IO.File]::WriteAllText((Join-Path $run 'scenario.json'), ($spec | ConvertTo-Json -Depth 20), (New-Object Text.UTF8Encoding($false)))
# Windows PowerShell returns the parsed array as one pipeline object, so it is assigned before being combined.
$entries = Get-Content -LiteralPath $ClasspathFile -Raw | ConvertFrom-Json
$cp = (@($entries) + (Join-Path $root 'core\assets')) -join ';'
$java = Join-Path $JavaHome 'bin\java.exe'
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
$arguments = @('-Xmx1800m','-Dwarsmash.mpq.backend=storm','-Dfile.encoding=UTF-8',
    ('-Djava.library.path=' + (Join-Path $root 'native\build-windows')),
    ('-Dwarsmash.diag.scenario=' + (Join-Path $run 'scenario.json')),
    '-cp', $cp, 'com.etheller.warsmash.desktop.DesktopLauncher', '-window', '-nolog', '-ini', 'probe.ini', '-loadfile', $map)
if ($Hidden) { $arguments += '-hidden' }
# Invoked directly instead of Start-Process: Windows PowerShell fails to enumerate the process
# environment when both HTTPS_PROXY and https_proxy are defined, which aborts the launch.
$started = Get-Date
$ErrorActionPreference = 'Continue' # Windows PowerShell treats native stderr as ErrorRecord.
Push-Location $run
& $java @arguments *> (Join-Path $run 'runtime.out.log')
$exitCode = $LASTEXITCODE
Pop-Location
$timedOut = $false
$ErrorActionPreference = 'Stop'
$elapsed = [Math]::Round(((Get-Date) - $started).TotalSeconds, 1)
$rows = Join-Path $run 'results.jsonl'
$scenarioDir = Get-ChildItem -LiteralPath $run -Directory -Recurse -Filter 'scenario' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($scenarioDir) {
    $evidence = Get-ChildItem -LiteralPath $scenarioDir.FullName -Recurse -Filter 'results.jsonl' | Select-Object -First 1
    if ($evidence) { Copy-Item -LiteralPath $evidence.FullName -Destination $rows }
}
$summary = $null
if (Test-Path -LiteralPath $rows) {
    $summary = Get-Content -LiteralPath $rows -Encoding UTF8 | ForEach-Object { $_ | ConvertFrom-Json } | Where-Object { $_.event -eq 'summary' } | Select-Object -Last 1
}
$status = if ($timedOut) { 'TIMEOUT' } elseif ($null -eq $summary) { 'NO_SUMMARY' } else { $summary.status }
[ordered]@{ status = $status; seconds = $elapsed; exitCode = $exitCode; map = $map; config = $config; sourceExitWhenDone = $exitWhenDone; hidden = [bool]$Hidden; screenshotsStripped = $true;
    passed = $summary.passed; failed = $summary.failed; evidence = $evidence.FullName } |
    ConvertTo-Json | Set-Content -LiteralPath (Join-Path $run 'result.json') -Encoding UTF8
Get-Content -LiteralPath (Join-Path $run 'result.json')
Write-Output "Desktop scenario artifacts: $run"
if ($status -ne 'PASS') { exit 1 }
