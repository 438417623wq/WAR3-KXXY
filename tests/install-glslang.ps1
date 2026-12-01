$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$dir=Join-Path $root '.tools\glslang-16.6.0'
$archive=Join-Path $root '.tools\glslang-16.6.0.zip'
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$ProgressPreference='SilentlyContinue'
if(!(Test-Path -LiteralPath $archive)){
 Invoke-WebRequest 'https://github.com/KhronosGroup/glslang/releases/download/16.6.0/glslang-16.6.0-windows-x86_64-release.zip' -OutFile $archive
}
$expected='82bf434e69b9bb4829de7e2b4bc2c5e7a7861e53d66cf75e5cc70f5f694a8d9b'
if((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected){throw 'Official glslang archive SHA256 mismatch'}
Expand-Archive -LiteralPath $archive -DestinationPath $dir -Force
& (Join-Path $dir 'bin\glslang.exe') --version
if($LASTEXITCODE -ne 0){throw 'Validator failed to execute'}
Write-Output 'Pinned Khronos glslang 16.6.0 ready. Upstream release: https://github.com/KhronosGroup/glslang/releases/tag/16.6.0'
