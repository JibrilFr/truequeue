package io.github.jibrilfr.truequeue.extension.swipe;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

public class QueueCommandsTest {

    private static final int WATCH_ENDPOINT = 48_687_757;
    private static final int BROWSE_ENDPOINT = 48_687_626;

    private static byte[] text(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] watch(byte[] content) {
        // A real command starts with tracking data.
        return Proto.join(Proto.message(1, text("tracking")), Proto.message(WATCH_ENDPOINT, content));
    }

    @Test
    public void theSongOfACommandThatPlaysItIsFound() {
        assertEquals("abcdefghijk", QueueCommands.songOf(watch(Proto.message(1, text("abcdefghijk")))));

        byte[] inPlaylist = Proto.join(Proto.message(2, text("PLplaylist")),
                Proto.join(Proto.number(3, 300), Proto.message(1, text("abcdefghijk"))));
        assertEquals("abcdefghijk", QueueCommands.songOf(watch(inPlaylist)));
    }

    @Test
    public void theSongOfACommandThatAddsItIsFound() {
        assertEquals("abcdefghijk", QueueCommands.songOf(QueueCommands.addToQueue("abcdefghijk")));
    }

    @Test
    public void otherCommandsHaveNoSong() {
        assertNull("page", QueueCommands.songOf(Proto.message(BROWSE_ENDPOINT, Proto.message(1, text("MPREalbum")))));
        assertNull("playlist", QueueCommands.songOf(watch(Proto.message(2, text("PLplaylist")))));
        assertNull("no id", QueueCommands.songOf(watch(Proto.message(1, new byte[0]))));
        assertNull("empty", QueueCommands.songOf(new byte[0]));
    }

    @Test
    public void addToQueueIsTheCommandOfTheApp() {
        assertArrayEquals(
                new byte[]{(byte) 0x92, (byte) 0x8F, (byte) 0xB5, (byte) 0xEE, 0x04, 0x07,
                        0x0A, 0x03, 0x0A, 0x01, 'a', 0x10, 0x02},
                QueueCommands.addToQueue("a"));
    }

    @Test
    public void damagedCommandsAreIgnored() {
        byte[] command = watch(Proto.message(1, text("abcdefghijk")));
        for (int length = 0; length < command.length; length++) {
            assertNull("cut at " + length, QueueCommands.songOf(Arrays.copyOf(command, length)));
        }

        Random random = new Random(1);
        for (int count = 0; count < 20_000; count++) {
            byte[] noise = new byte[random.nextInt(40)];
            random.nextBytes(noise);
            QueueCommands.songOf(noise);

            byte[] damaged = command.clone();
            damaged[random.nextInt(damaged.length)] = (byte) random.nextInt();
            QueueCommands.songOf(damaged);
        }
    }
}
