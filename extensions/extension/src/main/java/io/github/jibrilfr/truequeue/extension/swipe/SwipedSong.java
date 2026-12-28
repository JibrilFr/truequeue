package io.github.jibrilfr.truequeue.extension.swipe;

import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.Nullable;

import io.github.jibrilfr.truequeue.extension.app.AppResources;
import io.github.jibrilfr.truequeue.extension.app.Log;

/**
 * Finds which song a row shows, by asking the app what a tap on the row does without letting it happen.
 *
 * <p>This works wherever the app shows songs, whatever the row is made of. Everything runs on the main thread.
 */
@SuppressWarnings("unused")
public final class SwipedSong {

    private final String videoId;
    private final CommandRouter router;

    /** If the commands are read instead of being run. */
    private static boolean reading;
    @Nullable
    private static SwipedSong found;

    private SwipedSong(String videoId, CommandRouter router) {
        this.videoId = videoId;
        this.router = router;
    }

    /**
     * Hook: the app is about to run a command.
     *
     * @return If the command must not run.
     */
    public static boolean isReading(CommandRouter router, byte[] command) {
        if (!reading) return false;
        try {
            String videoId = QueueCommands.songOf(command);
            if (videoId != null && found == null) found = new SwipedSong(videoId, router);
        } catch (Exception ex) {
            Log.error("isReading failed", ex);
        }
        return true;
    }

    /** Hook: avoids preparing the command when it is not needed. */
    public static boolean isReading() {
        return reading;
    }

    /** @return The song of a row, or null if a tap on the row does something else than playing a song. */
    @Nullable
    static SwipedSong of(View row) {
        found = null;
        reading = true;
        try {
            tap(row);
            return found;
        } finally {
            reading = false;
            found = null;
        }
    }

    private static void tap(View row) {
        View content = SongRowFinder.isNativeRow(row)
                ? row.findViewById(AppResources.viewId(row.getContext(), "two_column_item_content_parent"))
                : null;
        if (content != null) {
            // These rows look for taps themselves. This is how the accessibility services of Android tap on them.
            content.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null);
            return;
        }

        final boolean sound = row.isSoundEffectsEnabled();
        row.setSoundEffectsEnabled(false);
        row.performClick();
        row.setSoundEffectsEnabled(sound);
    }

    void addToQueue() {
        router.truequeue_run(QueueCommands.addToQueue(videoId));
    }
}
