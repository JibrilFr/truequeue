package io.github.jibrilfr.truequeue.extension.shortcut;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Predicate;

import io.github.jibrilfr.truequeue.extension.commands.Proto;
import io.github.jibrilfr.truequeue.extension.commands.Proto.Field;

/** The choice that the menu of a playlist gets. */
final class ShortcutMenu {

    private static final int ITEMS = 1;
    private static final int SIMPLE_ITEM = 66_441_108;
    /** An item that changes once it is used, such as "Pin to Speed dial". */
    private static final int TOGGLE_ITEM = 78_861_357;
    private static final int TEXT = 1;
    private static final int TEXT_PARTS = 1;
    private static final int TEXT_PART = 1;
    private static final int ICON = 2;
    private static final int ICON_NUMBER = 1;
    private static final int COMMAND = 3;

    private ShortcutMenu() {
    }

    /**
     * @param menu    The data of any menu of the app.
     * @param isKnown If a playlist is one that can be in the bar.
     * @return The playlist the menu is about, or null if it is about something else, such as a song.
     */
    @Nullable
    static String playlistOf(byte[] menu, Predicate<String> isKnown) {
        List<Field> items = Proto.fields(menu);
        if (items == null) return null;
        for (Field item : items) {
            List<Field> kinds = item.number() == ITEMS && item.content() != null ? Proto.fields(item.content()) : null;
            if (kinds == null || kinds.isEmpty() || kinds.get(0).content() == null) continue;
            byte[] command = Proto.read(kinds.get(0).content(), COMMAND);
            String playlistId = command == null ? null : PlaylistCommands.playlistOf(command);
            if (playlistId != null && isKnown.test(playlistId)) return playlistId;
        }
        return null;
    }

    /** @return The menu with one more item, next to those that keep the playlist somewhere. */
    static byte[] add(byte[] menu, String label, int icon, byte[] command) {
        List<Field> fields = Proto.fields(menu);
        if (fields == null) return menu;
        int place = -1;
        int last = -1;
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field.number() != ITEMS || field.content() == null) continue;
            last = index;
            if (Proto.read(field.content(), TOGGLE_ITEM) != null) place = index;
        }
        byte[] item = Proto.join(
                Proto.message(TEXT, Proto.message(TEXT_PARTS,
                        Proto.message(TEXT_PART, label.getBytes(StandardCharsets.UTF_8)))),
                Proto.message(ICON, Proto.number(ICON_NUMBER, icon)),
                Proto.message(COMMAND, command));
        fields.add((place >= 0 ? place : last) + 1, Field.of(ITEMS, Proto.message(SIMPLE_ITEM, item)));
        return Proto.message(fields);
    }
}
