$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$out = Join-Path $PSScriptRoot 'baseline-classes'
New-Item -ItemType Directory -Force $out | Out-Null
$java = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin'
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$deps = @('com.badlogicgames.gdx\gdx\1.12.1','org.antlr\antlr4-runtime\4.7','com.google.guava\guava\23.5-jre') | ForEach-Object { (Get-ChildItem (Join-Path $cache $_) -Recurse -Filter '*.jar' | Select-Object -First 1).FullName }
$cp = (@($out, (Join-Path $root 'core\build\classes\java\main'), (Join-Path $root 'jassparser\build\classes\java\main'), (Join-Path $root 'shared\build\classes\java\main'), (Join-Path $root 'fdfparser\build\classes\java\main'), (Join-Path $root 'jars\gson-2.10.jar')) + $deps) -join ';'
$sim = Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation'
$sources = @('abilities\skills\util\CBuffSpellSlow.java','abilities\skills\util\CBuffTimedSpellDamage.java','abilities\skills\nightelf\keeper\CAbilityEntanglingRoots.java','abilities\skills\nightelf\keeper\CBuffEntanglingRoots.java','abilities\skills\undead\lich\CAbilityFrostNova.java','abilities\skills\neutral\brewmaster\CBuffDrunkenHaze.java','data\CAbilityData.java') | ForEach-Object { Join-Path $sim $_ }
$sources += (Join-Path $PSScriptRoot 'pre-fix-src\CAbilityDrunkenHaze.java')
$sources += Join-Path $root 'tests\HeroSpellEffectsTest.java'
& (Join-Path $java 'javac.exe') -encoding UTF-8 -implicit:none -cp $cp -d $out @sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& (Join-Path $java 'java.exe') '-Djava.awt.headless=true' -cp $cp HeroSpellEffectsTest
exit $LASTEXITCODE
