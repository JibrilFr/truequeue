package io.github.jibrilfr.truequeue.extension.swipe;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;

/** The commands that the app sends itself when the user taps something. */
final class QueueCommands {

    /** Plays a song. */
    private static final int WATCH_ENDPOINT = 48_687_757;
    private static final int WATCH_VIDEO_ID = 1;
    /** Adds a song to the queue, as the "Add to queue" button of the menu does. */
    private static final int QUEUE_ADD_ENDPOINT = 163_162_354;
    private static final int QUEUE_ADD_TARGET = 1;
    private static final int QUEUE_ADD_POSITION = 2;
    private static final int TARGET_VIDEO_ID = 1;
    private static final int INSERT_AT_END = 2;

    private QueueCommands() {
    }

    /** @return The song that a command plays or adds to the queue, or null if it does something else. */
    @Nullable
    static String songOf(byte[] command) {
        byte[] videoId = Proto.read(command, WATCH_ENDPOINT, WATCH_VIDEO_ID);
        // Another patch can make a tap add the song to the queue instead of playing it.
        if (videoId == null) videoId = Proto.read(command, QUEUE_ADD_ENDPOINT, QUEUE_ADD_TARGET, TARGET_VIDEO_ID);
        return videoId == null || videoId.length == 0 ? null : new String(videoId, StandardCharsets.UTF_8);
    }

    /** @return The command that adds a song at the end of the queue. */
    static byte[] addToQueue(String videoId) {
        byte[] target = Proto.message(TARGET_VIDEO_ID, videoId.getBytes(StandardCharsets.UTF_8));
        return Proto.message(QUEUE_ADD_ENDPOINT,
                Proto.join(Proto.message(QUEUE_ADD_TARGET, target), Proto.number(QUEUE_ADD_POSITION, INSERT_AT_END)));
    }
}
