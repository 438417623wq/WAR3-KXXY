param(
    [string]$OutputDirectory,
    [string[]]$Cases = @('worm', 'td', 'chasers', 'chasers-default', 'chasers-explored')
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (!$OutputDirectory) { $OutputDirectory = Join-Path $root ('diagnostics\custom-game-visuals-' + (Get-Date -Format 'yyyyMMdd-HHmmss')) }
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$OutputDirectory = (Resolve-Path -LiteralPath $OutputDirectory).Path
$classes = Join-Path $OutputDirectory 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$entries = Get-Content (Join-Path $root 'diagnostics\desktop-runtime-classpath.json') -Raw | ConvertFrom-Json
$classpath = $entries -join ';'
& javac --release 17 -encoding UTF-8 -cp $classpath -d $classes (Join-Path $PSScriptRoot 'MapPreviewLoaderTest.java') (Join-Path $PSScriptRoot 'CustomGamePresentationTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Regression compilation failed' }
& java -cp "$classes;$classpath" MapPreviewLoaderTest | Tee-Object -FilePath (Join-Path $OutputDirectory 'preview-regression.txt')
if ($LASTEXITCODE -ne 0) { throw 'Preview regression failed' }
$gameData = Join-Path (Split-Path $root -Parent) 'war3data'
$env:PATH = (Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin') + ';' + $env:PATH
$maps = @{
    worm = @('Maps/FrozenThrone/Scenario/(12)WormWar.w3x', 3)
    td = @('Maps/FrozenThrone/Scenario/(6)BlizzardTD.w3x', 3)
    chasers = @('Maps/Scenario/(4)WarChasers.w3m', 3)
    'chasers-default' = @('Maps/Scenario/(4)WarChasers.w3m', 0)
    'chasers-explored' = @('Maps/Scenario/(4)WarChasers.w3m', 2)
}
$results = @()
foreach ($case in $Cases) {
    if (!$maps.ContainsKey($case)) { throw "Unknown case: $case" }
    $map = $maps[$case][0]
    $visibility = $maps[$case][1]
    $evidence = Join-Path $OutputDirectory $case
    if (Test-Path -LiteralPath $evidence) { throw "Evidence already exists: $evidence" }
    New-Item -ItemType Directory -Path $evidence | Out-Null
    $ini = "[DataSources]`nCount=6`n"
    $archiveNames = @('war3.mpq','War3x.mpq','War3xLocal.mpq','war3patch.mpq')
    for ($i=0; $i -lt 4; $i++) { $ini += "Type0$i=MPQ`nPath0$i=`"$(Join-Path $gameData $archiveNames[$i])`"`n" }
    $ini += "Type04=Folder`nPath04=`"$(Join-Path $root 'resources')`"`nType05=Folder`nPath05=`"$gameData`"`n"
    $ini += "[GamingNetwork]`nServer=warsmash.net`n[Emulator]`nMaxPlayers=16`nGameVersion=1`nCatchCursor=0`nEnableMusic=0`nInputHotkeyMode=1`n"
    $iniPath = Join-Path $evidence 'probe.ini'
    [IO.File]::WriteAllText($iniPath, $ini, [Text.UTF8Encoding]::new($false))
    $mapFile = Join-Path $gameData $map
    $before = (Get-FileHash -LiteralPath $mapFile -Algorithm SHA256).Hash
    $arguments = @('-Xmx1800m', '-Dfile.encoding=UTF-8', '-Dwarsmash.mpq.backend=storm',
        ('-Djava.library.path=' + (Join-Path $root 'native\build-windows')),
        '-Dwarsmash.probe.exitAtSnapshot=true', '-Dwarsmash.probe.snapshotTicks=100000',
        '-cp', "$classes;$classpath", 'CustomGamePresentationTest', $map, "$visibility", $iniPath)
    $quotedArguments = $arguments | ForEach-Object { '"' + $_ + '"' }
    $process = Start-Process -FilePath (Get-Command java.exe).Source -ArgumentList $quotedArguments -WorkingDirectory $evidence -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $evidence 'launcher.log') -RedirectStandardError (Join-Path $evidence 'launcher-error.log')
    $watch = [Diagnostics.Stopwatch]::StartNew()
    while (!$process.WaitForExit(1000)) {
        if ($watch.Elapsed.TotalSeconds -gt 240) { $process.Kill(); throw "Runtime test timed out: $case" }
    }
    $resultFile = Join-Path $evidence 'result.txt'
    $message = if (Test-Path -LiteralPath $resultFile) { (Get-Content -LiteralPath $resultFile -Raw).Trim() } else { 'FAIL missing runtime result' }
    $unchanged = $before -eq (Get-FileHash -LiteralPath $mapFile -Algorithm SHA256).Hash
    $results += [pscustomobject]@{ case=$case; result=$message; originalUnchanged=$unchanged; mapSha256=$before; elapsedSeconds=[math]::Round($watch.Elapsed.TotalSeconds,1) }
    $results | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $OutputDirectory 'results.json') -Encoding UTF8
    Write-Output "$case : $message ; originalUnchanged=$unchanged"
    if (!$message.StartsWith('PASS ') -or !$unchanged) { throw "Runtime regression failed: $case" }
}
