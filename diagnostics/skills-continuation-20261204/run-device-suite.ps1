param([Parameter(Mandatory=$true)][ValidateSet('D','A','B')][string]$Part, [string]$Tag = 'v5')
# Sequential device runs: one adb target, so nothing here may execute in parallel.
# Each script runs in its own PowerShell process so that adb progress on stderr stays output.
# D deploys the current build; A runs the All-Units skill scenarios; B runs the three game maps.
$ErrorActionPreference = 'Continue'
$root = 'E:\deepseek-harness\WAR3\WAR3-KXXY'
$d = Join-Path $root 'diagnostics\skills-continuation-20261204'
$t = Join-Path $root 'tests'
$game = 'E:\deepseek-harness\WAR3\war3data'
function Run([string]$Name, [string]$Script, [string[]]$ScriptArguments) {
    $log = Join-Path $d ($Name + '.log')
    $global:LASTEXITCODE = 0
    & powershell -NoProfile -ExecutionPolicy Bypass -File $Script @ScriptArguments *> $log
    Write-Output ($Name + ' exit=' + $global:LASTEXITCODE)
}
function Scenario([string]$Name, [string[]]$ScenarioArguments) {
    # A person touching the tablet can send the app to the launcher while the map loads; libGDX then
    # kills the process and no summary is written. That is not a skill result, so the run is repeated once.
    for ($attempt = 1; $attempt -le 2; $attempt++) {
        $out = Join-Path $d ($Name + $(if ($attempt -eq 1) { '' } else { '-retry' }))
        $ScenarioArguments[[Array]::IndexOf($ScenarioArguments, '-OutputDirectory') + 1] = $out
        Run $Name $runner $ScenarioArguments
        $resultPath = Join-Path $out 'result.json'
        if (Test-Path -LiteralPath $resultPath) {
            # The exit code alone hid a run whose summary arrived after the poll window; print the
            # verdict the evidence itself declares so the suite log stays unambiguous.
            $verdict = (Get-Content -LiteralPath $resultPath -Raw -Encoding UTF8 | ConvertFrom-Json).status
            Write-Output ($Name + ' verdict=' + $verdict)
        }
        $rows = Join-Path $out 'results.jsonl'
        $complete = (Test-Path -LiteralPath $rows) -and [bool](Select-String -LiteralPath $rows -Pattern '"event":\s*"summary"' -Quiet)
        if ($complete -or ($attempt -eq 2)) { return }
        Write-Output ($Name + ' produced no summary; repeating once')
    }
}
$runner = Join-Path $t 'run-android-skill-scenario.ps1'
switch ($Part) {
    'D' {
        Run ($Tag + '-deploy') (Join-Path $root 'deploy-android.ps1') @('-Serial','2d77a485','-GameDirectory',(Join-Path $d 'deploy-source'),'-Maps',(Join-Path $d 'allunits-map-list.txt'),'-SkipCore')
    }
    'A' {
        Scenario ($Tag + '-roots') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-roots.json'),'-OutputDirectory','')
        Scenario ($Tag + '-frost-nova') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-frost-nova.json'),'-OutputDirectory','')
        Scenario ($Tag + '-tranquility') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-skills.json'),'-OutputDirectory','')
        Scenario ($Tag + '-point-skills') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-point-skills.json'),'-OutputDirectory','')
        Scenario ($Tag + '-batch1a') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-batch1a.json'),'-OutputDirectory','')
        Scenario ($Tag + '-batch1b') @('-ConfigPath',(Join-Path $t 'scenarios\allunits-batch1b.json'),'-OutputDirectory','')
    }
    'B' {
        Scenario ($Tag + '-worm') @('-ConfigPath',(Join-Path $t 'scenarios\worm-gameplay.json'),'-OutputDirectory','','-MapPath','Maps/FrozenThrone/Scenario/(12)WormWar.w3x','-LocalMap',(Join-Path $game 'Maps\FrozenThrone\Scenario\(12)WormWar.w3x'))
        Scenario ($Tag + '-td') @('-ConfigPath',(Join-Path $t 'scenarios\blizzardtd-gameplay.json'),'-OutputDirectory','','-MapPath','Maps/FrozenThrone/Scenario/(6)BlizzardTD.w3x','-LocalMap',(Join-Path $game 'Maps\FrozenThrone\Scenario\(6)BlizzardTD.w3x'),'-TimeoutSeconds','480')
        Scenario ($Tag + '-chasers') @('-ConfigPath',(Join-Path $t 'scenarios\warchasers-gameplay.json'),'-OutputDirectory','','-MapPath','Maps/Scenario/(4)WarChasers.w3m','-LocalMap',(Join-Path $game 'Maps\Scenario\(4)WarChasers.w3m'))
    }
}
