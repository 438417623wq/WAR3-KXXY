param([Parameter(Mandatory=$true)][string]$Tag, [string[]]$Only)
# Runs every headless regression against the current build. Logs go to diagnostics\<Tag>.
# Keep this file ASCII: Windows PowerShell reads BOM-less scripts in the ANSI code page.
$ErrorActionPreference = 'Continue'
$root = 'E:\deepseek-harness\WAR3\WAR3-KXXY'
$out = Join-Path $root ('diagnostics\skills-continuation-20261204\' + $Tag)
New-Item -ItemType Directory -Force -Path $out | Out-Null
$tests = Join-Path $root 'tests'
# The game folder name contains a full-width colon, so it is located rather than spelled out.
$game = (Get-ChildItem -LiteralPath 'E:\deepseek-harness\WAR3' -Directory | Where-Object { $_.Name -like 'Warcraft III*' } | Select-Object -First 1).FullName
function Run([string]$Name, [string]$Script, [string[]]$ScriptArguments) {
    if ($Only -and ($Only -notcontains $Name)) { return }
    $log = Join-Path $out ($Name + '.log')
    $global:LASTEXITCODE = 0
    if ($Script.EndsWith('.cmd')) {
        & cmd.exe /d /c ('set "PATH=C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin;%PATH%" && call "' + $Script + '" ' + ($ScriptArguments -join ' ') + ' > "' + $log + '" 2>&1')
    } else {
        & powershell -NoProfile -ExecutionPolicy Bypass -File $Script @ScriptArguments *> $log
    }
    Write-Output ($Name + '=' + $global:LASTEXITCODE)
}
Run 'hero' (Join-Path $tests 'run-hero-spell-effects.ps1') @('-OutputDirectory', (Join-Path $out 'hero'))
Run 'advanced' (Join-Path $tests 'run-advanced-hero-skills.ps1') @('-OutputDirectory', (Join-Path $out 'advanced'), '-WarcraftDirectory', $game)
Run 'related' (Join-Path $tests 'run-related-skill-regressions.ps1') @('-OutputDirectory', (Join-Path $out 'related'))
Run 'dark' (Join-Path $tests 'run-dark-summoning.ps1') @('-OutputDirectory', (Join-Path $out 'dark'))
Run 'channel' (Join-Path $tests 'run-channel-hero-skills.ps1') @('-OutputDirectory', (Join-Path $out 'channel'), '-GameDirectory', $game)
Run 'shared' (Join-Path $tests 'run-shared-spell-events.ps1') @('-OutputDirectory', (Join-Path $out 'shared'))
Run 'worm' (Join-Path $tests 'run-worm-simulation.cmd') @()
Run 'api-audit' (Join-Path $tests 'run-android-runtime-api-audit.ps1') @()
Run 'portable-random' (Join-Path $tests 'run-portable-random.ps1') @('-OutputDirectory', (Join-Path $out 'portable-random'))
Run 'audit' (Join-Path $tests 'run-allunits-ability-audit.ps1') @('-OutputDirectory', (Join-Path $out 'audit'))
Run 'batch1a' (Join-Path $tests 'run-batch1a.ps1') @('-OutputDirectory', (Join-Path $out 'batch1a'), '-GameDirectory', $game)
Run 'batch1b' (Join-Path $tests 'run-batch1b.ps1') @('-OutputDirectory', (Join-Path $out 'batch1b'), '-GameDirectory', $game)
Run 'batch1c' (Join-Path $tests 'run-batch1c.ps1') @('-OutputDirectory', (Join-Path $out 'batch1c'), '-GameDirectory', $game)
