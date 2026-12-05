param(
    [Parameter(Mandatory=$true)][string]$ConfigPath,
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [string]$Serial = '2d77a485',
    [string]$MapPath = 'Maps/SkillRegression/All-Units.w3x',
    [string]$LocalMap = 'E:\deepseek-harness\WAR3\_maps\All-Units.w3x',
    [int]$TimeoutSeconds = 240,
    # Long original maps keep the scenario alive past the timeout; their summary can land a few
    # seconds late, so poll this long after the deadline before declaring the run unfinished.
    [int]$GraceSeconds = 90
)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$package = 'com.war3.mobile'
if ($Serial -notmatch '^[a-zA-Z0-9_.:-]+$') { throw 'Unsupported device serial' }
$config = Get-Content -LiteralPath $ConfigPath -Raw -Encoding UTF8 | ConvertFrom-Json
$name = [IO.Path]::GetFileNameWithoutExtension($ConfigPath)
if ($name -notmatch '^[a-z0-9-]+$') { throw 'Scenario filename must use lowercase ASCII letters, numbers and hyphens' }
# The path is wrapped in single quotes for the device shell, so parentheses in
# original map names are safe; quotes and shell metacharacters are rejected here.
if ($MapPath -notmatch '^Maps/[a-zA-Z0-9_ ./()\-]+$' -or $MapPath.Contains('..')) { throw 'Unsupported map path' }
$remoteMap = "'" + $MapPath + "'"
if (Test-Path -LiteralPath $OutputDirectory) { throw 'Output directory must be new' }
New-Item -ItemType Directory -Path $OutputDirectory | Out-Null
function Invoke-Adb {
    param([string[]]$Arguments)
    # adb reports transfer progress on stderr. Under a PowerShell redirection that becomes
    # an error record, so only the exit code decides success here.
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $text = & $adb -s $Serial @Arguments 2>&1 | ForEach-Object { $_.ToString() }
    $code = $LASTEXITCODE
    $ErrorActionPreference = $previous
    if ($code -ne 0) { throw "adb failed ($code): $($Arguments -join ' ')" }
    return ($text -join "`n")
}
function Export-DeviceFile {
    param([string]$Remote, [string]$Destination)
    if ($Remote -notmatch '^[a-zA-Z0-9_./-]+$') { throw 'Unsupported evidence path' }
    $start = New-Object Diagnostics.ProcessStartInfo
    $start.FileName = $adb
    $start.Arguments = "-s $Serial exec-out run-as $package cat $Remote"
    $start.UseShellExecute = $false
    $start.RedirectStandardOutput = $true
    $process = [Diagnostics.Process]::Start($start)
    $file = [IO.File]::Create($Destination)
    try { $process.StandardOutput.BaseStream.CopyTo($file) } finally { $file.Dispose() }
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) { throw "Cannot export $Remote" }
    $process.Dispose()
}
function Read-Rows {
    param([string[]]$Lines)
    # While the app is still appending, the last line can be truncated. Parse line by line so one
    # partial record drops only itself instead of discarding every result the run already reported.
    $list = New-Object System.Collections.ArrayList
    foreach ($line in $Lines) {
        if (-not $line -or -not $line.Trim()) { continue }
        try { [void]$list.Add(($line | ConvertFrom-Json)) } catch { }
    }
    return ,$list.ToArray()
}
Invoke-Adb @('shell','dumpsys','package',$package) | Set-Content -LiteralPath (Join-Path $OutputDirectory 'package.txt') -Encoding UTF8
$hash = (Get-FileHash -LiteralPath $ConfigPath -Algorithm SHA256).Hash.ToLowerInvariant()
$stage = '/data/local/tmp/war3-scenario-' + $hash + '.json'
$target = 'files/diag/scenario-input/' + $name + '.json'
Invoke-Adb @('shell','am','force-stop',$package) | Out-Null
Invoke-Adb @('shell','run-as',$package,'mkdir','-p','files/diag/scenario-input','files/diag/scenario') | Out-Null
Invoke-Adb @('push',$ConfigPath,$stage) | Out-Null
Invoke-Adb @('shell','run-as',$package,'cp',$stage,$target) | Out-Null
$actualHash = (Invoke-Adb @('shell','run-as',$package,'sha256sum',$target)).Split()[0]
if ($actualHash -ne $hash) { throw 'Device scenario hash mismatch' }
$mapHash = (Invoke-Adb @('shell','run-as',$package,'sha256sum',("'files/War3/" + $MapPath + "'"))).Split()[0]
if ($mapHash -ne (Get-FileHash -LiteralPath $LocalMap -Algorithm SHA256).Hash.ToLowerInvariant()) { throw 'Device map differs from the original' }
$previous = (Invoke-Adb @('shell','run-as',$package,'ls','files/diag/scenario')) -split "`n"
# A screen that sleeps or locks while the map loads pauses the activity, and libGDX then
# kills a process whose render thread is busy loading.
Invoke-Adb @('shell','input','keyevent','KEYCODE_WAKEUP') | Out-Null
Invoke-Adb @('shell','wm','dismiss-keyguard') | Out-Null
Invoke-Adb @('shell','am','start','-W','-n',($package + '/.AndroidLauncher'),'--es','map',$remoteMap,'--es','scenario',$name) | Set-Content -LiteralPath (Join-Path $OutputDirectory 'launch.txt') -Encoding UTF8
$devicePid = Invoke-Adb @('shell','pidof',$package)
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$rows = @()
$directory = $null
while ((Get-Date) -lt $deadline) {
    $current = (Invoke-Adb @('shell','run-as',$package,'ls','files/diag/scenario')) -split "`n"
    $matchesFound = @($current | Where-Object { $_ -notin $previous -and $_.StartsWith($name + '.json-') })
    if ($matchesFound.Count -gt 1) { throw 'Ambiguous scenario evidence directories' }
    if ($matchesFound.Count -eq 1) {
        $directory = 'files/diag/scenario/' + $matchesFound[0]
        $ErrorActionPreference = 'Continue'
        $text = & $adb -s $Serial shell run-as $package cat ($directory + '/results.jsonl')
        $ErrorActionPreference = 'Stop'
        $rows = Read-Rows @($text)
        if (@($rows | Where-Object { $_.event -eq 'summary' }).Count -gt 0) { break }
    }
    Start-Sleep -Seconds 2
}
# The evidence directory appears when the run starts, so a scenario that outlives the timeout is
# still finishing rather than missing: keep reading briefly instead of reporting a phantom failure.
$graceDeadline = (Get-Date).AddSeconds($GraceSeconds)
while ($directory -and @($rows | Where-Object { $_.event -eq 'summary' }).Count -eq 0 -and (Get-Date) -lt $graceDeadline) {
    Start-Sleep -Seconds 2
    $ErrorActionPreference = 'Continue'
    $graceText = & $adb -s $Serial shell run-as $package cat ($directory + '/results.jsonl')
    $ErrorActionPreference = 'Stop'
    $graceRows = Read-Rows @($graceText)
    if (@($graceRows | Where-Object { $_.event -eq 'summary' }).Count -gt 0) { $rows = $graceRows }
}
if ($directory) {
    $files = (Invoke-Adb @('shell','run-as',$package,'ls',$directory)) -split "`n"
    foreach ($filename in $files) {
        if ($filename -match '^[a-zA-Z0-9_.-]+\.(png|jsonl)$') {
            Export-DeviceFile ($directory + '/' + $filename) (Join-Path $OutputDirectory $filename)
        }
    }
    # The export happens after the poll loop, so the pulled copy can be newer than the last read.
    $localRows = Join-Path $OutputDirectory 'results.jsonl'
    if ((Test-Path -LiteralPath $localRows) -and @($rows | Where-Object { $_.event -eq 'summary' }).Count -eq 0) {
        $rows = Read-Rows @(Get-Content -LiteralPath $localRows -Encoding UTF8)
    }
}
if ($devicePid -match '^\d+$') {
    Invoke-Adb @('logcat','-d',('--pid=' + $devicePid)) | Set-Content -LiteralPath (Join-Path $OutputDirectory 'logcat.txt') -Encoding UTF8
}
$summaries = @($rows | Where-Object { $_.event -eq 'summary' })
$failures = @($rows | Where-Object { $_.status -eq 'FAIL' })
$passed = $summaries.Count -eq 1 -and $summaries[0].status -eq 'PASS' -and $failures.Count -eq 0
$log = Join-Path $OutputDirectory 'logcat.txt'
if ((Test-Path -LiteralPath $log) -and (Select-String -LiteralPath $log -SimpleMatch 'FATAL EXCEPTION' -Quiet)) { $passed = $false }
$result = [ordered]@{ status = $(if ($passed) { 'PASS' } else { 'FAIL' }); mapSha256 = $mapHash; configSha256 = $hash; summary = $summaries; failures = $failures; evidence = $directory }
$result | ConvertTo-Json -Depth 30 | Set-Content -LiteralPath (Join-Path $OutputDirectory 'result.json') -Encoding UTF8
$result | ConvertTo-Json -Depth 30 | Write-Output
if (!$passed) { exit 1 }
