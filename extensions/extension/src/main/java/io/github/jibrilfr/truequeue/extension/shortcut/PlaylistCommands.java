package io.github.jibrilfr.truequeue.extension.shortcut;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;

import io.github.jibrilfr.truequeue.extension.commands.Proto;

/** The commands of the app about a whole playlist, and the one of the shortcut. */
final class PlaylistCommands {

    /** Opens a page. */
    private static final int BROWSE_ENDPOINT = 48_687_626;
    private static final int BROWSE_ID = 2;
    /** Shows what is downloaded, without asking the server. */
    private static final int BROWSE_DOWNLOADED = 7;
    private static final String PLAYLIST_PAGE = "VL";

    /** Where the commands that play a playlist, search in it, or add it to the queue or to another one have its id. */
    private static final int[][] PLAYLIST_IDS = {
            {48_687_757, 2}, {52_666_186, 1}, {1986, 1}, {163_162_354, 1, 2}, {69_487_224, 3},
    };

    /** Not a command of the app. It is the last number but one that a field can have, so the app will not use it. */
    private static final int SHORTCUT_COMMAND = 536_870_910;
    private static final int SHORTCUT_PLAYLIST_ID = 1;

    private PlaylistCommands() {
    }

    /** @return The playlist that a command of the app is about, or null if it does something else. */
    @Nullable
    static String playlistOf(byte[] command) {
        for (int[] path : PLAYLIST_IDS) {
            byte[] playlistId = Proto.read(command, path);
            if (playlistId != null && playlistId.length > 0) return new String(playlistId, StandardCharsets.UTF_8);
        }
        return null;
    }

    /** @return The command that opens the page of a playlist, or the one of its downloaded songs. */
    static byte[] open(String playlistId, boolean downloaded) {
        byte[] page = Proto.message(BROWSE_ID, (PLAYLIST_PAGE + playlistId).getBytes(StandardCharsets.UTF_8));
        return Proto.message(BROWSE_ENDPOINT, downloaded ? Proto.join(page, Proto.number(BROWSE_DOWNLOADED, 1)) : page);
    }

    /** @return The command that puts a playlist in the bar, or removes it. */
    static byte[] shortcut(String playlistId) {
        return Proto.message(SHORTCUT_COMMAND,
                Proto.message(SHORTCUT_PLAYLIST_ID, playlistId.getBytes(StandardCharsets.UTF_8)));
    }

    /** @return The playlist to put in the bar or to remove, or null if it is a command of the app. */
    @Nullable
    static String shortcutOf(byte[] command) {
        byte[] playlistId = Proto.read(command, SHORTCUT_COMMAND, SHORTCUT_PLAYLIST_ID);
        return playlistId == null ? null : new String(playlistId, StandardCharsets.UTF_8);
    }
}
