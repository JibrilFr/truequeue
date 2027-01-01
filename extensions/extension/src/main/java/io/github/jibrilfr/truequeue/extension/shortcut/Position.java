package io.github.jibrilfr.truequeue.extension.shortcut;

import android.content.Context;

import androidx.annotation.Nullable;

import io.github.jibrilfr.truequeue.extension.app.Preferences;

/**
 * Where the shortcut is in the bar. It follows another button instead of having a number, so it stays right when other
 * buttons are hidden or moved by other patches.
 */
public final class Position {

    public static final String FIRST = "first";
    private static final String KEY = "shortcut_after";

    private Position() {
    }

    /** @return The button that the shortcut follows, {@link #FIRST}, or null if the user did not choose. */
    @Nullable
    public static String get(Context context) {
        return Preferences.of(context).getString(KEY, null);
    }

    public static void set(Context context, String after) {
        Preferences.of(context).edit().putString(KEY, after).apply();
        Shortcut.refresh();
    }
}
