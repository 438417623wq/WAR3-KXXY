Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$zip=[IO.Compression.ZipFile]::OpenRead((Join-Path $root '.review\upstream-main.zip'))
$result=New-Object 'System.Collections.Generic.List[string]'
try {
 foreach($entry in $zip.Entries){
  $path=$entry.FullName.Substring($entry.FullName.IndexOf('/')+1)
  if(!$path -or !($path.EndsWith('.java') -or $path.EndsWith('.gradle') -or $path.EndsWith('.properties') -or $path.EndsWith('.toc'))){continue}
  $local=Join-Path $root $path
  if(!(Test-Path -LiteralPath $local -PathType Leaf)){continue}
  $reader=New-Object IO.StreamReader($entry.Open());try{$old=$reader.ReadToEnd().Replace("`r`n","`n")}finally{$reader.Dispose()}
  $new=[IO.File]::ReadAllText($local).Replace("`r`n","`n")
  if($old -eq $new){continue}
  $result.Add('=== '+$path)
  $before=$old.Split("`n");$after=$new.Split("`n")
  $changes=Compare-Object $before $after -SyncWindow 5
  foreach($line in $changes){$result.Add($line.SideIndicator+' '+$line.InputObject)}
 }
}finally{$zip.Dispose()}
[IO.File]::WriteAllLines((Join-Path $root 'SOURCE_REVIEW_DIFF.txt'),$result)
Write-Output "Source review diff generated: $($result.Count) lines"
