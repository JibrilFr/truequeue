package io.github.jibrilfr.truequeue.extension.search;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import io.github.jibrilfr.truequeue.extension.commands.Proto;
import io.github.jibrilfr.truequeue.extension.commands.Proto.Field;

/** Describes the data of a header without what it says: the numbers of its fields, and the names of the icons. */
final class HeaderReport {

    private static final byte[] ICON = "yt_".getBytes(StandardCharsets.UTF_8);
    private static final int MAXIMUM_DEPTH = 20;

    private HeaderReport() {
    }

    static String of(byte[] data) {
        StringBuilder report = new StringBuilder().append(data.length).append(" bytes ");
        byte[] message = data;
        // Follows the biggest field that has icons, down to the one that has the buttons.
        for (int depth = 0; depth < MAXIMUM_DEPTH; depth++) {
            List<Field> fields = Proto.fields(message);
            if (fields == null) return report.append("not readable").toString();
            Field next = null;
            int withIcons = 0;
            for (Field field : fields) {
                if (field.content() == null || PlaylistHeader.indexOf(field.content(), ICON, 0) < 0) continue;
                withIcons++;
                if (next == null || field.content().length > next.content().length) next = field;
            }
            if (withIcons != 1) {
                return report.append('[').append(fields.stream().map(HeaderReport::describe)
                        .collect(Collectors.joining(" "))).append("] ").append(kind(fields)).toString();
            }
            report.append(next.number()).append('>');
            message = next.content();
        }
        return report.append("too deep").toString();
    }

    /** @return The first letters of the id of the playlist, which tell what kind it is. */
    private static String kind(List<Field> fields) {
        for (Field field : fields) {
            byte[] playlistId = field.content() == null ? null : PlaylistHeader.downloadedPlaylist(field.content());
            if (playlistId != null) return new String(playlistId, 0, Math.min(2, playlistId.length), StandardCharsets.UTF_8);
        }
        return "no id";
    }

    private static String describe(Field field) {
        if (field.content() == null) return String.valueOf(field.number());
        List<Field> parts = Proto.fields(field.content());
        String inside = parts == null || PlaylistHeader.indexOf(field.content(), ICON, 0) < 0 ? "" : parts.stream()
                .map(part -> part.number() + icon(part)).collect(Collectors.joining(",", "(", ")"));
        return field.number() + inside;
    }

    /** @return The name of the icon of a button with the numbers of its fields, or nothing if it is not a button. */
    private static String icon(Field button) {
        byte[] icon = button.content() == null ? null : Proto.read(button.content(), 1);
        List<Field> parts = button.content() == null ? null : Proto.fields(button.content());
        if (icon == null || parts == null || PlaylistHeader.indexOf(icon, ICON, 0) != 0) return "";
        return parts.stream().map(part -> String.valueOf(part.number()))
                .collect(Collectors.joining(".", "{" + new String(icon, StandardCharsets.UTF_8) + " ", "}"));
    }
}
