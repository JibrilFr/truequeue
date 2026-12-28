package io.github.jibrilfr.truequeue.extension.queue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.List;

import io.github.jibrilfr.truequeue.extension.app.Preferences;

/**
 * Remembers which songs of the queue are the user's while the app is closed.
 *
 * <p>The app saves its own queue, but the ids of the entries change when it opens again. The songs of the user are right
 * after the playing one, so they are found again by comparing the songs at that place.
 */
final class SavedQueue {

    private static final String KEY = "personal_queue";
    /** Not used in the id of a song. */
    private static final String SEPARATOR = ",";

    private static List<String> lastSaved = List.of();

    private SavedQueue() {
    }

    static boolean exists(@Nullable Context context) {
        return context != null && Preferences.of(context).contains(KEY);
    }

    static List<String> load(@Nullable Context context) {
        if (context == null) return List.of();
        String saved = Preferences.of(context).getString(KEY, "");
        lastSaved = saved.isEmpty() ? List.of() : List.of(saved.split(SEPARATOR));
        return lastSaved;
    }

    /** @return If the songs were not the ones already saved. */
    static boolean save(@Nullable Context context, List<String> songs) {
        if (context == null || songs.equals(lastSaved)) return false;
        lastSaved = List.copyOf(songs);
        SharedPreferences.Editor editor = Preferences.of(context).edit();
        if (songs.isEmpty()) {
            editor.remove(KEY);
        } else {
            editor.putString(KEY, String.join(SEPARATOR, songs));
        }
        editor.apply();
        return true;
    }

    /**
     * @param saved The songs of the user when the app closed.
     * @param next  The songs after the playing one now.
     * @return How many of the next songs are the user's. If the first saved song is now playing, or was played, the ones
     * after it are looked for.
     */
    static int countRestored(List<String> saved, List<String> next) {
        for (int skipped = 0; skipped < saved.size(); skipped++) {
            List<String> rest = saved.subList(skipped, saved.size());
            if (rest.size() <= next.size() && rest.equals(next.subList(0, rest.size()))) return rest.size();
        }
        return 0;
    }
}
