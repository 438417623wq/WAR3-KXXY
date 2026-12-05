param([string]$OutputDirectory)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (!$OutputDirectory) { $OutputDirectory = Join-Path $root ('diagnostics\shared-spell-events-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff')) }
New-Item -ItemType Directory -Force $OutputDirectory | Out-Null
$OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
$classes = Join-Path $OutputDirectory 'classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$java = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin'
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$deps = @('com.badlogicgames.gdx\gdx\1.12.1','org.antlr\antlr4-runtime\4.7','com.google.guava\guava\23.5-jre') | ForEach-Object { (Get-ChildItem (Join-Path $cache $_) -Recurse -Filter '*.jar' | Select-Object -First 1).FullName }
$jars = @('core','shared','jassparser','fdfparser') | ForEach-Object { Join-Path $root ($_ + '\build\libs\' + $_ + '-1.0.jar') }
$cp = (@($classes, (Join-Path $root 'jars\gson-2.10.jar')) + $jars + $deps) -join ';'
$sim = Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation'
$sources = @('behaviors\skills\CSpellCastEvents.java','behaviors\skills\CBehaviorNoTargetSpellBase.java','behaviors\skills\CBehaviorTargetSpellBase.java','abilitybuilder\behavior\CBehaviorAbilityBuilderNoTarget.java','abilitybuilder\behavior\CBehaviorAbilityBuilderBase.java') | ForEach-Object { Join-Path $sim $_ }
$sources += Join-Path $sim 'CUnit.java'
$sources += Join-Path $root 'core\src\com\etheller\warsmash\parsers\jass\Jass2.java'
$sources += Join-Path $root 'tests\SharedSpellEventsTest.java'
$ErrorActionPreference = 'Continue'
& (Join-Path $java 'javac.exe') -encoding UTF-8 -implicit:none -cp $cp -d $classes @sources *> (Join-Path $OutputDirectory 'compile.log')
$compileExit = $LASTEXITCODE
if ($compileExit -ne 0) { Get-Content (Join-Path $OutputDirectory 'compile.log'); exit $compileExit }
& (Join-Path $java 'java.exe') '-Djava.awt.headless=true' -cp $cp SharedSpellEventsTest *> (Join-Path $OutputDirectory 'stdout.log')
$testExit = $LASTEXITCODE
Get-Content (Join-Path $OutputDirectory 'stdout.log')
Write-Output "Evidence: $OutputDirectory"
exit $testExit
