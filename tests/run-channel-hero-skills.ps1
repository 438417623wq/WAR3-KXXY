param([string]$OutputDirectory, [string]$GameDirectory)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (!$OutputDirectory) { $OutputDirectory = Join-Path $env:TEMP ('war3-channel-spells-' + [Guid]::NewGuid().ToString('N')) }
New-Item -ItemType Directory -Force $OutputDirectory | Out-Null
$java = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin'
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$deps = @('com.badlogicgames.gdx\gdx\1.12.1','org.antlr\antlr4-runtime\4.7','com.google.guava\guava\23.5-jre') | ForEach-Object { (Get-ChildItem (Join-Path $cache $_) -Recurse -Filter '*.jar' | Select-Object -First 1).FullName }
$cp = (@($OutputDirectory, (Join-Path $root 'core\build\classes\java\main'), (Join-Path $root 'jassparser\build\classes\java\main'), (Join-Path $root 'shared\build\classes\java\main'), (Join-Path $root 'fdfparser\build\classes\java\main'), (Join-Path $root 'jars\gson-2.10.jar')) + $deps) -join ';'
$sim = Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation'
$sources = Get-ChildItem (Join-Path $sim 'abilities\skills\channel') -Filter '*.java' | ForEach-Object { $_.FullName }
$sources += Join-Path $root 'tests\ChannelHeroSkillsTest.java'
& (Join-Path $java 'javac.exe') -encoding UTF-8 -implicit:none -cp $cp -d $OutputDirectory @sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
$arguments = @('-Djava.awt.headless=true', ('-Djava.library.path=' + (Join-Path $root 'native\build-windows')), '-cp', $cp, 'ChannelHeroSkillsTest')
if ($GameDirectory) { $arguments += $GameDirectory }
# Invoked directly: Start-Process enumerates the environment and fails when both HTTPS_PROXY and
# https_proxy exist (Windows treats them as duplicate dictionary keys).
$ErrorActionPreference = 'Continue'
& (Join-Path $java 'java.exe') @arguments *> (Join-Path $OutputDirectory 'run.log')
$code = $LASTEXITCODE
Get-Content (Join-Path $OutputDirectory 'run.log')
exit $code
