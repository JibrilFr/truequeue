package io.github.jibrilfr.truequeue.extension.shortcut;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import io.github.jibrilfr.truequeue.extension.commands.Proto;
import io.github.jibrilfr.truequeue.extension.commands.Proto.Field;

/**
 * A playlist or a mix that has a page.
 *
 * @param coverUrl Where its picture is, or an empty text if it has none.
 */
record Page(String playlistId, String title, String coverUrl) {

    /** An album also has a playlist, but its page has another id, which the header does not tell. */
    private static final String ALBUM = "OLAK5uy_";

    private static final int TITLE = 1;
    private static final int COVER = 2;
    private static final int COVER_SIZES = 1;
    private static final int COVER_URL = 1;
    private static final int BUTTONS = 7;
    /** The last round button of every page opens the menu. */
    private static final int[] BUTTON_ICON = {1, 1};
    private static final byte[] MENU_ICON = "_overflow_".getBytes(StandardCharsets.UTF_8);
    /** The playlist that the download button downloads. */
    private static final int[] DOWNLOADED_PLAYLIST = {3, 9, 73_082_583, 1};
    private static final int[] BUTTON_COMMAND = {1, 6, 169_495_254};
    /** The data is a few levels deep, and never much deeper. */
    private static final int MAXIMUM_DEPTH = 20;

    /** The app shows downloaded playlists that it cannot open as empty ones, which only have a title. */
    boolean isEmpty() {
        return playlistId.isEmpty();
    }

    /**
     * @param header The data of the header of a page.
     * @return The page, or null if it is not a playlist or a mix.
     */
    @Nullable
    static Page of(byte[] header) {
        return of(header, 0);
    }

    @Nullable
    private static Page of(byte[] message, int depth) {
        List<Field> fields = Proto.fields(message);
        if (fields == null) return null;
        Page here = read(message, fields);
        if (here != null || depth == MAXIMUM_DEPTH) return here;
        for (Field field : fields) {
            if (field.content() == null || !Proto.contains(field.content(), MENU_ICON)) continue;
            Page inside = of(field.content(), depth + 1);
            if (inside != null) return inside;
        }
        return null;
    }

    /** @return The page if this message is the one with its title and its buttons, or null. */
    @Nullable
    private static Page read(byte[] message, List<Field> fields) {
        List<Field> buttons = fields.stream().filter(field -> field.number() == BUTTONS && field.content() != null)
                .collect(Collectors.toList());
        if (buttons.isEmpty()) return null;
        byte[] lastIcon = Proto.read(buttons.get(buttons.size() - 1).content(), BUTTON_ICON);
        if (lastIcon == null || !Proto.contains(lastIcon, MENU_ICON)) return null;

        byte[] title = Proto.read(message, TITLE);
        String playlistId = playlistId(buttons);
        if (title == null || title.length == 0 || playlistId == null || playlistId.startsWith(ALBUM)) return null;
        return new Page(playlistId, text(title), cover(message));
    }

    @Nullable
    private static String playlistId(List<Field> buttons) {
        for (Field button : buttons) {
            byte[] downloaded = Proto.read(button.content(), DOWNLOADED_PLAYLIST);
            if (downloaded != null) return text(downloaded);
        }
        // A mix cannot always be downloaded, but it has a button to play it.
        for (Field button : buttons) {
            byte[] command = Proto.read(button.content(), BUTTON_COMMAND);
            String played = command == null ? null : PlaylistCommands.playlistOf(command);
            if (played != null) return played;
        }
        return null;
    }

    /** The same picture comes in several sizes, from the smallest to the biggest. */
    private static String cover(byte[] message) {
        byte[] cover = Proto.read(message, COVER);
        List<Field> sizes = cover == null ? null : Proto.fields(cover);
        if (sizes == null) return "";
        List<byte[]> urls = sizes.stream().filter(size -> size.number() == COVER_SIZES && size.content() != null)
                .map(size -> Proto.read(size.content(), COVER_URL)).filter(url -> url != null).collect(Collectors.toList());
        // The smallest one is not sharp on every screen.
        return urls.isEmpty() ? "" : text(urls.get(Math.min(1, urls.size() - 1)));
    }

    private static String text(byte[] text) {
        return new String(text, StandardCharsets.UTF_8);
    }
}
