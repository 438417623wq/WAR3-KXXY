# StormLib native backend — V4 module4 progress

2026-12-01. Native base-archive/full-patch reading verified. Map archive backend integration and stable runtime not complete.

## Reproducible dependencies

- Android NDK27.2.12479018 and CMake3.31.6 installed via sdkmanager; log v4-native-toolchain.log.
- StormLib9.41 pinned commit d60b7e6d3501474f4d92c7b9c752a37e78385f67, upstream https://github.com/ladislav-zezula/StormLib/commit/d60b7e6d3501474f4d92c7b9c752a37e78385f67 . Local source native/vendor/StormLib-<commit>, original MIT LICENSE retained.
- Downloaded codeload archive SHA256242ebbeb727a4e9c9ffe5f0cea43c9a138784cdd21ae7f8cfcdfa992a5444caa. This is observed archive digest, not an upstream release signature.
- native/CMakeLists.txt builds bundled compression/crypto dependencies and war3mpq JNI for ARM64.

## Implementation

StormNative declarations and native/storm_jni.cpp expose read-only archive/file handles, bounded64KiB JNI read buffers, size and explicit close. Mutex-protected registry uses integer IDs instead of exposing pointers. Archive close closes children. StormDataSource adapts streams/listfile/extraction to DataSource; normalizes separators and uses StormLib's MPQ case-insensitive lookup. MpqDataSourceDescriptor uses it when warsmash.mpq.backend=storm. Android sets this backend and now expects original war3patch.mpq. deploy-android.ps1 deploys full patch instead of extracting patch127.mpq.

Existing internal War3Map code still directly uses Java MPQArchive/MpqDataSource and getInputChannel for map transfer; that separate path has NOT yet been migrated. Windows shared JNI target specified but desktop native toolchain absent; cross-platform JNI not built yet. Don't claim all-map/full desktop backend complete.

## Original patch evidence

Original file66,191,252 bytes. PC and phone SHA25692704f1a11f6af45214b867434cb5d5754f43d875df5cf01152e2d9af60db695.

Phone independent StormProbe:
- (listfile):31,933 bytes,468 newline records, SHA256f6701362ad5f974e7a5d8eed86a81cef40332117c58d1a31295e76961862fb2a.
- Scripts/common.j:166,690 bytes, SHA2569cb04da1c75dd30025d96fec12b4302c2f6a1f1a8c864b66d6cf52c65ecde924.
- Scripts/Blizzard.j:451,847 bytes, SHA256d290865bd673f8394f4e6fb7b4d6720412fed3a447877523cec9e54e65b8e62c.
Evidence diagnostics/storm-probe-device.txt. Probe closed every file/archive handle.

## Integrated device test

v4-storm-integration-build.log built successfully (including mandatory58pair shader validation), installed on K60 Pro. PID19828:
- MENU_READY08:40:29, MAP_READY08:40:44.
- frames600/tick527,1200/tick739,1800/tick954,107units.
- **OOM08:41:35**, Java512MiB heap. Stack WorldScene.innerUpdate creating its snapshot list. This stack is allocation failure location, not proof the snapshot itself retains the whole heap. Need memory profiling before claiming root cause.
Evidence v4-storm-integration-runtime.log. Last screenshot was taken after crash and is NOT proof of successful map rendering. Previous geometry image remains separate evidence.

## Required next

Fix lifecycle/resource memory and achieve<400MiB/10cycles; migrate map archives (preserve raw upload channel API), ensure listfile-less protected maps classify correctly, desktop JNI build/probe, listfile resource coverage/hashes and missing-resource dedup. Update README when native build steps finalized. v0.2 not released.
