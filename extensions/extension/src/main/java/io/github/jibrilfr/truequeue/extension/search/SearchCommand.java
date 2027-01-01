package io.github.jibrilfr.truequeue.extension.search;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import io.github.jibrilfr.truequeue.extension.commands.Proto;

/** The command that opens the search inside a playlist. */
final class SearchCommand {

    private static final int FIND_IN_PLAYLIST_ENDPOINT = 1986;
    private static final int PLAYLIST_ID = 1;

    private SearchCommand() {
    }

    static byte[] of(String playlistId) {
        return Proto.message(FIND_IN_PLAYLIST_ENDPOINT,
                Proto.message(PLAYLIST_ID, playlistId.getBytes(StandardCharsets.UTF_8)));
    }

    /** @return The playlist that the command searches in, or null if it does something else. */
    @Nullable
    static String playlistOf(byte[] command) {
        byte[] playlistId = Proto.read(command, FIND_IN_PLAYLIST_ENDPOINT, PLAYLIST_ID);
        return playlistId == null ? null : new String(playlistId, StandardCharsets.UTF_8);
    }

    /** @return The playlist of the first such command anywhere in this data, or null if there is none. */
    @Nullable
    static String findPlaylist(byte[] data) {
        // The command starts with its number, then the length of its content.
        byte[] start = Arrays.copyOf(Proto.message(FIND_IN_PLAYLIST_ENDPOINT, new byte[0]), 2);
        for (int index = PlaylistHeader.indexOf(data, start, 0); index >= 0;
                index = PlaylistHeader.indexOf(data, start, index + 1)) {
            final int content = index + start.length + 1;
            if (content > data.length) return null;
            final int end = content + data[content - 1];
            if (end <= content || end > data.length) continue;
            byte[] playlistId = Proto.read(Arrays.copyOfRange(data, content, end), PLAYLIST_ID);
            String text = playlistId == null ? "" : new String(playlistId, StandardCharsets.UTF_8);
            // The same bytes can also be something else.
            if (text.matches("[A-Za-z0-9_-]{2,}")) return text;
        }
        return null;
    }
}
