param([string]$OutputDirectory, [string]$JavaHome = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot')
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (!$OutputDirectory) { $OutputDirectory = Join-Path $env:TEMP ('war3-portable-random-' + [Guid]::NewGuid().ToString('N')) }
New-Item -ItemType Directory -Force $OutputDirectory | Out-Null
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$deps = @('com.badlogicgames.gdx\gdx\1.12.1','org.antlr\antlr4-runtime\4.7','com.google.guava\guava\23.5-jre') | ForEach-Object { (Get-ChildItem (Join-Path $cache $_) -Recurse -Filter '*.jar' | Select-Object -First 1).FullName }
$jars = @('core','shared','jassparser','fdfparser') | ForEach-Object { Join-Path $root ($_ + '\build\libs\' + $_ + '-1.0.jar') }
$cp = (@($OutputDirectory, (Join-Path $root 'jars\gson-2.10.jar')) + $jars + $deps) -join ';'
& (Join-Path $JavaHome 'bin\javac.exe') -encoding UTF-8 -implicit:none -cp $cp -d $OutputDirectory (Join-Path $PSScriptRoot 'PortableRandomTest.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& (Join-Path $JavaHome 'bin\java.exe') '-Djava.awt.headless=true' -cp $cp PortableRandomTest
exit $LASTEXITCODE
