# Native dependencies

StormLib9.41, exact upstream commit `d60b7e6d3501474f4d92c7b9c752a37e78385f67`.
Source: https://github.com/ladislav-zezula/StormLib . Vendored directory retains original MIT LICENSE and all source dependency notices. Archive SHA256 observed: `242ebbeb727a4e9c9ffe5f0cea43c9a138784cdd21ae7f8cfcdfa992a5444caa`.

Required Android SDK packages:

```
sdkmanager "ndk;27.2.12479018" "cmake;3.31.6"
```

Android Gradle externalNativeBuild uses the pinned NDK/CMake and native/CMakeLists.txt, bundled compression/crypto source, and arm64-v8a ABI. No prebuilt third-party MPQ library is trusted or copied from a simulator.

`storm_jni.cpp` is project integration code. Engine references via StormNative and StormDataSource in core. MPQ operations are read-only. Library platform error API is SErrGetLastError (not Windows GetLastError), required on Android.

Windows JNI has now been built and tested using LLVM-MinGW20261117 UCRT x86_64, downloaded from https://github.com/mstorsjo/llvm-mingw/releases/tag/20261117 . Verified official GitHub asset digest SHA256 `4d002e330a0f703625aa5ccbc37e96f8f824413e163bfc7336774aabd2c3a412`. Compiler unpacked in `.tools/llvm-mingw-20261117-ucrt-x86_64`. Build: `tests/build-storm-desktop.ps1` with JAVA_HOME set. Uses Unicode Windows archive paths and outputs native/build-windows/war3mpq.dll. JavaExec tasks set java.library.path plus compiler runtime DLL directory in PATH; these runtime DLLs must be considered if packaging desktop executables.

Tasks `:desktop:mapMetadataStormBaseline` and `:desktop:verifyStormArchive` tested the native library. Original patch listfile bytes/script hashes match Android, but listfile names are malformed and cannot be treated as a valid complete index. Base-name cross-check resolves408patch resources with no read errors, not proof of complete resource coverage. Map internal archive migration now implemented on Android/desktop under storm backend.
