package io.github.jibrilfr.truequeue.extension.shortcut;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.jibrilfr.truequeue.extension.commands.Proto;
import io.github.jibrilfr.truequeue.extension.commands.Proto.Field;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ShortcutDataTest {

    private static final byte[] MENU_BUTTON = button("yt_outline_overflow_vertical", new byte[0]);

    private static byte[] text(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] button(String icon, byte[] command) {
        return Proto.message(7, Proto.message(1, Proto.join(Proto.message(1, text(icon)),
                Proto.message(6, Proto.message(169_495_254, command)))));
    }

    private static byte[] download(String playlistId) {
        return Proto.message(7, Proto.message(3, Proto.message(9,
                Proto.message(73_082_583, Proto.message(1, text(playlistId))))));
    }

    private static byte[] play(String playlistId) {
        return Proto.message(48_687_757, Proto.join(Proto.message(1, text("video")), Proto.message(2, text(playlistId))));
    }

    private static byte[] covers(String... urls) {
        byte[] sizes = new byte[0];
        for (String url : urls) {
            sizes = Proto.join(sizes, Proto.message(1, Proto.join(Proto.message(1, text(url)), Proto.number(2, 60))));
        }
        return Proto.message(2, sizes);
    }

    private static byte[] header(byte[]... parts) {
        return Proto.join(Proto.message(4, text("other")), Proto.message(9, Proto.message(14, Proto.join(parts))));
    }

    private static byte[] item(int kind, String label, byte[] command) {
        return Proto.message(1, Proto.message(kind, Proto.join(
                Proto.message(1, Proto.message(1, Proto.message(1, text(label)))), Proto.message(3, command))));
    }

    private static List<String> labels(byte[] menu) {
        List<String> labels = new ArrayList<>();
        for (Field field : Proto.fields(menu)) {
            if (field.number() != 1) continue;
            byte[] item = Proto.fields(field.content()).get(0).content();
            labels.add(new String(Proto.read(item, 1, 1, 1), StandardCharsets.UTF_8));
        }
        return labels;
    }

    @Test
    public void aPageHasItsPlaylistItsTitleAndItsCover() {
        byte[] title = Proto.message(1, text("Été 🌞"));
        assertEquals(new Page("PLabc", "Été 🌞", "https://b"),
                Page.of(header(title, covers("https://a", "https://b", "https://c"), download("PLabc"), MENU_BUTTON)));
        assertEquals("only one size", new Page("PLabc", "Été 🌞", "https://a"),
                Page.of(header(title, covers("https://a"), download("PLabc"), MENU_BUTTON)));
        assertEquals("no cover", new Page("LM", "Été 🌞", ""), Page.of(header(title, download("LM"), MENU_BUTTON)));
    }

    @Test
    public void aMixWithoutDownloadIsKnownByItsPlayButton() {
        assertEquals("RDTMAKabc", Page.of(header(Proto.message(1, text("Mix")), button("yt_fill_play", play("RDTMAKabc")),
                MENU_BUTTON)).playlistId());
        byte[] playAll = Proto.message(52_666_186, Proto.message(1, text("RDabc")));
        assertEquals("RDabc", Page.of(header(Proto.message(1, text("Mix")), button("yt_fill_play", playAll),
                MENU_BUTTON)).playlistId());
    }

    @Test
    public void anEmptyPageHasNoPlaylist() {
        byte[] title = Proto.message(1, text("Name"));
        assertTrue(Page.of(header(title, download(""), MENU_BUTTON)).isEmpty());
        assertFalse(Page.of(header(title, download("PLabc"), MENU_BUTTON)).isEmpty());
    }

    @Test
    public void otherHeadersAreNotPages() {
        byte[] title = Proto.message(1, text("Name"));
        assertNull("no playlist", Page.of(header(title, button("yt_fill_play", new byte[0]), MENU_BUTTON)));
        assertNull("no menu", Page.of(header(title, download("PLabc"))));
        assertNull("an album", Page.of(header(title, download("OLAK5uy_abc"), MENU_BUTTON)));
        assertNull("no title", Page.of(header(download("PLabc"), MENU_BUTTON)));
        assertNull("empty", Page.of(new byte[0]));
        assertNull("not valid", Page.of(new byte[]{-1, -1, -1}));
    }

    @Test
    public void theMenuOfAPlaylistIsRecognized() {
        byte[] song = item(66_441_108, "Start mix", play("RDAMVMvideo"));
        byte[] shuffle = item(66_441_108, "Shuffle play", play("PLabc"));
        byte[] queue = item(77_258_115, "Add to queue",
                Proto.message(163_162_354, Proto.message(1, Proto.message(2, text("PLabc")))));
        assertEquals("PLabc", ShortcutMenu.playlistOf(Proto.join(song, shuffle), "PLabc"::equals));
        assertEquals("PLabc", ShortcutMenu.playlistOf(Proto.join(song, queue), "PLabc"::equals));
        assertNull("a song", ShortcutMenu.playlistOf(song, "PLabc"::equals));
        assertNull("another playlist", ShortcutMenu.playlistOf(shuffle, "PLxyz"::equals));
        assertNull("not valid", ShortcutMenu.playlistOf(new byte[]{-1, -1}, "PLabc"::equals));
    }

    @Test
    public void theNewItemIsNextToTheOnesThatKeepThePlaylist() {
        byte[] shuffle = item(66_441_108, "Shuffle play", play("PLabc"));
        byte[] pin = item(78_861_357, "Pin to Speed dial", new byte[0]);
        byte[] help = item(66_441_155, "Help", new byte[0]);
        byte[] end = Proto.message(10, text("end"));
        byte[] command = PlaylistCommands.shortcut("PLabc");

        byte[] menu = ShortcutMenu.add(Proto.join(shuffle, pin, help, end), "Bar", 274, command);
        assertEquals(List.of("Shuffle play", "Pin to Speed dial", "Bar", "Help"), labels(menu));
        assertEquals("end", new String(Proto.read(menu, 10), StandardCharsets.UTF_8));
        assertEquals(List.of("Shuffle play", "Help", "Bar"),
                labels(ShortcutMenu.add(Proto.join(shuffle, help, end), "Bar", 274, command)));
    }

    @Test
    public void theCommandOfTheShortcutIsNotOneOfTheApp() {
        assertEquals("PLabc", PlaylistCommands.shortcutOf(PlaylistCommands.shortcut("PLabc")));
        assertNull(PlaylistCommands.shortcutOf(play("PLabc")));
        assertNull(PlaylistCommands.playlistOf(PlaylistCommands.shortcut("PLabc")));
        assertEquals("VLPLabc",
                new String(Proto.read(PlaylistCommands.open("PLabc", false), 48_687_626, 2), StandardCharsets.UTF_8));
    }

    @Test
    public void thePageOfTheDownloadedSongsIsTheSameOneWithAMark() {
        byte[] online = Proto.read(PlaylistCommands.open("PLabc", false), 48_687_626);
        byte[] downloaded = Proto.read(PlaylistCommands.open("PLabc", true), 48_687_626);
        assertArrayEquals(Proto.join(online, Proto.number(7, 1)), downloaded);
    }

    @Test
    public void theButtonCanBeReadAgain() {
        byte[] data = BarButton.create("id", "Favoris", PlaylistCommands.open("PLabc", false));
        assertEquals(new BarButton("id", "Favoris"), BarButton.of(data));
        assertNull(BarButton.of(new byte[0]));
    }

    @Test
    public void theButtonFollowsAnotherOne() {
        List<String> ids = List.of("home", "search", "library");
        assertEquals("not chosen", 3, BarButton.place(ids, null));
        assertEquals(0, BarButton.place(ids, Position.FIRST));
        assertEquals(1, BarButton.place(ids, "home"));
        assertEquals(3, BarButton.place(ids, "library"));
        assertEquals("not there anymore", 3, BarButton.place(ids, "explore"));
        assertEquals("empty bar", 0, BarButton.place(List.of(), "home"));
    }
}
