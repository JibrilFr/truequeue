package io.github.jibrilfr.truequeue.extension.shortcut;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import io.github.jibrilfr.truequeue.extension.app.Preferences;

/** The page that the user put in the bar. */
final class SavedPage {

    private static final String PLAYLIST_ID = "shortcut_playlist_id";
    private static final String TITLE = "shortcut_title";
    private static final String COVER = "shortcut_cover";

    private SavedPage() {
    }

    @Nullable
    static Page get(Context context) {
        SharedPreferences preferences = Preferences.of(context);
        String playlistId = preferences.getString(PLAYLIST_ID, null);
        if (playlistId == null) return null;
        return new Page(playlistId, preferences.getString(TITLE, ""), preferences.getString(COVER, ""));
    }

    /** @param page The page, or null to have none. */
    static void set(Context context, @Nullable Page page) {
        SharedPreferences.Editor editor = Preferences.of(context).edit();
        if (page == null) {
            editor.remove(PLAYLIST_ID).remove(TITLE).remove(COVER);
        } else {
            editor.putString(PLAYLIST_ID, page.playlistId()).putString(TITLE, page.title())
                    .putString(COVER, page.coverUrl());
        }
        editor.apply();
    }
}
