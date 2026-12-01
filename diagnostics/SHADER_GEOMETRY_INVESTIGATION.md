# V4 shader / geometry investigation

2026-12-01. Module3 implementation progress; visual/GPU capture acceptance incomplete.

## Concrete buffer bug

SetupGeosets passed float-array element counts as glBufferSubData byte sizes; position, normal, UV and tangent uploads had one quarter the required byte count, and short index uploads half. Big-node integer skin data also lacked its4x factor. Android respects the byte count. The desktop LWJGL backend instead calls typed-buffer overloads without using the explicit size argument (confirmed javap output diagnostics/lwjgl-buffer-reference.txt lines235–292), hiding this bug on PC.

Fixed all typed lengths in SetupGeosets, lightning ShortBuffer index upload and software terrain vertex allocation. This provides a concrete explanation for incomplete mesh uploads on Android. Runtime still requires visual inspection/capture to establish whether every reported distortion is gone.

## Shader bodies

- Shader arithmetic/interface modernization now in shared core source. No per-expression runtime GLES regex patches.
- Shared ShaderDialect selects version330 desktop or300es and precision preamble only. It strips any old version headers without rewriting expressions.
- GLESShader compatibility wrapper delegates to ShaderDialect. mobile-core no longer patches shader bodies or version literals during generation.
- Fixed uninitialized matrix accumulation in shared vertex-group helper and zero-bone fallback.
- Bone matrices read with integer-coordinate texelFetch rather than normalized coordinates.
- All engine factory families exported by ShaderInventory: menu/game standard/extended models, shadow variants, particles/ribbon/splats, HD/debug modes, terrain, cliffs, water, UberSplat, lightning, simple instancing and dynamic shadows.

## Offline validation

Khronos glslang16.6.0 windows release, SHA25682bf434e69b9bb4829de7e2b4bc2c5e7a7861e53d66cf75e5cc70f5f694a8d9b, source https://github.com/KhronosGroup/glslang/releases/tag/16.6.0 . Bootstrap tests/install-glslang.ps1 verifies official archive digest. Set GLSLANG_VALIDATOR for another host validator executable.

29 program pairs x2 targets =58 compile/link checks, all pass. Artifact diagnostics/shader-inventory/gradle-validation.txt. Android preBuild depends on desktop:validateShaders; failure aborts packaging. First validation caught missing modern UberSplat fragment output declaration, which was fixed.

Inventory covers the named runtime shader factories, not every imaginable future custom shader or every LibGDX internal UI implementation. GPU hardware resource limits and driver correctness are not proved by offline compile.

## Device regression

- v4-geometry-build.log success, installed on K60 Pro. PID12068, Adreno740.
- v4-geometry-runtime.log: GL_PROFILE_ENABLED, MENU_READY07:19:16, map request, MAP_READY07:19:30.
- v4-geometry-process.log: MAP_RUNNING600/1200/1800 frames, ticks520/740/957, units107; no captured War3GL error.
- First screenshot was a loading transition, NOT a final render. Later screenshot diagnostics/geometry-fixed-map2.png contains battle UI per OCR.
- Timing/FPS with profiler active is diagnostic only, not accepted performance.
- RenderDiagnostics now tracks bound shader identity rather than latest compile. That final small change is being rebuilt; no additional runtime claim yet.

## Remaining

RenderDoc/AGI frame capture, pixel-aligned desktop/device comparison, CPU/GPU geometry bounds evidence, terrain texture sampling/unit constraints and multi-map variants. BLP0/complete patch/707map matrix/memory criteria remain outside this partial completion.
