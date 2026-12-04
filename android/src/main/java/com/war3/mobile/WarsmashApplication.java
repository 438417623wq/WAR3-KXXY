package com.war3.mobile;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.content.res.Configuration;

/**
 * Process-wide callbacks. The engine's own activity handles gameplay; this exists so that memory
 * callbacks still arrive while no activity is resumed (Android delivers {@code onTrimMemory} to the
 * application, not to an activity that is already gone).
 */
public class WarsmashApplication extends Application {

	@Override
	public void onTrimMemory(final int level) {
		super.onTrimMemory(level);
		if ((level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
				|| (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
				|| (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)) {
			MemoryState.release(this, "trim " + MemoryState.levelName(level));
		}
		else {
			MemoryState.noteAsync(this, "trim " + MemoryState.levelName(level));
		}
	}

	@Override
	public void onLowMemory() {
		super.onLowMemory();
		MemoryState.release(this, "low memory");
	}

	@Override
	public void onConfigurationChanged(final Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
	}
}
