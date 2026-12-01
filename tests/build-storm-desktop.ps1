param([switch]$ConfigureOnly)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
$cmake=Join-Path $sdk 'cmake\3.31.6\bin\cmake.exe'
$ninja=Join-Path $sdk 'cmake\3.31.6\bin\ninja.exe'
$compiler=Join-Path $root '.tools\llvm-mingw-20261117-ucrt-x86_64\bin'
if(!(Test-Path -LiteralPath $compiler)){throw 'Install pinned llvm-mingw toolchain first; see native/DEPENDENCIES.md'}
if(!$env:JAVA_HOME){throw 'Set JAVA_HOME to the Windows JDK used to run the engine'}
$env:PATH=$compiler+';'+$env:PATH
$build=Join-Path $root 'native\build-windows'
$compiler=$compiler.Replace('\','/')
& $cmake --fresh -S (Join-Path $root 'native') -B $build -G Ninja "-DCMAKE_MAKE_PROGRAM=$($ninja.Replace('\','/'))" "-DCMAKE_C_COMPILER=$compiler/x86_64-w64-mingw32-clang.exe" "-DCMAKE_CXX_COMPILER=$compiler/x86_64-w64-mingw32-clang++.exe" "-DCMAKE_RC_COMPILER=$compiler/x86_64-w64-mingw32-windres.exe" '-DCMAKE_BUILD_TYPE=Release' "-DJAVA_HOME=$($env:JAVA_HOME.Replace('\','/'))"
if($LASTEXITCODE -ne 0){throw 'Desktop CMake configuration failed'}
if(!$ConfigureOnly){& $cmake --build $build --parallel 4;if($LASTEXITCODE -ne 0){throw 'Desktop JNI build failed'}}
