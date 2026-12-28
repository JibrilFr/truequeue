package io.github.jibrilfr.truequeue.extension.queue;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The songs the user chose to play next, in order.
 *
 * <p>The app keeps a single list that mixes these songs with the rest of the playlist. This class only remembers which
 * entries of that list are the user's. An entry is known by its id in the list and not by its song, since the same
 * song can be added twice.
 *
 * <p>The user's songs always sit together, right after the playing song. {@link QueueOrder} puts them back there
 * whenever the app changes its list.
 *
 * <p>Not thread safe. It does not depend on Android or on the app.
 */
public final class PersonalQueue {

    /** What a drag did to the dragged entry. */
    public enum Drag {
        /** It joined the user's queue. */
        JOINED,
        /** It left the user's queue. */
        LEFT,
        /** It stayed in the part it was in. */
        STAYED
    }

    /** Where an entry was dropped, if it is exactly between the user's queue and the rest. */
    public enum Boundary {
        /** On the side of the user's queue. */
        ABOVE,
        /** On the side of the rest of the playlist. */
        BELOW,
        /** Not known, so the entry stays in the part it was in. */
        UNKNOWN
    }

    private final List<Long> ids = new ArrayList<>();
    /** The playing entry, if it left the user's queue because it started. */
    @Nullable
    private Long started;

    /** The entries of the user, in the order they play. */
    public List<Long> ids() {
        return new ArrayList<>(ids);
    }

    public boolean isEmpty() {
        return ids.isEmpty();
    }

    public int size() {
        return ids.size();
    }

    public boolean contains(long id) {
        return ids.contains(id);
    }

    /** Adds entries after the last one of the user, as "Add to queue" does. */
    public void addLast(Collection<Long> added) {
        insert(ids.size(), added);
    }

    /** Adds entries before the first one of the user, as "Play next" does. */
    public void addFirst(Collection<Long> added) {
        insert(0, added);
    }

    private void insert(int index, Collection<Long> added) {
        Set<Long> known = new HashSet<>(ids);
        List<Long> fresh = new ArrayList<>();
        for (Long id : added) {
            if (known.add(id)) fresh.add(id);
        }
        ids.addAll(index, fresh);
    }

    public void clear() {
        ids.clear();
        started = null;
    }

    /** Forgets an entry the user removed. */
    public boolean remove(long id) {
        return ids.remove((Long) id);
    }

    /**
     * Follows the playing entry.
     *
     * <p>When an entry of the user starts, the ones before it were skipped, so they leave with it. When the user jumps to
     * a song of the playlist, nothing leaves: the user's songs still come next.
     *
     * @param id   The playing entry.
     * @param next The entry after it in the list of the app, or null.
     */
    public void playing(long id, @Nullable Long next) {
        if (started != null && started != id) {
            // The user went back to the previous song, so the one that had started is the next one again.
            if (started.equals(next)) addFirst(List.of(started));
            started = null;
        }

        int index = ids.indexOf(id);
        if (index < 0) return;
        ids.subList(0, index + 1).clear();
        started = id;
    }

    /**
     * Follows an entry the user dragged inside the list of the app.
     *
     * @param list     The entries of the app after the drag.
     * @param current  The index of the playing entry after the drag, or -1.
     * @param dragged  The entry the user dragged.
     * @param boundary The side it was dropped on, used only if it is exactly between the two parts.
     */
    public Drag drag(List<Long> list, int current, long dragged, Boundary boundary) {
        int position = list.indexOf(dragged);
        if (position < 0) return Drag.STAYED;

        final boolean wasMine = ids.remove((Long) dragged);
        // How many entries of the user play before the dragged one, if it is still in their part.
        final int offset = position - current - 1;
        final boolean isMine;
        if (offset < 0 || offset > ids.size()) {
            isMine = false;
        } else if (offset < ids.size()) {
            isMine = true;
        } else {
            isMine = boundary == Boundary.UNKNOWN ? wasMine : boundary == Boundary.ABOVE;
        }

        if (isMine) ids.add(offset, dragged);
        if (isMine == wasMine) return Drag.STAYED;
        return isMine ? Drag.JOINED : Drag.LEFT;
    }
}
