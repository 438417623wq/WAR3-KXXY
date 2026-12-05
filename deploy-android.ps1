param([string]$Serial='2d77a485',[string]$GameDirectory,[string]$Maps='melee',[switch]$SkipCore)
$ErrorActionPreference='Stop'
$workspace=Split-Path $PSScriptRoot -Parent
if(!$GameDirectory){
 $candidate=Get-ChildItem -LiteralPath $workspace -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'war3.mpq') } | Select-Object -First 1
 if(!$candidate){throw 'Specify -GameDirectory with the original Warcraft III game folder'}
 $GameDirectory=$candidate.FullName
}
$GameDirectory=(Resolve-Path -LiteralPath $GameDirectory).Path
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
$adb=Join-Path $sdk 'platform-tools\adb.exe'
$apk=Join-Path $PSScriptRoot 'android\build\outputs\apk\debug\android-debug.apk'
if(!(Test-Path -LiteralPath $apk)){throw 'Build first: gradlew.bat :android:assembleDebug'}
$assets=@(
 @{Source=(Join-Path $GameDirectory 'war3.mpq');Target='war3.mpq'},
 @{Source=(Join-Path $GameDirectory 'War3x.mpq');Target='War3x.mpq'},
 @{Source=(Join-Path $GameDirectory 'War3xLocal.mpq');Target='War3xLocal.mpq'},
 @{Source=(Join-Path $GameDirectory 'war3patch.mpq');Target='war3patch.mpq'}
)
if($SkipCore){$assets=@()}
$mapRoot=Join-Path $GameDirectory 'Maps'
$mapFiles=@()
if($Maps -eq 'all'){
 $mapFiles=@(Get-ChildItem -LiteralPath $mapRoot -Recurse -File | Where-Object { $_.Extension -in '.w3x','.w3m' })
}elseif($Maps -eq 'melee'){
 $mapFiles=@(Get-ChildItem -LiteralPath $mapRoot -Recurse -File | Where-Object { $_.Extension -in '.w3x','.w3m' -and $_.FullName -notmatch '[\\/](Download|Campaign)[\\/]' })
}else{
 $list=(Resolve-Path -LiteralPath $Maps).Path
 foreach($entry in (Get-Content -LiteralPath $list -Encoding UTF8)){
  $entry=$entry.Trim();if(!$entry -or $entry.StartsWith('#')){continue}
  $path=(Resolve-Path -LiteralPath (Join-Path $mapRoot $entry)).Path
  if(!$path.StartsWith($mapRoot.TrimEnd('\')+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Map list entry escaped Maps directory'}
  $item=Get-Item -LiteralPath $path
  if($item.Extension -notin '.w3x','.w3m'){throw "Not a map: $entry"}
  $mapFiles+=$item
 }
}
foreach($map in $mapFiles){$relative=$map.FullName.Substring($mapRoot.Length).TrimStart('\','/').Replace('\','/');$assets+=@{Source=$map.FullName;Target=('Maps/'+$relative)}}
Write-Output "Deploying $($mapFiles.Count) maps (selection=$Maps); listed files are not compatibility guarantees."
foreach($asset in $assets){if(!(Test-Path -LiteralPath $asset.Source)){throw "Missing source asset: $($asset.Source)"}}
& $adb -s $Serial install -r $apk
if($LASTEXITCODE -ne 0){throw 'APK install failed'}
& $adb -s $Serial shell am force-stop com.war3.mobile
$stage='/data/local/tmp/war3-native'
& $adb -s $Serial shell mkdir -p $stage
if($LASTEXITCODE -ne 0){throw 'Cannot create staging directory'}
& $adb -s $Serial shell run-as com.war3.mobile mkdir -p files/War3/Maps
if($LASTEXITCODE -ne 0){throw 'Cannot create app private directory (debug APK required)'}
foreach($asset in $assets){
 $source=(Resolve-Path -LiteralPath $asset.Source).Path
 $expected=(Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash.ToLowerInvariant()
 $remote=$stage+'/'+$expected
 $target='files/War3/'+$asset.Target
 if($target.Contains("'") -or $target.Contains("`n") -or $target.Contains("`r")){throw 'Unsupported control/quote in map path'}
 $parent=$target.Substring(0,$target.LastIndexOf('/'))
 & $adb -s $Serial shell "run-as com.war3.mobile mkdir -p '$parent'"
 if($LASTEXITCODE -ne 0){throw "Cannot create map parent: $parent"}
 & $adb -s $Serial push $source $remote
 if($LASTEXITCODE -ne 0){throw "Asset push failed: $source"}
 # Read-only sources keep mode 444 after push, so an existing target needs to be replaced rather than rewritten.
 & $adb -s $Serial shell "run-as com.war3.mobile cp -f '$remote' '$target'"
 if($LASTEXITCODE -ne 0){throw "Private copy failed: $source"}
 $deviceHash=& $adb -s $Serial shell "run-as com.war3.mobile sha256sum '$target'"
 if($LASTEXITCODE -ne 0 -or !$deviceHash -or ($deviceHash -split '\s+')[0] -ne $expected){throw "SHA256 mismatch: $source"}
 Write-Output "Verified SHA256: $($asset.Target)"
 # Only the exact staging file pushed and verified above is removed.
 if(!$remote.StartsWith('/data/local/tmp/war3-native/')){throw 'Unexpected cleanup path'}
 & $adb -s $Serial shell rm $remote
 if($LASTEXITCODE -ne 0){throw "Staging cleanup failed: $remote"}
}
& $adb -s $Serial shell input keyevent KEYCODE_WAKEUP
& $adb -s $Serial shell wm dismiss-keyguard
& $adb -s $Serial shell am start -n com.war3.mobile/.AndroidLauncher
if($LASTEXITCODE -ne 0){throw 'Launch failed'}
