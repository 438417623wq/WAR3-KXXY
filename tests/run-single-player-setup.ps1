param([string]$OutputDirectory)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $OutputDirectory) {
    $OutputDirectory = Join-Path ([System.IO.Path]::GetTempPath()) ('war3-single-player-tests-' + [Guid]::NewGuid().ToString('N'))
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
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\CBasePlayer.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\War3MapConfig.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\config\War3MapConfigPlayer.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\MenuUI.java',
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\mapsetup\SinglePlayerMapSetup.java',
    'tests\SinglePlayerMapSetupTest.java',
    'tests\MenuSinglePlayerLaunchTest.java'
) | ForEach-Object { Join-Path $root $_ }
# Use existing dependency jars; compile only these sources into a separate directory.
# No Gradle task, game process, game data writes, or build/classes changes.
& $javac --release 17 -encoding UTF-8 -proc:none -implicit:none -sourcepath $classes -cp $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Single-player regression compilation failed' }
foreach ($test in @('SinglePlayerMapSetupTest', 'MenuSinglePlayerLaunchTest')) {
    & $java "-Djava.io.tmpdir=$OutputDirectory" -cp "$classes;$classpath" $test |
        Tee-Object -FilePath (Join-Path $OutputDirectory ($test + '.txt'))
    if ($LASTEXITCODE -ne 0) { throw "Failed: $test" }
}
Write-Output "Single-player regression output: $OutputDirectory"
