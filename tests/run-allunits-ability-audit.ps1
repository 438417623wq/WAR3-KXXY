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
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $root ('diagnostics\allunits-ability-audit-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0,8)) }
if (Test-Path -LiteralPath $OutputDirectory) { throw 'Output directory must be new' }
$run = [IO.Path]::GetFullPath($OutputDirectory)
$classes = Join-Path $run 'classes'
$empty = Join-Path $run 'empty-sourcepath'
New-Item -ItemType Directory -Path $classes,$empty | Out-Null
$entries = Get-Content -LiteralPath $ClasspathFile -Raw | ConvertFrom-Json
$cp = $entries -join ';'
$java = Join-Path $JavaHome 'bin\java.exe'
$javac = Join-Path $JavaHome 'bin\javac.exe'
& $javac --release 17 -encoding UTF-8 -sourcepath $empty -cp $cp -d $classes (Join-Path $PSScriptRoot 'AllUnitsAbilityAudit.java')
if ($LASTEXITCODE -ne 0) { throw "Audit compilation failed: $run" }
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
Push-Location $root
try {
    $ErrorActionPreference = 'Continue' # Windows PowerShell treats native stderr as ErrorRecord.
    & $java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' ("-Djava.library.path=" + (Join-Path $root 'native\build-windows')) -cp "$classes;$cp" AllUnitsAbilityAudit $GameDirectory $MapPath $root (Join-Path $run 'evidence') 1> (Join-Path $run 'stdout.log') 2> (Join-Path $run 'stderr.log')
    if ($LASTEXITCODE -ne 0) { throw "Audit failed; inspect $run\stderr.log" }
    $ErrorActionPreference = 'Stop'
    Get-Content -Encoding UTF8 -LiteralPath (Join-Path $run 'evidence\summary.json')
    Write-Output "Audit artifacts: $run"
} finally { Pop-Location }
