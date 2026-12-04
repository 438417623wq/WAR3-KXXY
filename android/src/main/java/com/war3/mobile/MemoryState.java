package com.war3.mobile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.os.Debug;
import android.util.Log;

/**
 * What the process holds at the moments that matter on Android: a map starts loading, a map finishes
 * loading, the app goes to the background, the system asks for memory back.
 *
 * <p>
 * Java heap alone is a poor guide on this platform — decoded textures and the audio backend live in
 * native and graphics memory, which {@code Runtime.totalMemory()} never shows. The measured PSS split
 * is the number the low-memory killer actually acts on, so that is what gets recorded.
 *
 * <p>
 * The last lines are kept in a file under the app's private directory, so the report after a run (or
 * after the system killed the process for memory) still says what was held beforehand. This is
 * diagnostic only: it never frees engine state, and never throws into a game callback.
 */
final class MemoryState {
	private static final String TAG = "War3Memory";
	private static final String FILE = "memory-state.txt";
	private static final int KEEP_LINES = 60;
	private static final ArrayDeque<String> RECENT = new ArrayDeque<>();
	private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
	/** The highest process total seen by {@link #note} since {@link #resetPeak}, in kB. */
	private static volatile long peakPssKb;
	private static final ExecutorService SAMPLER = Executors.newSingleThreadExecutor(runnable -> {
		final Thread thread = new Thread(runnable, "memory-state");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	private MemoryState() {
	}

	/** The process total in kB, which is what the system's own accounting of the exit reports as PSS. */
	static long pssKb() {
		final Debug.MemoryInfo info = new Debug.MemoryInfo();
		Debug.getMemoryInfo(info);
		final long total = info.getTotalPss();
		peakPssKb = Math.max(peakPssKb, total);
		return total;
	}

	static void resetPeak() {
		peakPssKb = 0;
	}

	static long peakPssKb() {
		return peakPssKb;
	}

	/** One line: the system's memory state, then the process's split. */
	static String snapshot(final Context context) {
		final StringBuilder line = new StringBuilder(220);
		final ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
		if (manager != null) {
			final ActivityManager.MemoryInfo system = new ActivityManager.MemoryInfo();
			manager.getMemoryInfo(system);
			line.append("avail=").append(system.availMem >> 20).append("MB threshold=")
					.append(system.threshold >> 20).append("MB low=").append(system.lowMemory).append(" total=")
					.append(system.totalMem >> 20).append("MB");
		}
		final Debug.MemoryInfo info = new Debug.MemoryInfo();
		Debug.getMemoryInfo(info);
		final long total = info.getTotalPss();
		peakPssKb = Math.max(peakPssKb, total);
		final Runtime runtime = Runtime.getRuntime();
		line.append(" | pss=").append(total >> 10).append("MB java=").append(summary(info, "summary.java-heap"))
				.append(" native=").append(summary(info, "summary.native-heap")).append(" graphics=")
				.append(summary(info, "summary.graphics")).append(" code=").append(summary(info, "summary.code"))
				.append(" | heap=").append((runtime.totalMemory() - runtime.freeMemory()) >> 20).append('/')
				.append(runtime.maxMemory() >> 20).append("MB");
		return line.toString();
	}

	private static String summary(final Debug.MemoryInfo info, final String key) {
		try {
			return (Long.parseLong(info.getMemoryStat(key)) >> 10) + "MB";
		}
		catch (final NumberFormatException | NullPointerException e) {
			return "?";
		}
	}

	/** {@link #note} off the calling thread, for main-thread callbacks: reading the process total takes a while. */
	static void noteAsync(final Context context, final String event) {
		final Context app = context.getApplicationContext();
		SAMPLER.execute(() -> note(app, event));
	}

	/** Keeps the highest process total, off the calling thread. */
	static void samplePeakAsync() {
		SAMPLER.execute(MemoryState::pssKb);
	}

	/** Logs and keeps one event with the memory state. Never throws. */
	static void note(final Context context, final String event) {
		try {
			final String text;
			synchronized (TIME) {
				text = TIME.format(new Date()) + " " + event + " | " + snapshot(context);
			}
			Log.i(TAG, text);
			final String all;
			synchronized (RECENT) {
				RECENT.addLast(text);
				while (RECENT.size() > KEEP_LINES) {
					RECENT.removeFirst();
				}
				all = String.join("\n", RECENT) + "\n";
			}
			final File file = new File(context.getFilesDir(), FILE);
			try (FileOutputStream out = new FileOutputStream(file)) {
				out.write(all.getBytes(StandardCharsets.UTF_8));
			}
		}
		catch (final IOException | RuntimeException e) {
			Log.w(TAG, "Unable to note the memory state", e);
		}
	}

	/** The lines kept by this process. */
	static String recent() {
		synchronized (RECENT) {
			return String.join("\n", RECENT);
		}
	}

	/**
	 * The system is short on memory or the app is no longer visible. Only the Java heap can be given
	 * back safely from here (the engine releases textures and audio when a map screen is disposed); a
	 * double collect hands the pages back to the system, which counts a large heap against the process
	 * even when nothing is live in it.
	 */
	static void release(final Context context, final String event) {
		noteAsync(context, event);
		SAMPLER.execute(() -> {
			System.gc();
			System.gc();
			note(context, event + ", collected");
		});
	}

	static String levelName(final int level) {
		switch (level) {
		case ComponentCallbacks2.TRIM_MEMORY_COMPLETE:
			return "COMPLETE";
		case ComponentCallbacks2.TRIM_MEMORY_MODERATE:
			return "MODERATE";
		case ComponentCallbacks2.TRIM_MEMORY_BACKGROUND:
			return "BACKGROUND";
		case ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN:
			return "UI_HIDDEN";
		case ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL:
			return "RUNNING_CRITICAL";
		case ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW:
			return "RUNNING_LOW";
		case ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE:
			return "RUNNING_MODERATE";
		default:
			return Integer.toString(level);
		}
	}
}
