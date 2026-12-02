package com.etheller.warsmash.util;

import java.util.function.Consumer;

/**
 * Platform hook for single-line text entry. The desktop build keeps using the FDF edit box; Android
 * installs an implementation backed by a native {@code AlertDialog + EditText} so Chinese IMEs,
 * cursor placement and clipboard behave like any other Android text field.
 */
public final class NativeTextInput {
    private NativeTextInput() {
    }

    public interface Provider {
        void prompt(String title, String message, String initialText, Consumer<String> onText);
    }

    private static volatile Provider provider;

    public static void install(final Provider implementation) {
        provider = implementation;
    }

    public static boolean isAvailable() {
        return provider != null;
    }

    /** Must be called on the render thread; {@code onText} is delivered back on the render thread. */
    public static void prompt(final String title, final String message, final String initialText,
            final Consumer<String> onText) {
        final Provider current = provider;
        if (current == null) {
            return;
        }
        current.prompt(title, message, initialText, onText);
    }
}
