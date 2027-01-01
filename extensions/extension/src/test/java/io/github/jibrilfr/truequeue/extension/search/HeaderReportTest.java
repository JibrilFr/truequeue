package io.github.jibrilfr.truequeue.extension.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.jibrilfr.truequeue.extension.commands.Proto;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class HeaderReportTest {

    private static byte[] text(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] button(String icon, String label) {
        return Proto.message(7, Proto.message(1, Proto.join(Proto.message(1, text(icon)), Proto.message(7, text(label)))));
    }

    @Test
    public void theReportHasTheButtonsButNoName() {
        byte[] header = Proto.join(Proto.message(1, text("My secret playlist")), Proto.number(8, 0),
                button("yt_play", "Play my secret playlist"), button("yt_share", "Share"));
        byte[] data = Proto.message(2, Proto.join(Proto.number(3, 1), Proto.message(5, header)));

        String report = HeaderReport.of(data);
        assertEquals(data.length + " bytes 2>5>[1 8 7(1{yt_play 1.7}) 7(1{yt_share 1.7})] no id", report);
        assertFalse(report.contains("secret"));
    }

    @Test
    public void onlyTheKindOfThePlaylistIsReported() {
        byte[] download = Proto.message(7, Proto.message(3, Proto.message(9,
                Proto.message(73_082_583, Proto.message(1, text("PLsecret"))))));
        String report = HeaderReport.of(Proto.join(download, button("yt_play", ""), button("yt_share", "")));
        assertTrue(report.endsWith("] PL"));
    }

    @Test
    public void anythingCanBeReported() {
        assertEquals("0 bytes [] no id", HeaderReport.of(new byte[0]));
        assertEquals("2 bytes not readable", HeaderReport.of(new byte[]{-1, -1}));
    }
}
