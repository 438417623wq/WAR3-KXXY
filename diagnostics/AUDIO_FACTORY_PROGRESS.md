# Audio seam / temporary map lifecycle changes — pending device playback

2026-12-01.

Implemented:
- AudioFactory shared explicit Backend replaces source-line patching. All core newSound/newMusic callsites now call AudioFactory including MenuUI's line-broken call. Android installs MobileAudio materialization backend before creating menus; desktop defaults to existing Gdx audio. mobile-core removes audio replacement filter entirely.
- MenuUI.loadAndCacheMapConfigs now uses try-with-resources for its temporary War3Map, whose close owns only map archive/raw channel, not shared game data.
- MenuUI.stopMusic disposes stopped tracks before losing handles.
- MusicPlayerLibGDX preserves stop/pause/resume semantics; disposes old tracks only when replacing playlist. Empty playlists safely return null, index normalized before selection.
- This does NOT implement map scene GPU disposal or ten-cycle lifecycle acceptance.

Verification so far:
- Android APK and desktop exportRuntimeClasspath compiled, v4-audio-ownership-build.log success. Phone batch not interrupted or upgraded; no actual playback claim.
- Fake-music AudioOwnershipTest added for initial ownership, pause keeps handle, replacing disposes exactly once, missing list frees old handles, invalid index normalized, repeated empty stop does not double dispose. Execution outcome recorded in later status once collected.

Batch coordination:
- Phone job pwsh-b4330f005e1e4e83 continues; latest saved count43RUN_300_TICKS, no device interaction.
- Desktop runtime batch pwsh-b4c7b93dbda44365 explicitly stopped before recompiling shared sources. Existing results preserved, resumable. Last complete two known probes; interrupted probe may have partial directory without result.json and will rerun. No desktop batch active until restarted.
- Accidental overlap test build was canceled before result; rerun after APK build is the authoritative test. Do not cite canceled build as a failure of audio test.

Still required: unit sound resource ownership/disposal, true3Dsound/duration, real audible output, ten same-process exit/reenter cycles, memory peaks. Background music remains disabled by default pending validation.
