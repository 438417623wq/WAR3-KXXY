package com.etheller.warsmash.util;

/** Opt-in monotonic timing for startup and archive enumeration. */
public final class StartupDiagnostics {
    public static final boolean ENABLED = Boolean.getBoolean("warsmash.diag.startup");
    private StartupDiagnostics() { }
    public static long begin(String operation) {
        long now = System.nanoTime();
        if (ENABLED) System.out.println("War3Diag[T] ns=" + now + " begin=" + operation);
        return now;
    }
    public static void end(String operation, long start, int count) {
        if (ENABLED) System.out.println("War3Diag[T] ns=" + System.nanoTime() + " end=" + operation
                + " elapsedMs=" + ((System.nanoTime() - start) / 1000000L) + " count=" + count);
    }
}
