param([string]$JavaHome = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot')
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$classes = Join-Path $PSScriptRoot 'android-runtime-api-audit-classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$jars = @('core', 'shared', 'jassparser', 'fdfparser') | ForEach-Object { Join-Path $root ($_ + '\build\libs\' + $_ + '-1.0.jar') }
foreach ($jar in $jars) { if (!(Test-Path -LiteralPath $jar)) { throw "Build first; missing $jar" } }
& (Join-Path $JavaHome 'bin\javac.exe') -encoding UTF-8 -d $classes (Join-Path $PSScriptRoot 'AndroidRuntimeApiAudit.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& (Join-Path $JavaHome 'bin\java.exe') -cp $classes AndroidRuntimeApiAudit @jars
exit $LASTEXITCODE
