# Lifecycle audit — work pending, no ten-cycle acceptance

2026-12-01. Read-only audit while phone batch owns device.

Observed source issues:
- WarsmashGdxMapScreen exit callback switches screen and notifies retained menu but does not dispose old map screen.
- Game.setScreen only hide/show; callers must explicitly dispose old screen resources.
- MapScreen.dispose calls meleeUI.dispose then viewer.getGameUI.dispose, which appears to be same root UI through callback; risk of double font-pool release. Must verify object identity and remove duplicate disposal before enabling automatic exit cleanup.
- ModelViewer.unload currently removes resource/cache references only; no native texture/buffer deletion.
- Map viewer owns buffers/shadow textures/data textures/scenes/models/sounds/map archive, all require explicit lifetime, not just batch.clear.
- MenuUI.loadAndCacheMapConfigs opens War3Map for config/read and does not close it. Runtime map loading is a separate archive, so config map can likely close after config() call, but loadConfig callbacks/native references must be checked first.
- MenuUI.playMusic uses line-broken Gdx.audio.newMusic, which current line-based mobile-core replace does not match. Background music disabled hid this path. Must centralize audio creation with actual factory, not rely on string replacement.
- stopMusic stops then loses handles without disposal. Repeated menu tracks may leak native audio resources.

No mutation to lifecycle cleanup yet to avoid unverified shared-resource disposal. Need resource owner graph, idempotent dispose, scene/map-owned vs shared UI/cache separation, then same-process10cycle run and JVM/native memory samples. Current isolated-process batch does NOT validate this.
