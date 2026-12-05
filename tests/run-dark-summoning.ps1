param(
    [string]$GameDirectory = 'E:\deepseek-harness\WAR3\war3data',
    [string]$MapPath = 'E:\deepseek-harness\WAR3\_maps\All-Units.w3x',
    [string]$OutputDirectory,
    [string]$ClasspathFile,
    [string]$JavaHome = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $ClasspathFile) { $ClasspathFile = Join-Path $root 'diagnostics\desktop-runtime-classpath.json' }
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $root ('diagnostics\dark-summoning-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0,8)) }
if (Test-Path -LiteralPath $OutputDirectory) { throw 'Output directory must be new' }
$run = [IO.Path]::GetFullPath($OutputDirectory)
$classes = Join-Path $run 'classes'
$empty = Join-Path $run 'empty-sourcepath'
New-Item -ItemType Directory -Path $classes,$empty | Out-Null
$entries = Get-Content -LiteralPath $ClasspathFile -Raw | ConvertFrom-Json
$cp = $entries -join ';'
$java = Join-Path $JavaHome 'bin\java.exe'
$javac = Join-Path $JavaHome 'bin\javac.exe'
$sources = @((Join-Path $PSScriptRoot 'DarkSummoningTest.java'),(Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\abilities\skills\undead\CAbilityDarkSummoning.java'))
& $javac --release 17 -encoding UTF-8 -sourcepath $empty -cp $cp -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw "Dark Summoning compilation failed: $run" }
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
Push-Location $root
try {
    $ErrorActionPreference = 'Continue'
    & $java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' ("-Djava.library.path=" + (Join-Path $root 'native\build-windows')) -cp "$classes;$cp" DarkSummoningTest $GameDirectory $MapPath $root 1> (Join-Path $run 'stdout.log') 2> (Join-Path $run 'stderr.log')
    if ($LASTEXITCODE -ne 0) { throw "Dark Summoning failed; inspect $run\stderr.log" }
    Get-Content -Encoding UTF8 -LiteralPath (Join-Path $run 'stdout.log') | Select-Object -Last 1
    Write-Output "Dark Summoning artifacts: $run"
} finally { Pop-Location }
