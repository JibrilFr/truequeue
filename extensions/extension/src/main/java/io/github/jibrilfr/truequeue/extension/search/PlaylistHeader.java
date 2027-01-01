package io.github.jibrilfr.truequeue.extension.search;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.jibrilfr.truequeue.extension.commands.Proto;
import io.github.jibrilfr.truequeue.extension.commands.Proto.Field;

/**
 * Adds a search button to the buttons at the top of a playlist.
 *
 * <p>The app draws the page from data of its server, which has a list of buttons. The button is added to this list, so the
 * app draws it as its own. The place of the list depends on the kind of page, so it is looked for. If the data is not as
 * expected, nothing changes.
 */
final class PlaylistHeader {

    private static final int BUTTONS = 7;
    /** The playlist that the download button downloads. */
    private static final int[] DOWNLOADED_PLAYLIST = {3, 9, 73_082_583, 1};

    private static final int BUTTON = 1;
    private static final int ICON = 1;
    private static final int COMMAND = 6;
    /** Every command of an element is inside this field. */
    private static final int COMMAND_CONTENT = 169_495_254;
    private static final int LABEL = 7;
    private static final int STYLE = 8;
    private static final int ROUND_STYLE = 2;

    private static final String SEARCH_ICON = "yt_outline_experimental_search_vd_theme_24";
    private static final String MENU_ICON = "_overflow_";
    private static final byte[] MENU_ICON_BYTES = MENU_ICON.getBytes(StandardCharsets.UTF_8);
    private static final String SHARE_ICON = "_share_";
    private static final String COMMENTS_ICON = "_text_bubble_";
    private static final int SHARE_MENU_ICON = 48;
    private static final int COMMENTS_MENU_ICON = 243;
    /** The list is a few levels deep. The data never is much deeper. */
    private static final int MAXIMUM_DEPTH = 20;
    /** What fits on a small phone. */
    private static final int MAXIMUM_BUTTONS = 5;

    /**
     * A header with a search button.
     *
     * @param moved The button that made room for it, or null if there was enough room.
     */
    record Changed(byte[] data, String playlistId, @Nullable MovedButton moved) {
    }

    private PlaylistHeader() {
    }

    /**
     * @param data  The data of the header.
     * @param label What the button is called for screen readers.
     * @return The new data, or null if the page is not a playlist that can be searched.
     */
    @Nullable
    static Changed addSearch(byte[] data, String label) {
        return addSearch(data, label, 0);
    }

    /** Looks for the message that has the buttons, in the ones that have the icon of the menu. */
    @Nullable
    private static Changed addSearch(byte[] message, String label, int depth) {
        List<Field> fields = Proto.fields(message);
        if (fields == null) return null;
        Changed here = addButton(fields, message, label);
        if (here != null || depth == MAXIMUM_DEPTH) return here;

        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field.content() == null || indexOf(field.content(), MENU_ICON_BYTES, 0) < 0) continue;
            Changed inside = addSearch(field.content(), label, depth + 1);
            if (inside == null) continue;
            fields.set(index, Field.of(field.number(), inside.data));
            return new Changed(Proto.message(fields), inside.playlistId, inside.moved);
        }
        return null;
    }

    /** @return The message with a search button, or null if it does not have the buttons of a playlist. */
    @Nullable
    private static Changed addButton(List<Field> fields, byte[] message, String label) {
        List<Integer> buttons = new ArrayList<>();
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index).number() == BUTTONS && fields.get(index).content() != null) buttons.add(index);
        }
        if (buttons.size() < 2) return null;
        final int menu = buttons.get(buttons.size() - 1);
        if (!icon(fields.get(menu)).contains(MENU_ICON)) return null;
        String playlistId = playlistId(fields, buttons, message);
        if (playlistId == null) return null;

        MovedButton moved = null;
        Field search = Field.of(BUTTONS, Proto.message(BUTTON, button(playlistId, label)));
        if (buttons.size() < MAXIMUM_BUTTONS) {
            fields.add(menu, search);
        } else {
            final int previous = buttons.get(buttons.size() - 2);
            moved = moved(fields.get(previous));
            if (moved == null) return null;
            fields.set(previous, search);
        }
        return new Changed(Proto.message(fields), playlistId, moved);
    }

    /**
     * The search only exists for playlists. An album looks the same, but the app cannot search in it.
     *
     * @return The playlist that can be searched, or null if there is none.
     */
    @Nullable
    private static String playlistId(List<Field> fields, List<Integer> buttons, byte[] message) {
        // On some pages the menu is part of the buttons, and it has the search.
        String searched = SearchCommand.findPlaylist(message);
        if (searched != null) return searched;

        for (int button : buttons) {
            String downloaded = text(downloadedPlaylist(fields.get(button).content()));
            if (downloaded == null) continue;
            // Playlists of a user, the old favorites of YouTube, and the liked music.
            final boolean canSearch =
                    downloaded.startsWith("PL") || downloaded.startsWith("FL") || downloaded.equals("LM");
            return canSearch ? downloaded : null;
        }
        return null;
    }

    /** @return The playlist that this button downloads, or null if it does something else. */
    @Nullable
    static byte[] downloadedPlaylist(byte[] button) {
        return Proto.read(button, DOWNLOADED_PLAYLIST);
    }

    private static byte[] button(String playlistId, String label) {
        return Proto.join(
                Proto.message(ICON, SEARCH_ICON.getBytes(StandardCharsets.UTF_8)),
                Proto.message(COMMAND, Proto.message(COMMAND_CONTENT, SearchCommand.of(playlistId))),
                Proto.message(LABEL, label.getBytes(StandardCharsets.UTF_8)),
                Proto.number(STYLE, ROUND_STYLE));
    }

    /** @return The button to show in the menu instead, or null if it is one that must stay. */
    @Nullable
    private static MovedButton moved(Field field) {
        String icon = icon(field);
        final int menuIcon;
        if (icon.contains(SHARE_ICON)) {
            menuIcon = SHARE_MENU_ICON;
        } else if (icon.contains(COMMENTS_ICON)) {
            menuIcon = COMMENTS_MENU_ICON;
        } else {
            return null;
        }
        String label = text(Proto.read(field.content(), BUTTON, LABEL));
        byte[] command = Proto.read(field.content(), BUTTON, COMMAND, COMMAND_CONTENT);
        return label == null || command == null ? null : new MovedButton(label, menuIcon, command);
    }

    private static String icon(Field field) {
        String icon = text(Proto.read(field.content(), BUTTON, ICON));
        return icon == null ? "" : icon;
    }

    @Nullable
    private static String text(@Nullable byte[] text) {
        return text == null ? null : new String(text, StandardCharsets.UTF_8);
    }

    /** @return Where the bytes are in the data, from this index, or -1. */
    static int indexOf(byte[] data, byte[] wanted, int from) {
        for (int start = from; start <= data.length - wanted.length; start++) {
            int same = 0;
            while (same < wanted.length && data[start + same] == wanted[same]) same++;
            if (same == wanted.length) return start;
        }
        return -1;
    }
}
