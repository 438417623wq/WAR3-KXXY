# BLP JPEG alpha investigation — V4 module 2

2026-12-01. This records decoder evidence, not full rendering acceptance.

## Confirmed behavior

- Desktop BLP plugin calls JPEG `readRaster` with source bands `[2,1,0,3]`. It uses raw JPEG components and does not interpret BLP's four channels as CMYK.
- Prior Android implementation called BitmapFactory (Skia), then swapped red/blue. This cannot recover the fourth alpha channel after colour conversion.
- 66 real mobile menu texture dumps were compared with the desktop plugin. Eight JPEG BLPs had alpha mismatches. Comparison: `diagnostics/before-jpeg-fix/comparison.json`.
- Special actual fixture `UI/Glues/SinglePlayer/Campaign-Fade/Campaign-Fade.blp` has BLP1 JPEG alpha header0 but meaningful fourth component. Desktop reader constructs its JPEG processor with alpha8 unconditionally. New decoder preserves the actual fourth component even for header0, matching the reference.

## Implementation

`RawJpeg.java`: pure Java 8-bit baseline sequential Huffman JPEG decoder. Quantization/Huffman tables, entropy bit stuffing, restart intervals, DC prediction, zigzag/AC runs, separable IDCT, raw component planes; interleaved and component-separated scans. No YCbCr/CMYK colour conversion.

`ClassicBlp.java`: BLP1 palette0/1/4/8 alpha and embedded/shared-header JPEG mip0. Raw JPEG components mapped B,G,R,A to ARGB. Existing BitmapFactory path remains only for ordinary PNG/JPEG inputs, not BLP.

Malformed data rejects with IOException. Progressive/arithmetic/lossless JPEG unsupported. Subsampled component sampling currently nearest-neighbour: real fixture tests do not establish broader subsampled BLP compatibility. BLP0 external mip files and selecting nonzero mips remain pending; no support claim.

## Pixel reference test

- 122 actual MPQ BLP textures: terrain, trees, particles, UI, team colors, units and all 66 prior device-dump paths.
- Reference bytes are the desktop plugin's raw ColorModel component values, before a linear/sRGB conversion. Original forceBufferedImagesRGB(getRGB(...)) round trip introduced another rounding step; that is not a decoder error and was removed from the test oracle.
- Result: **122 passed, 0 failed**, max error <=1 across every RGBA channel. Output `diagnostics/texture-reference/portable-comparison.tsv`.
- Palette and JPEG references are both included. Windows-host pure decode time about0.6–0.8s for this set; NOT phone performance measurement.
- Smoke tests: 1/3/4 components, DC blocks, restart markers, separate scans, truncation, progressive rejection, oversized shared header. PASS.
- Android diagnostic dump now includes raw RGBA sidecars as authoritative pixel evidence; Bitmap PNG may premultiply low-alpha RGB.

## Reproduce

```
gradlew.bat :desktop:textureReference
javac -d tests/classes mobile-image/src/com/etheller/warsmash/portable/BufferedImage.java mobile-image/src/com/etheller/warsmash/portable/RawJpeg.java mobile-image/src/com/etheller/warsmash/portable/ClassicBlp.java tests/RawJpegSmokeTest.java tests/BlpReferenceTest.java
java -cp tests/classes RawJpegSmokeTest diagnostics/texture-reference/000.blp
java -cp tests/classes BlpReferenceTest diagnostics/texture-reference
```

Actual decoded fixtures are proprietary local test data, not intended for public distribution.

## Device regression (completed this round)

- Current Android build and desktop classes pass (`v4-jpeg-device-build.log`).
- PID9727 logs MENU_READY07:05:33, touch map request07:06:29, MAP_READY07:06:44 and MAP_RUNNING600 frames/tick532/107units at07:07:06. GLProfiler enabled; no War3GL errors in the captured run. Not a full geometry acceptance or performance benchmark.
- Post-fix raw RGBA output matches **66/66** desktop texture references at max channel error<=1. JPEG alpha mismatch count fell from8 to0. Evidence `diagnostics/after-jpeg-fix/comparison.json` and `diagnostics/device-jpeg-fixed/diag/textures/*.rgba`.
- Screenshots `diagnostics/jpeg-fixed-menu.png` and `diagnostics/jpeg-fixed-map.png`. Human/image-capable geometry comparison still needed; don't call black blocks/tree geometry fixed based only on decoder tests.

## Still required

Actual menu/map visual regression, BLP0/external mip support, broader mip sampling and geometry/shader diagnostics. Module2 and V4 are not complete merely because pixel tests pass.
