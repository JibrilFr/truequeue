package io.github.jibrilfr.truequeue.extension.queue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * Remembers which songs of the queue are the user's while the app is closed.
 *
 * <p>The app saves its own queue, but the ids of the entries change when it opens again. The songs of the user are right
 * after the playing one, so they are found again by comparing the songs at that place.
 */
final class SavedQueue {

    private static final String PREFERENCES = "truequeue";
    private static final String KEY = "personal_queue";
    /** Not used in the id of a song. */
    private static final String SEPARATOR = ",";

    private static List<String> lastSaved = List.of();

    private SavedQueue() {
    }

    static boolean exists(@Nullable Context context) {
        return context != null && preferences(context).contains(KEY);
    }

    static List<String> load(@Nullable Context context) {
        if (context == null) return List.of();
        String saved = preferences(context).getString(KEY, "");
        lastSaved = saved.isEmpty() ? List.of() : List.of(saved.split(SEPARATOR));
        return lastSaved;
    }

    /** @return If the songs were not the ones already saved. */
    static boolean save(@Nullable Context context, List<String> videoIds) {
        if (context == null || videoIds.equals(lastSaved)) return false;
        lastSaved = List.copyOf(videoIds);
        SharedPreferences.Editor editor = preferences(context).edit();
        if (videoIds.isEmpty()) {
            editor.remove(KEY);
        } else {
            editor.putString(KEY, String.join(SEPARATOR, videoIds));
        }
        editor.apply();
        return true;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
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
