package io.github.jibrilfr.truequeue.extension.queue;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

public class SavedQueueTest {

    @Test
    public void theSongsOfTheUserAreFoundAgain() {
        assertEquals(2, SavedQueue.countRestored(List.of("a", "b"), List.of("a", "b", "p", "q")));
        assertEquals(2, SavedQueue.countRestored(List.of("a", "b"), List.of("a", "b")));
    }

    @Test
    public void aSongThatStartedInTheMeantimeIsSkipped() {
        assertEquals(1, SavedQueue.countRestored(List.of("a", "b"), List.of("b", "p", "q")));
    }

    @Test
    public void anotherQueueRestoresNothing() {
        assertEquals(0, SavedQueue.countRestored(List.of("a", "b"), List.of("p", "a", "b")));
        assertEquals(0, SavedQueue.countRestored(List.of("a", "b"), List.of("a", "p")));
        assertEquals(0, SavedQueue.countRestored(List.of("a"), List.of()));
        assertEquals(0, SavedQueue.countRestored(List.of(), List.of("a")));
    }
}
