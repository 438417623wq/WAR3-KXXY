param(
    [Parameter(Mandatory=$true, Position=0)][string]$Mode,
    [Parameter(ValueFromRemainingArguments=$true)][string[]]$ToolArguments,
    [string]$GameDirectory = 'E:\deepseek-harness\WAR3\war3data',
    [string]$MapPath = 'E:\deepseek-harness\WAR3\_maps\All-Units.w3x',
    [string]$ClasspathFile,
    [string]$JavaHome = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
)
# Read-only scenario planning for a map. Modes (see AllUnitsNeighborhood.java):
#   extract <output-script-file>
#   near <x> <y> [radius] [script-lines-per-unit]
#   clearings [min-distance]
#   ability <alias> [field ...]
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (-not $ClasspathFile) { $ClasspathFile = Join-Path $root 'diagnostics\desktop-runtime-classpath.json' }
$run = Join-Path ([IO.Path]::GetTempPath()) ('allunits-neighborhood-' + [Guid]::NewGuid().ToString('N').Substring(0,8))
$classes = Join-Path $run 'classes'
$empty = Join-Path $run 'empty-sourcepath'
New-Item -ItemType Directory -Path $classes,$empty -Force | Out-Null
$entries = Get-Content -LiteralPath $ClasspathFile -Raw | ConvertFrom-Json
$cp = $entries -join ';'
$java = Join-Path $JavaHome 'bin\java.exe'
$javac = Join-Path $JavaHome 'bin\javac.exe'
& $javac --release 17 -encoding UTF-8 -sourcepath $empty -cp $cp -d $classes (Join-Path $PSScriptRoot 'AllUnitsNeighborhood.java')
if ($LASTEXITCODE -ne 0) { throw "Neighborhood tool compilation failed: $run" }
switch ($Mode) {
    'extract' { if ($ToolArguments.Count -ne 1) { throw 'extract <output-script-file>' }; $toolArgs = @($Mode, $MapPath) + $ToolArguments }
    'near' { if ($ToolArguments.Count -lt 2) { throw 'near <x> <y> [radius] [script-lines-per-unit]' }; $toolArgs = @($Mode, $GameDirectory, $MapPath, $root) + $ToolArguments }
    'clearings' { $toolArgs = @($Mode, $GameDirectory, $MapPath, $root) + $ToolArguments }
    'ability' { if ($ToolArguments.Count -lt 1) { throw 'ability <alias> [field ...]' }; $toolArgs = @($Mode, $GameDirectory, $MapPath, $root) + $ToolArguments }
    'extractfiles' { if ($ToolArguments.Count -lt 2) { throw 'extractfiles <output-directory> <mpq-path> [...]' }; $toolArgs = @($Mode, $GameDirectory, $MapPath, $root) + $ToolArguments }
    default { throw "Unknown mode $Mode" }
}
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
Push-Location $root
try {
    $ErrorActionPreference = 'Continue' # Windows PowerShell treats native stderr as ErrorRecord.
    & $java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' ("-Djava.library.path=" + (Join-Path $root 'native\build-windows')) -cp "$classes;$cp" AllUnitsNeighborhood @toolArgs
    if ($LASTEXITCODE -ne 0) { throw "Neighborhood tool failed; classes kept in $run" }
} finally { Pop-Location }
