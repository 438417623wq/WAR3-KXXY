# V4 map deployment / picker / test recorder

2026-12-01. Multi-map infrastructure started; 707 runtime matrix NOT complete.

## Inventory

`tests/map_inventory.py --maps ../war3data/Maps --output diagnostics/map-compat`

Inventory:707 map files,1,584,859,421bytes. Directory categories:170 standard-candidate,109campaign,428custom. Categories are directory heuristics, not gameplay classification. diagnostics/map-compat/map-matrix.csv includes every file path/size/SHA256 and explicit PENDING desktop/Android states. inventory.json originally runtime_tested0 refers to inventory-generation time, not live run aggregation. One later observed Amazonia Android run is recorded with separate evidence JSON. Do not call this a completed compatibility matrix.

## Deployment

`deploy-android.ps1 -Maps melee|all|path/to/list.txt [-SkipCore] [-GameDirectory ...]`

- Default melee selects map files outside Download and Campaign directories; this is standard-candidate selection, not parsed melee flag.
- list file UTF8 paths relative to Maps, blank/comments allowed; path must remain under Maps and have w3x/w3m suffix.
- Directory structure preserved. Staging uses source SHA256 as safe ASCII filename. Parent map paths and copy/sha commands single-quoted, newline/quote names explicitly rejected rather than interpolated unsafely.
- Every file verified SHA256 after app-UID private copy. No source asset deletion. Private storage retained because external folder ownership regression needs a separate tested solution.
- tests/maps-smoke.txt includes EchoIsles,Amazonia,EmeraldGardens. List+SkipCore end-to-end PASS, v4-map-picker-deploy.log. Existing EchoIsles short alias remains from earlier tests.

## App-native map browser

New MapPicker.java launched by toolbar 地图 button. Recursively lists deployed maps, searchable. Selection only allowed from menu; starting another map during battle is blocked with explanatory message. Listing does not assert compatibility. Screenshot diagnostics/picker-list.png and UI hierarchy diagnostics/picker-list.xml prove actual deployed entries.

Actual picker selects Maps/FrozenThrone/(2)Amazonia.w3x at09:26:33 PID27416, v4-picker-amazonia-start.log. Runtime log v4-picker-amazonia-runtime.log records108units, frames4800–10200/ticks1894–3815 through09:29:55. This establishes an Android simulation milestone, not combat/AI/assets validation. diagnostics/map-compat/amazonia-runtime-evidence.json ties matrix row to logs.

## Shared runtime recorder

MapCompatReport.java uses Gdx cross-platform files/logging and JSON. Tracks REQUESTED, MAIN_INITIALIZED, and RUN_300_TICKS relative to first simulated tick. Called from menu start and map frame loop; output app files/diag/maps/latest.json.

Important: engine may catch script errors internally; MAIN_INITIALIZED means entry call returned, not zero JASS warnings. RUN_300_TICKS means simulation tick advancement; it is not a full compatibility PASS. Recorder currently latest-run only, no full stage pipeline/batch orchestrator yet. MPQ/w3i/w3e/doo/JASS stages and crash classification/timeout need adding. No mapBatch intent implemented yet.

## Next

Collect latest recorder result after EchoIsles, build isolated desktop/headless probe and device batch runner with per-map evidence, classify stages and failures without replacing PENDING with assumed pass. Need all707 desktop baseline plus Android comparison,95% standard candidate run acceptance, lifecycle10cycles and memory peaks. No v0.2 release yet.
