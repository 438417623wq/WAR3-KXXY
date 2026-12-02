param(
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [Parameter(Mandatory=$true)][string]$Map,
    [int]$Ticks = 300,
    [int]$TimeoutSeconds = 180,
    [string[]]$Properties = @('warsmash.diag.startup=true'),
    [switch]$Force
)
# R6 desktop probe: runs the launcher with a freshly exported runtime classpath.
# The legacy tests/r3_desktop_probe.ps1 pins cp.txt to the pre-merge workspace path.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
if (Test-Path -LiteralPath $output) {
    if (-not $Force) { throw "Evidence directory already exists: $output" }
    Remove-Item -LiteralPath $output -Recurse -Force
}
New-Item -ItemType Directory -Path $output | Out-Null

$cpJson = Join-Path $root 'diagnostics/desktop-runtime-classpath.json'
if (-not (Test-Path -LiteralPath $cpJson)) { throw "Run :desktop:exportRuntimeClasspath first: $cpJson" }
# PS 5.1 ConvertFrom-Json emits the whole JSON array as one pipeline object; normalise first.
$cpRaw = Get-Content -LiteralPath $cpJson -Raw | ConvertFrom-Json
if ($cpRaw -isnot [array]) { $cpRaw = @($cpRaw) }
$cpEntries = @()
foreach ($entry in $cpRaw) { if ($entry -and (Test-Path -LiteralPath $entry)) { $cpEntries += [string]$entry } }
# Gradle emits empty output directories (e.g. desktop/build/resources/main) that may not exist yet.
$missingJars = @($cpRaw | Where-Object { $_ -like '*.jar' -and -not (Test-Path -LiteralPath $_) })
if ($missingJars.Count -gt 0) { throw "Classpath jars missing: $($missingJars -join ', ')" }
if ($cpEntries.Count -eq 0) { throw 'Runtime classpath is empty' }
$cp = $cpEntries -join ';'

$ini = @"
[DataSources]
Count=6
Type00=MPQ
Path00="$root/../war3data/war3.mpq"
Type01=MPQ
Path01="$root/../war3data/War3x.mpq"
Type02=MPQ
Path02="$root/../war3data/War3xLocal.mpq"
Type03=MPQ
Path03="$root/../war3data/war3patch.mpq"
Type04=Folder
Path04="$root/resources"
Type05=Folder
Path05="$root/../war3data"
[GamingNetwork]
Server=warsmash.net
[Emulator]
MaxPlayers=16
GameVersion=1
CatchCursor=0
EnableMusic=0
InputHotkeyMode=1
"@
$iniPath = Join-Path $output 'probe.ini'
[System.IO.File]::WriteAllText($iniPath, $ini.Replace('/', '\'), (New-Object System.Text.UTF8Encoding($false)))

$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
if (-not (Test-Path -LiteralPath $java)) { throw "JAVA_HOME is not set to a JDK: $java" }
$arguments = @('-Xmx1800m')
foreach ($group in $Properties) {
    foreach ($p in $group.Split(';')) { if ($p) { $arguments += ('-D' + $p) } }
}
$arguments += @('-Dwarsmash.probe.exitAtSnapshot=true', ('-Dwarsmash.probe.snapshotTicks=' + $Ticks))
$arguments += @('-cp', $cp, 'com.etheller.warsmash.desktop.DesktopLauncher', '-window', '-ini', $iniPath, '-loadfile', $Map)

$identity = @{
    map            = $Map
    ticks          = $Ticks
    properties     = $Properties
    startedAt      = (Get-Date).ToString('o')
    java           = $java
    classpathCount = $cpEntries.Count
    classpathFiles = @($cpEntries | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | ForEach-Object {
        $f = Get-Item -LiteralPath $_
        @{ path = $_.ToString(); bytes = $f.Length; sha256 = (Get-FileHash -LiteralPath $_ -Algorithm SHA256).Hash.ToLowerInvariant() }
    })
}
$identity | ConvertTo-Json -Depth 8 | Out-File -Encoding utf8 (Join-Path $output 'identity.json')

$stdout = Join-Path $output 'stdout.log'
$stderr = Join-Path $output 'stderr.log'
$quoted = @($arguments | ForEach-Object { if ($_.Contains('"')) { throw 'Embedded quote in argument' }; '"' + $_ + '"' })
$process = Start-Process -FilePath $java -ArgumentList $quoted -WorkingDirectory $output -PassThru `
    -RedirectStandardOutput $stdout -RedirectStandardError $stderr
if (-not $process.WaitForExit($TimeoutSeconds * 1000)) {
    Write-Warning "Timed out after ${TimeoutSeconds}s; terminating pid $($process.Id)"
    $process.Kill()
    $process.WaitForExit(10000) | Out-Null
}
@{ exitCode = $process.ExitCode; finishedAt = (Get-Date).ToString('o') } |
    ConvertTo-Json | Out-File -Encoding utf8 (Join-Path $output 'exit.json')
Write-Output "exit=$($process.ExitCode) output=$output"
