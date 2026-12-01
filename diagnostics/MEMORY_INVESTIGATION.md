# V4 memory investigation / native map archive progress

2026-12-01. Sparse path node fix verified on one map, not peak/ten-cycle acceptance.

## Heap evidence

Captured HPROF automatically at MAP_READY using debug-only --ez heapDump true. Device snapshot825,173,877 bytes exported to diagnostics/map-ready.hprof. Python mmap parser tests/hprof_histogram.py reads Android HPROF subrecords and emits shallow-size estimates diagnostics/heap-histogram.json. It is NOT a dominator/retained-size analyzer and includes snapshot objects potentially pending collection.

Dominant families:
-6,305,808 CPathfindingProcessor$Node:288.7MiB estimated shallow.
-6,305,808 Point2D$Float:144.3MiB.
-12,320 Node[] arrays:24.1MiB.

Source confirms each pathfinding processor eagerly fills both cell and corner node grids. This is concrete allocation evidence, stronger than assuming the OOM allocation stack was the retention root.

## Fix

CPathfindingProcessor now keeps its grids but creates Node/Point only on visited A* cells, caches them for identity and reuses job state. All direct searchGraph cell references replaced by helper, cell/corner world mapping preserved. Fixed j<=length boundary to j<length while touching goal-neighbor path. No A* heuristic/order rewrite.

Independent desktop structural test testPathGridAllocation passes: initial cells null, cache identity stable, corner/cell distinct, exact mapped coordinates, only2 visited nodes allocated.

Actual Android touch regression with full original patch and native map backend:
- PID24927 MAP_READY09:10:06, simulation continues through9000frames/tick3316 at09:12:48.
- Real touch selects worker3414478 at09:12:07 and sends right target; world (-5448.492,3385.8457) ->(-5202.441,3163.0283), projection matches target1360,550 at09:12:16.
- Before move sample Java heap Alloc175,923KiB (~171.8MiB), Size274,227KiB (~267.8MiB).
- After move Alloc176,518KiB (~172.4MiB), Size274,822KiB (~268.4MiB).
- Evidence diagnostics/lazy-path-memory.log, lazy-path-memory-after-move.log and v4-lazy-path-move.log.
- Process PSS ~734MiB includes native/graphics. Do NOT mislabel Java allocation as total process footprint.

These are point samples, not measured Java heap peak.4v4,10cycles and long combat remain pending.

## Map backend / stream lifecycle

War3Map now supports StormDataSource for both string and File constructors under storm property. It materializes archive file if needed, avoids copying whole map to Java heap, and exposes independent getRawMapChannel for checksum/upload. MenuUI upload and War3Map checksum use this; close releases only map-owned archive/channel, not shared base game data.

ModelViewer synchronous typed/generic loading now owns streams with try-with-resources. Sound callback consumes its input synchronously via cached file bridge. Need broader stream leak checks across all parser paths and lifecycle unload verification.

Current build v4-lazy-path-build.log passes Android+required shader validation; desktop structural test v4-path-grid-test2.log passed. First test invocation failed due missing ANDROID_HOME, corrected then rerun successfully.
