package io.github.jibrilfr.truequeue.extension.shortcut;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.github.jibrilfr.truequeue.extension.commands.Proto;

/** A button of the bar at the bottom of the app, as its server describes it. */
record BarButton(String id, String label) {

    private static final int ID = 1;
    private static final int COMMAND = 2;
    private static final int LABEL = 3;
    private static final int LABEL_PARTS = 1;
    private static final int LABEL_PART = 1;
    private static final int ICON = 5;
    private static final int ICON_NUMBER = 1;
    /** Shown until the picture of the playlist is there. */
    private static final int PLAYLIST_ICON = 333;

    /** @return The button, or null if the data is not as expected. */
    @Nullable
    static BarButton of(byte[] data) {
        byte[] id = Proto.read(data, ID);
        if (id == null) return null;
        byte[] label = Proto.read(data, LABEL, LABEL_PARTS, LABEL_PART);
        return new BarButton(text(id), label == null ? "" : text(label));
    }

    static byte[] create(String id, String label, byte[] command) {
        return Proto.join(
                Proto.message(ID, id.getBytes(StandardCharsets.UTF_8)),
                Proto.message(COMMAND, command),
                Proto.message(LABEL, Proto.message(LABEL_PARTS,
                        Proto.message(LABEL_PART, label.getBytes(StandardCharsets.UTF_8)))),
                Proto.message(ICON, Proto.number(ICON_NUMBER, PLAYLIST_ICON)));
    }

    /**
     * @param ids   The buttons of the bar.
     * @param after The button to be after, {@link Position#FIRST}, or null to be the last one.
     * @return Where a new button goes. It is the last one if the button it follows is not there anymore.
     */
    static int place(List<String> ids, @Nullable String after) {
        if (Position.FIRST.equals(after)) return 0;
        final int previous = after == null ? -1 : ids.indexOf(after);
        return previous < 0 ? ids.size() : previous + 1;
    }

    private static String text(byte[] text) {
        return new String(text, StandardCharsets.UTF_8);
    }
}
