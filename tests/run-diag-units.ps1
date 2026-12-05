param([string]$OutputDirectory, [string]$GameDirectory)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (!$OutputDirectory) { $OutputDirectory = Join-Path $env:TEMP ('war3-batch1a-' + [Guid]::NewGuid().ToString('N')) }
New-Item -ItemType Directory -Force $OutputDirectory | Out-Null
$java = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin'
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$deps = @('com.badlogicgames.gdx\gdx\1.12.1','org.antlr\antlr4-runtime\4.7','com.google.guava\guava\23.5-jre') | ForEach-Object { (Get-ChildItem (Join-Path $cache $_) -Recurse -Filter '*.jar' | Select-Object -First 1).FullName }
$cp = (@($OutputDirectory, (Join-Path $root 'core\build\classes\java\main'), (Join-Path $root 'jassparser\build\classes\java\main'), (Join-Path $root 'shared\build\classes\java\main'), (Join-Path $root 'fdfparser\build\classes\java\main'), (Join-Path $root 'jars\gson-2.10.jar')) + $deps) -join ';'
& (Join-Path $java 'javac.exe') --release 17 -encoding UTF-8 -cp $cp -d $OutputDirectory (Join-Path $root 'tests\DiagUnitAbilities.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
$arguments = @('-Djava.awt.headless=true', ('-Djava.library.path=' + (Join-Path $root 'native\build-windows')), '-cp', $cp, 'DiagUnitAbilities')
if ($GameDirectory) { $arguments += $GameDirectory }
$ErrorActionPreference = 'Continue'
& (Join-Path $java 'java.exe') @arguments *> (Join-Path $OutputDirectory 'run.log')
$code = $LASTEXITCODE
Get-Content (Join-Path $OutputDirectory 'run.log')
exit $code
