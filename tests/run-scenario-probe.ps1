param(
    [string]$OutputDirectory,
    [string]$ClasspathFile,
    [string[]]$ScenarioFiles = @()
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $ClasspathFile) { $ClasspathFile = Join-Path $root 'diagnostics\desktop-runtime-classpath.json' }
if (-not $OutputDirectory) {
    $OutputDirectory = Join-Path ([IO.Path]::GetTempPath()) ('warsmash-scenario-' + [Guid]::NewGuid().ToString('N'))
}
# Every run gets its own classes and evidence. Never invoke Gradle or write shared build/.
$run = Join-Path $OutputDirectory ('run-' + [Guid]::NewGuid().ToString('N'))
$classes = Join-Path $run 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$entries = Get-Content -LiteralPath $ClasspathFile -Raw | ConvertFrom-Json
$cp = $entries -join ';'
$javac = (Get-Command javac.exe).Source
$java = (Get-Command java.exe).Source
$sources = @(
    (Join-Path $root 'core\src\com\etheller\warsmash\util\ScenarioProbe.java'),
    (Join-Path $root 'core\src\com\etheller\warsmash\WarsmashGdxMapScreen.java'),
    (Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\dialog\CLeaderboard.java'),
    (Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\dialog\CTimerDialog.java'),
    (Join-Path $PSScriptRoot 'ScenarioProbeTest.java')
)
# Empty sourcepath prevents javac from opportunistically compiling other agents' changes.
$emptySource = Join-Path $run 'empty-sourcepath'
New-Item -ItemType Directory -Path $emptySource | Out-Null
& $javac --release 17 -encoding UTF-8 -sourcepath $emptySource -cp $cp -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw "Scenario compilation failed; isolated output: $run" }
& $java -cp "$classes;$cp" com.etheller.warsmash.util.ScenarioProbeTest (Join-Path $run 'evidence') @ScenarioFiles
if ($LASTEXITCODE -ne 0) { throw "Scenario regression failed; isolated output: $run" }
Write-Output "Scenario regression artifacts: $run"
