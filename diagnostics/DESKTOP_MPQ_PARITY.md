# Desktop/native MPQ parity and patch index caveat

2026-12-01. Exact same StormLib9.41 commit now built for AndroidARM64 and Windowsx86_64.

## Windows build

LLVM-MinGW20261117 UCRT downloaded from official GitHub release; SHA2564d002e330a0f703625aa5ccbc37e96f8f824413e163bfc7336774aabd2c3a412 verified. Workspace-local compiler, no global PATH changes. CMake/JDK JNI headers, static bundled Storm dependencies, Unicode Windows archive path support; build script tests/build-storm-desktop.ps1. Original attempt failed on Windows backslash CMake resource-compiler escape; normalized tool paths and fresh configuration fixed it. Final build v4-storm-desktop-rebuild.log successful. Source later reviewed for GetStringChars length (Windows std::wstring now guaranteed terminated).

## Desktop all707 metadata with StormLib

`:desktop:mapMetadataStormBaseline` success v4-storm-desktop-metadata.log. Same707files,674complete33strictfailures. One different stage outcome:

Maps/Download/Dota AI/DotA AI6.88AlphaE.w3x (exact path in JSON) failed at W3I under Java HashTable null; StormLib parses W3I,W3E,WPM,DOO then strict probe fails because war3mapUnits.doo absent. No runtime/combat claim. diagnostics/map-compat/backend-metadata-comparison.json includes exact records. Both metadata probes still omit rendering/JASSruntime.

## Important correction: readable listfile bytes are NOT a healthy index

Previous StormProbe established bytes readable, not that names valid. Full listed-entry verification found1readable(listfile itself),482unresolved names. Names contain obvious malformed strings and control chars. These must not be silently reported as complete enumeration. Evidence diagnostics/storm-desktop-verification/summary.txt and patch-entry-reads.tsv (binary/control chars possible; inspect safely). No conclusion yet whether original stored index, compression behavior or another issue causes this; Android and Windows produce identical hashes, so not Android-only output discrepancy.

Original patch SHA25692704f1a11f6af45214b867434cb5d5754f43d875df5cf01152e2d9af60db695. Probe matches across both platforms:
- listfile31933bytes468newline, SHA f6701362ad5f974e7a5d8eed86a81cef40332117c58d1a31295e76961862fb2a
- common.j166690bytes SHA9cb04da1c75dd30025d96fec12b4302c2f6a1f1a8c864b66d6cf52c65ecde924
- Blizzard.j451847bytes SHA d290865bd673f8394f4e6fb7b4d6720412fed3a447877523cec9e54e65b8e62c

Case/separator aliases Scripts\\common.j vs scripts/common.J byte-equivalent.

## Independent known-name recovery

Union base MPQ listfiles supplies17130known candidate paths. Probe against original patch resolves408resources, all408stream-read to EOF and SHA256 recorded with0readerrors. Evidence diagnostics/storm-desktop-crosscheck/patch-known-resource-reads.tsv, known-resource-summary.txt, probe.txt. This is partial resource recovery, not a proof every patch resource identified or correct.

## Android ongoing batch (not disturbed)

One phone batch pwsh-b4330f005e1e4e83 continues170standard candidates, stored results resumable; latest inspected count11RUN_300_TICKS. Do not mutate device while it runs. The new Windows-only JNI source paths were not installed on phone; no effect on running test.

## Next

Validate suspect listfile independently (e.g raw compression / independent implementation), recover names without claiming unsupported data corrupt by assumption; desktop runtime batch still needed. Merge new Storm metadata as separate backend evidence rather than erasing Java baseline. Native modules/license/build instructions need final source/artifact packaging at release. V4 remains active.
