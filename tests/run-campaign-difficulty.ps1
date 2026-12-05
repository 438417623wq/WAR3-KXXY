param([string]$OutputDirectory)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $OutputDirectory) {
    $OutputDirectory = Join-Path ([System.IO.Path]::GetTempPath()) ('war3-campaign-difficulty-tests-' + [Guid]::NewGuid().ToString('N'))
}
New-Item -ItemType Directory -Path $OutputDirectory | Out-Null
$OutputDirectory = (Resolve-Path -LiteralPath $OutputDirectory).Path
$classes = Join-Path $OutputDirectory 'classes'
New-Item -ItemType Directory -Path $classes | Out-Null
$entries = Get-Content -LiteralPath (Join-Path $root 'diagnostics\desktop-runtime-classpath.json') -Raw | ConvertFrom-Json
$classpath = $entries -join ';'
$javac = (Get-Command javac.exe -ErrorAction Stop).Source
$java = Join-Path (Split-Path $javac -Parent) 'java.exe'
$sources = @(
    'core\src\com\etheller\warsmash\parsers\fdf\GameUI.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\CBasePlayer.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\War3MapConfig.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\War3MapConfigPlayer.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\MenuUI.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\OptionsPanelController.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\mapsetup\SinglePlayerMapSetup.java',
    'core\src\com\etheller\warsmash\save\SaveSnapshot.java',
    'core\src\com\etheller\warsmash\save\WorldSnapshotCapture.java',
    'tests\CampaignDifficultyTest.java',
    'tests\SinglePlayerMapSetupTest.java',
    'tests\MenuSinglePlayerLaunchTest.java'
) | ForEach-Object { Join-Path $root $_ }
# Compile only targeted sources against existing dependency jars, outside Gradle/build output.
& $javac --release 17 -encoding UTF-8 -proc:none -implicit:none -sourcepath $classes -cp $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Campaign difficulty regression compilation failed' }
foreach ($test in @('CampaignDifficultyTest', 'SinglePlayerMapSetupTest', 'MenuSinglePlayerLaunchTest')) {
    & $java "-Djava.io.tmpdir=$OutputDirectory" -cp "$classes;$classpath" $test $root (Join-Path $OutputDirectory 'saves') |
        Tee-Object -FilePath (Join-Path $OutputDirectory ($test + '.txt'))
    if ($LASTEXITCODE -ne 0) { throw "Failed: $test" }
}
Write-Output "Campaign difficulty regression output: $OutputDirectory"
