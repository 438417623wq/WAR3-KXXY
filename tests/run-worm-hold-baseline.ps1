# One-off evidence run: the same WormSimulationTest against the CUnit class from the last Gradle
# build instead of the current source. Used to show that the hold-position return-fire assertion
# fails on the pre-fix class. Output goes to a fresh directory so nothing shadows it.
$ErrorActionPreference = 'Stop'
$root = 'E:\deepseek-harness\WAR3\WAR3-KXXY'
$src = Get-Content -LiteralPath (Join-Path $root 'tests\run-worm-simulation.cmd') -Raw
$fresh = Join-Path $env:TEMP ('worm-baseline-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
$old = $src.Replace("'CUnit.java',", '').Replace('%~dp0..', (Join-Path $root 'tests\..'))
$needle = "Join-Path `$root 'tests\worm-simulation-classes'"
if (-not $old.Contains($needle)) { throw 'output directory expression not found' }
$old = $old.Replace($needle, "'" + $fresh + "'")
$tmp = Join-Path $env:TEMP 'worm-baseline.cmd'
[IO.File]::WriteAllText($tmp, $old, (New-Object Text.ASCIIEncoding))
$env:PATH = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin;' + $env:PATH
$ErrorActionPreference = 'Continue'
& cmd.exe /d /c ('call "' + $tmp + '" 2>&1') | Where-Object { $_ -notmatch 'Unsafe|sun\.misc|\^' } | Select-Object -First 14
Write-Output ('exit=' + $LASTEXITCODE)
Write-Output ('compiled CUnit.class in baseline output: ' + (Test-Path -LiteralPath (Join-Path $fresh 'com\etheller\warsmash\viewer5\handlers\w3x\simulation\CUnit.class')))
Write-Output ('core build CUnit.class time: ' + (Get-Item (Join-Path $root 'core\build\classes\java\main\com\etheller\warsmash\viewer5\handlers\w3x\simulation\CUnit.class')).LastWriteTime)
Write-Output ('core src CUnit.java time:     ' + (Get-Item (Join-Path $root 'core\src\com\etheller\warsmash\viewer5\handlers\w3x\simulation\CUnit.java')).LastWriteTime)
