param([string]$OutputDirectory)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $OutputDirectory) {
    $OutputDirectory = Join-Path ([System.IO.Path]::GetTempPath()) ('war3-cinematic-escape-tests-' + [Guid]::NewGuid().ToString('N'))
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
    'core\src\com\etheller\warsmash\viewer5\handlers\w3x\ui\MeleeUI.java',
    'core\src\com\etheller\warsmash\WarsmashGdxMapScreen.java',
    'tests\CinematicEscapeTest.java'
) | ForEach-Object { Join-Path $root $_ }
& $javac --release 17 -encoding UTF-8 -proc:none -implicit:none -sourcepath $classes -cp $classpath -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Cinematic Escape regression compilation failed' }
& $java "-Djava.io.tmpdir=$OutputDirectory" -cp "$classes;$classpath" CinematicEscapeTest |
    Tee-Object -FilePath (Join-Path $OutputDirectory 'CinematicEscapeTest.txt')
if ($LASTEXITCODE -ne 0) { throw 'Cinematic Escape regression failed' }
Write-Output "Cinematic Escape regression output: $OutputDirectory"
