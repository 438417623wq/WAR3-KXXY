# Real desktop runtime probe and lifecycle audit

2026-12-01. Work concurrent with phone batch; no phone mutation this round.

## Desktop runtime

New tests/desktop_map_batch.py runs DesktopLauncher in isolated workdirs with full originalMPQs, StormLibJNI, real OpenGL context, sharedMapCompatReport and actualJASS/config/main. Metadata parse alone never yields runtime pass. Each result includes hash and progress, log, optional image.

DesktopLauncher probe option warsmash.probe.exitAfter300 chooses1280x720window and MapCompatReport captures framebuffer and requests Gdx.app.exit at300ticks. Source classpath includes engine core assets. Native DLL/path configured per process, no global system environment modification.

First test DustwallowKeys: actual REQUESTED/MAIN_INITIALIZED/RUN_300_TICKS present in desktop-runtime-smoke/00204ab4f7b93cdf9e38/result.json; hash matches phone. The process did not finish within timeout and was terminated by harness even though300tickmarker existed. Initial result lacks explicit cleanup-timeout flag due implementation omission; do NOT imply clean exit. Runner now records process_cleanup_timeout and exit code separately while retaining runtime milestone. Source screenshot/log may contain null/control bytes; normalized copy diagnostics/desktop-probe-runtime-readable.log preserves markers.

Full170standard-candidate desktop batch started, sameoutput skips firstdoneprobe. Activejob ID in V4_IMPLEMENTATION_STATUS.md. Timeout120s; independent WindowsGLprobe windows will appear and occupy PC display while running. Not a headless simulation.

## Lifecycle findings (not yet fixed)

See LIFECYCLE_AUDIT.md: map exit switches screens without disposing old map scene; dispose double UI risk; ModelViewer.unload only removesreferences; GPUresources/sounds/map archive cleanup needed; temporary configWar3Map notclosed; linebroken Gdx.audio.newMusic escapes current linebased bridge rewrite. Background music disabled currently hides that path. Do not enable10cycle claim until ownership and cleanup fixed/tested.

No desktopruntime703/etc assumption: onlyactualresults count. Phone latestobserved32formal300tickrecords at this round, activebatch continues. Counts get stale; readJSONLfor latest.
