param([string]$OutputDirectory, [string]$GameDirectory = 'E:\deepseek-harness\WAR3\war3data')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (!$OutputDirectory) { $OutputDirectory = Join-Path $env:TEMP ('war3-related-skills-' + [Guid]::NewGuid().ToString('N')) }
New-Item -ItemType Directory -Force $OutputDirectory | Out-Null
$classes = Join-Path $OutputDirectory 'classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$entries = Get-Content -LiteralPath (Join-Path $root 'diagnostics\desktop-runtime-classpath.json') -Raw | ConvertFrom-Json
$cp = (@($classes) + $entries) -join ';'
$java = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin'
$tests = @('HeroSkillAvailabilityTest', 'PermanentImmolationTest', 'ThreeScenarioAbilityTest')
$sources = $tests | ForEach-Object { Join-Path $PSScriptRoot ($_ + '.java') }
& (Join-Path $java 'javac.exe') -encoding UTF-8 -implicit:none -cp $cp -d $classes @sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
foreach ($test in $tests) {
    $testArguments = @()
    if ($test -eq 'HeroSkillAvailabilityTest') { $testArguments = @((Join-Path $root 'resources')) }
    if ($test -eq 'ThreeScenarioAbilityTest') { $testArguments = @($GameDirectory) }
    $ErrorActionPreference = 'Continue'
    & (Join-Path $java 'java.exe') '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' ('-Djava.library.path=' + (Join-Path $root 'native\build-windows')) -cp $cp $test @testArguments 1> (Join-Path $OutputDirectory ($test + '.stdout.log')) 2> (Join-Path $OutputDirectory ($test + '.stderr.log'))
    $result = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($result -ne 0) { throw "$test failed (exit $result); inspect $OutputDirectory" }
    Write-Output "$test PASS"
}
