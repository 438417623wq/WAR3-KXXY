# All-map metadata baseline and Android runtime batch

2026-12-01. Evidence stage levels are intentionally separate.

## Desktop CPU parser baseline

`gradlew.bat :desktop:mapMetadataBaseline`

- Shared MapMetadataProbe checks archive open, W3I, W3E, WPM, DOO, UNITS, JASS entry existence.
- All707local maps processed.674complete,32failedUNITS,1failedW3I.
- `diagnostics/map-compat/desktop-metadata.jsonl` contains one result/map with last successful stage, failed stage, exception chain and duration. Summary desktop-metadata-summary.json.
- Unit-missing cases now explicitly check war3mapUnits.doo and report missing entry rather than a null-pointer. This strict probe does not infer protection, memhack or impossibility from missing unit data. Some maps create units only in script.
- No rendering, JASS execution/config/main or300ticks in this baseline. Java MPQ backend used on desktop, native StormLib on phone; differences are not automatically Android bugs.
- First compile failed because DataSource did not implement Closeable although it declared close; now interface extends java.io.Closeable and map ownership is explicit. Full rerun v4-map-metadata-baseline3.log successful.

## Android runner

`tests/android_map_batch.py` launches a fresh app process for every map. It:
1.validates source under Maps, stages with safe SHA-derived name, checks phoneSHA256;
2.starts correct map path; waits for matching MapCompatReport JSON;
3.records 300simulated ticks, timeout/process exit/harness errors separately;
4.samples meminfo Java Heap Alloc column (not committed Size or PSS), saves actual PID log;
5.saves a screenshot on successful future runs (initial three-map smoke predated screenshot hook).

This tool never interpolates original map names into device shell commands. subprocess output redirected to files, no pipe-based child capture. Each result written immediately, resumable by result.json existence. Existing result.json files are skipped, including failures; rerun failed cases in a separate output directory to preserve evidence. This is NOT same-process exit/reentry or10cycle validation.

## First actual Android smoke

- Maps/(10)DustwallowKeys.w3m:RUN_300_TICKS; sampled Java allocation maximum338186KiB (~330MiB).
- Maps/(12)DivideAndConquer.w3m:RUN_300_TICKS;352154KiB (~344MiB).
- Maps/(12)IceCrown.w3m:RUN_300_TICKS;343986KiB (~336MiB).

All are actual stage records in android-smoke/results.jsonl, separate per-map progress/log/memory files in SHA path subdirectories. Sampled maxima are not exact peaks. Assets/AI/sound/visual correctness NOT accepted. UI startup or parsed metadata does not count as300ticks.

## Matrix merging

`tests/merge_map_evidence.py` merges desktop JSONL and Android JSONL into map-matrix.csv with hash validation. Latest summary:674metadata complete,32unit-stage failures,1info-stage failure; Android3formal300tickmilestones +1earlier observedAmazonia; remaining703PENDING. Does not claim a95%gameplaypassrate.

## Current running work

All170directory-standard-candidate maps launched as a background batch, output android-smoke (resumes after first3). Batch job ID recorded in V4_IMPLEMENTATION_STATUS.md. Do not install/restart app or use phone during it; coordinate kill or completion before any device mutation. Desktop-only analysis may proceed concurrently. Full707runtime, desktopruntimebaseline, mapBatchintent, protected-map classification and same-processcycles remain pending.
