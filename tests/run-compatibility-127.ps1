param(
    [string]$GameDirectory,
    [string]$OutputDirectory,
    [string]$BaselineCore
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $GameDirectory) { $GameDirectory = Join-Path $root '..\war3data' }
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $root 'diagnostics\compat-127-20261204' }
$GameDirectory = (Resolve-Path -LiteralPath $GameDirectory).Path
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$OutputDirectory = (Resolve-Path -LiteralPath $OutputDirectory).Path
$classes = Join-Path $OutputDirectory 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$entries = Get-Content -LiteralPath (Join-Path $root 'diagnostics\desktop-runtime-classpath.json') -Raw | ConvertFrom-Json
if ($BaselineCore) {
    $BaselineCore = (Resolve-Path -LiteralPath $BaselineCore).Path
    $entries = $entries | ForEach-Object { if ($_ -like '*\core\build\libs\core-1.0.jar') { $BaselineCore } else { $_ } }
}
$cp = $entries -join ';'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$javac = Join-Path $env:JAVA_HOME 'bin\javac.exe'
$native = Join-Path $root 'native\build-windows'
$previousPath = $env:PATH
try {
    $env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
    if ($BaselineCore) {
        & $javac -encoding UTF-8 -cp $cp -d $classes (Join-Path $PSScriptRoot 'Compatibility127DataTest.java')
        if ($LASTEXITCODE -ne 0) { throw 'Baseline test compilation failed' }
        & $java "-Djava.library.path=$native" -cp "$classes;$cp" Compatibility127DataTest $GameDirectory tables *> (Join-Path $OutputDirectory 'tables-before.txt')
        if ($LASTEXITCODE -ne 0) { throw 'Baseline data scan failed; see tables-before.txt' }
        Get-Content -LiteralPath (Join-Path $OutputDirectory 'tables-before.txt') -Tail 1
        exit 0
    }
    $tests = @('Compatibility127Test','Compatibility127DataTest','JassArrayDefaultTest','MapStringReadTest','MissingWtsTest','SaveContainerTest','SoundFileDurationTest')
    $files = $tests | ForEach-Object { Join-Path $PSScriptRoot ($_ + '.java') }
    & $javac -encoding UTF-8 -cp $cp -d $classes $files
    if ($LASTEXITCODE -ne 0) { throw 'Regression test compilation failed' }
    foreach ($test in $tests) {
        [string[]]$testArguments = @()
        if ($test -eq 'Compatibility127DataTest') { $testArguments = @($GameDirectory) }
        if ($test -eq 'SaveContainerTest') { $testArguments = @((Join-Path $OutputDirectory ('save-container-' + [Guid]::NewGuid().ToString('N')))) }
        $mainClass = if ($test -eq 'Compatibility127Test') { 'net.warsmash.parsers.jass.Compatibility127Test' } else { $test }
        & $java "-Djava.library.path=$native" "-Djava.io.tmpdir=$OutputDirectory" -cp "$classes;$cp" $mainClass @testArguments *> (Join-Path $OutputDirectory ($test + '.txt'))
        if ($LASTEXITCODE -ne 0) { Get-Content -LiteralPath (Join-Path $OutputDirectory ($test + '.txt')) -Tail 20; throw "Failed: $test" }
        Get-Content -LiteralPath (Join-Path $OutputDirectory ($test + '.txt')) -Tail 1
    }
    & $java "-Djava.library.path=$native" -cp "$classes;$cp" Compatibility127DataTest $GameDirectory tables *> (Join-Path $OutputDirectory 'tables-after.txt')
    if ($LASTEXITCODE -ne 0) { throw 'Updated data scan failed; see tables-after.txt' }
    Get-Content -LiteralPath (Join-Path $OutputDirectory 'tables-after.txt') -Tail 1
} finally { $env:PATH = $previousPath }
