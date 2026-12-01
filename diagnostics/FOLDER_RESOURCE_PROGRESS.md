# Folder resource names and runtime evidence merge

2026-12-01. Source changes tested independently; full APK not rebuilt while batches active.

## Directory lookup

FolderDataSource now normalizes separators and case into an index while preserving actual host path. Stream,File,Directory,ByteBuffer and has all use same resolution. Original Files.walk now closed by try-with-resources. Drive/absolute/root traversal requests rejected; real-path resolution rejects external-root symlinks. Identical case-folded paths with different real names rejected as ambiguous rather than arbitrarily chosen.

Inventory remains a startup snapshot. Exact-path files created later are discoverable, but new files with mismatched case after startup are not automatically indexed; recreate data source/refresh for full new-map case discovery. This limitation must not be called fully dynamic case-insensitive indexing.

Standalone FolderResourceTest javac outputs tests/folder-classes only, not activeengineclasses. Tests pass mixedcase+separators, preserved filename, stream+bufferbytes,directory,absolute/traversaldrive rejection,internalrelative normalization,exactnewfilelookup. Initial test showed Windows exactexists path returned requested casing; now indexed actual path preferred.

## All-map matrix

merge_map_evidence.py now distinguishes:
- desktop_stage(metadata)
- desktop_runtime_stage(actualGL/JASS300ticks)
- desktop_cleanup(timeout,exitcode,unrecorded)
- Androidruntime
- BOTH_MILESTONE only when both platformsactuallyrecorded300ticks onhashmatchedmap.

Latest merge:58Androidruntime22desktopruntime,22both;707total. Desktopcleanup originally1unrecorded(initialharness),1timeout,20exited. Source now labelsexitcodesexplicitly (nextmergeoutputs EXITED_ZERO or EXITED_CODE_n). Status milestones do not prove combat/audio/visualvalidation. Phone/desktopactive170batch IDs tracked in V4_IMPLEMENTATION_STATUS.md.

No APK installation or desktopengineclassrecompile performed thisround. BLP0/audio/sourcepathchanges remain awaitingcoordinated fullbuild+devicevalidation.
