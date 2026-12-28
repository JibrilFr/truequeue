package io.github.jibrilfr.truequeue.extension.queue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Computes the order the list of the app should have, and the moves that lead to it. */
public final class QueueOrder {

    /**
     * One entry to move in the list of the app.
     *
     * @param from The index of the entry.
     * @param to   The index of the entry once it moved.
     */
    public record Move(int from, int to) {
    }

    private QueueOrder() {
    }

    /**
     * @param list    The entries of the app.
     * @param current The index of the playing entry, or -1.
     * @param mine    The entries of the user, in the order they play.
     * @return The entries of the app, with the ones of the user right after the playing one. The others keep their order.
     */
    public static List<Long> arrange(List<Long> list, int current, List<Long> mine) {
        Set<Long> known = new HashSet<>(list);
        // The playing entry never moves, or the app would lose its place.
        if (current >= 0 && current < list.size()) known.remove(list.get(current));

        List<Long> next = new ArrayList<>();
        for (Long id : mine) {
            if (known.remove(id)) next.add(id);
        }

        Set<Long> moved = new HashSet<>(next);
        List<Long> arranged = new ArrayList<>(list.size());
        if (current < 0) arranged.addAll(next);
        for (int index = 0; index < list.size(); index++) {
            Long id = list.get(index);
            if (!moved.contains(id)) arranged.add(id);
            if (index == current) arranged.addAll(next);
        }
        return arranged;
    }

    /**
     * @param from The entries in their present order.
     * @param to   The same entries in the wanted order.
     * @return The moves to make one after the other. The entries that are already in order do not move.
     */
    public static List<Move> moves(List<Long> from, List<Long> to) {
        if (from.size() != to.size() || !new HashSet<>(from).equals(new HashSet<>(to))) {
            throw new IllegalArgumentException("The two orders do not have the same entries");
        }

        List<Long> work = new ArrayList<>(from);
        List<Move> moves = new ArrayList<>();
        for (int target = 0; target < to.size(); target++) {
            Long wanted = to.get(target);
            if (work.get(target).equals(wanted)) continue;

            // An entry that is only in the way goes to its own place, instead of moving all the entries after it.
            Long blocking = work.get(target);
            int blockingTarget = to.indexOf(blocking);
            if (work.get(target + 1).equals(wanted)) {
                work.add(blockingTarget, work.remove(target));
                moves.add(new Move(target, blockingTarget));
                target--;
                continue;
            }

            int index = work.indexOf(wanted);
            work.add(target, work.remove(index));
            moves.add(new Move(index, target));
        }
        return moves;
    }
}
