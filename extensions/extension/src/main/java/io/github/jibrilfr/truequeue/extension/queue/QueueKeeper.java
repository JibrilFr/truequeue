package io.github.jibrilfr.truequeue.extension.queue;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import java.lang.ref.Reference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.jibrilfr.truequeue.extension.app.AppContext;
import io.github.jibrilfr.truequeue.extension.app.Log;
import io.github.jibrilfr.truequeue.extension.app.Messages;
import io.github.jibrilfr.truequeue.extension.queue.PersonalQueue.Drag;
import io.github.jibrilfr.truequeue.extension.settings.Feature;

/**
 * Keeps the songs of the user right after the playing song, whatever the app does to its queue.
 *
 * <p>The patch calls the methods marked as hooks. They only note what the user did. The queue of the app is put in order
 * a moment later, once the app is done with its own change.
 *
 * <p>If anything fails, the error is logged and the queue of the app stays as the app made it.
 */
@SuppressWarnings("unused")
public final class QueueKeeper {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable ARRANGE = QueueKeeper::arrange;

    private static final Runnable SAVE = QueueKeeper::save;
    /** Several changes in a row are saved once. */
    private static final long SAVE_DELAY_MILLISECONDS = 1000;

    /** Far more than the user can do, in case the app keeps undoing the changes. */
    private static final RunLimiter CHANGES = new RunLimiter(20, 2000);

    private static final PersonalQueue MINE = new PersonalQueue();
    /** The entries of the user, to put them back when the app replaces its queue. */
    private static final Map<Long, Object> ITEMS = new HashMap<>();

    @Nullable
    private static QueueAccess queue;
    @Nullable
    private static QueueSaver saver;
    /** The entries of the queue before the app adds some, or null when it is not adding any. */
    @Nullable
    private static Set<Long> idsBeforeAdding;
    /** The entries of the user before they cleared the queue, to be able to undo it. */
    private static final Map<Long, Object> CLEARED = new LinkedHashMap<>();
    private static final Runnable FORGET_CLEARED = QueueKeeper::forgetCleared;
    private static final long UNDO_MILLISECONDS = 6000;

    /** If the songs saved before the app closed were already looked for. */
    private static boolean restored;

    private QueueKeeper() {
    }

    /** Hook: the app created its queue. */
    public static void created(QueueAccess access) {
        try {
            queue = access;
            access.truequeue_listen(new QueueListener(), new PlayingListener());
            changed();
        } catch (Exception ex) {
            Log.error("created failed", ex);
        }
    }

    /** Hook: the app created what saves its queue. */
    public static void saverCreated(QueueSaver created) {
        saver = created;
    }

    /** Hook: the queue or the playing song changed. Called on any thread, and often. */
    public static void changed() {
        if (!Feature.PERSONAL_QUEUE.isOn()) return;
        MAIN.removeCallbacks(ARRANGE);
        MAIN.post(ARRANGE);
    }

    /** Hook: the app is about to add songs the user asked for. */
    public static void beforeAdding() {
        try {
            idsBeforeAdding = isActive() ? new HashSet<>(ids(items())) : null;
        } catch (Exception ex) {
            Log.error("beforeAdding failed", ex);
        }
    }

    /**
     * Hook: the app added the songs the user asked for.
     *
     * @param position Where the user wanted them, a constant of an enum of the app.
     */
    public static void afterAdding(Enum<?> position) {
        try {
            Set<Long> before = idsBeforeAdding;
            idsBeforeAdding = null;
            if (before == null || !isActive()) return;

            List<Long> added = new ArrayList<>();
            for (Object item : items()) {
                long id = queue.truequeue_id(item);
                if (before.contains(id)) continue;
                added.add(id);
                ITEMS.put(id, item);
                removeSuggestion(songOf(item));
            }
            add(added, position);
        } catch (Exception ex) {
            Log.error("afterAdding failed", ex);
        }
    }

    /** The app leaves a suggestion in its place when the user adds it to the queue, so it would play twice. */
    private static void removeSuggestion(String song) {
        Object[] suggestions = queue.truequeue_items(QueueAccess.SUGGESTIONS);
        for (int index = suggestions.length - 1; index >= 0; index--) {
            if (song.equals(songOf(suggestions[index]))) {
                queue.truequeue_remove(QueueAccess.SUGGESTIONS, index);
            }
        }
    }

    /**
     * Hook: the user added a song that the app already had, either in the queue or in the suggestions of autoplay, so the
     * app moved it instead of adding it.
     *
     * @param position Where the user wanted it, a constant of an enum of the app.
     */
    public static void afterMovingInstead(boolean moved, Enum<?> position) {
        try {
            if (!moved || !isActive()) return;
            Object[] items = items();
            final int index = isPlayNext(position) ? queue.truequeue_current() + 1 : items.length - 1;
            if (index < 0 || index >= items.length) return;

            long id = queue.truequeue_id(items[index]);
            ITEMS.put(id, items[index]);
            MINE.remove(id);
            add(List.of(id), position);
        } catch (Exception ex) {
            Log.error("afterMovingInstead failed", ex);
        }
    }

    private static void add(List<Long> added, Enum<?> position) {
        if (isPlayNext(position)) {
            MINE.addFirst(added);
        } else {
            MINE.addLast(added);
        }
        Log.debug("Added " + added.size() + ", now " + MINE.size());
        changed();
    }

    private static boolean isPlayNext(Enum<?> position) {
        return position.name().equals("INSERT_AFTER_CURRENT_VIDEO");
    }

    /** Hook: the user removed a song from the queue. */
    public static void removed(Object item) {
        try {
            if (!isActive()) return;
            long id = queue.truequeue_id(item);
            ITEMS.remove(id);
            if (MINE.remove(id)) changed();
        } catch (Exception ex) {
            Log.error("removed failed", ex);
        }
    }

    /**
     * Hook: the user dragged a song.
     *
     * @param list The list it was dragged in.
     * @param to   The index it was dropped at.
     */
    public static void dragged(int list, int to) {
        try {
            if (list != QueueAccess.QUEUE || !isActive()) return;
            Object[] items = items();
            if (to < 0 || to >= items.length) return;

            long id = queue.truequeue_id(items[to]);
            Drag result = MINE.drag(ids(items), queue.truequeue_current(), id);
            if (result == Drag.JOINED) {
                ITEMS.put(id, items[to]);
                Messages.show("added");
            }
            Log.debug("Dragged to " + to + ": " + result + ", now " + MINE.size());
            changed();
        } catch (Exception ex) {
            Log.error("dragged failed", ex);
        }
    }

    /** Hook: the user moves an entry over another one, and did not drop it yet. */
    public static void dragging(int list, ShownList shown, int to) {
        try {
            if (list != QueueAccess.QUEUE || !isActive()) return;
            List<Long> ids = new ArrayList<>();
            for (int index = 0; index < shown.truequeue_size(); index++) {
                Object item = ((Reference<?>) shown.truequeue_get(index)).get();
                if (item == null) return;
                ids.add(queue.truequeue_id(item));
            }
            Object[] items = items();
            int playing = queue.truequeue_current();
            if (playing < 0 || playing >= items.length || to >= ids.size()) return;

            int current = ids.indexOf(queue.truequeue_id(items[playing]));
            PersonalQueue preview = new PersonalQueue(MINE);
            preview.drag(ids, current, ids.get(to));
            showSections(ids, current, preview);
        } catch (Exception ex) {
            Log.error("dragging failed", ex);
        }
    }

    /** Removes the songs of the user from the queue. */
    static void clear() {
        if (!isActive()) return;
        CLEARED.clear();
        for (long id : MINE.ids()) CLEARED.put(id, ITEMS.get(id));
        forget();

        Object[] items = items();
        for (int index = items.length - 1; index >= 0; index--) {
            if (CLEARED.containsKey(queue.truequeue_id(items[index]))) {
                queue.truequeue_remove(QueueAccess.QUEUE, index);
            }
        }
        MAIN.removeCallbacks(FORGET_CLEARED);
        MAIN.postDelayed(FORGET_CLEARED, UNDO_MILLISECONDS);
        changed();
    }

    static void undoClear() {
        ITEMS.putAll(CLEARED);
        MINE.addFirst(CLEARED.keySet());
        forgetCleared();
    }

    private static void forgetCleared() {
        MAIN.removeCallbacks(FORGET_CLEARED);
        CLEARED.clear();
        changed();
    }

    /** @return The id of an entry, or null if the queue does not exist yet. */
    @Nullable
    static Long idOf(Object item) {
        return queue == null || item == null || !Feature.PERSONAL_QUEUE.isOn() ? null : queue.truequeue_id(item);
    }

    private static void showSections(List<Long> ids, int current, PersonalQueue mine) {
        final int first = current + 1;
        final int rest = first + mine.size();
        final boolean canUndo = mine.isEmpty() && !CLEARED.isEmpty();
        Long firstRest = null;
        // The rest needs no title when it is alone.
        if (!mine.isEmpty() || canUndo) {
            if (rest < ids.size()) {
                firstRest = ids.get(rest);
            } else if (canUndo) {
                // Only suggestions are left, which have their own title.
                Object[] suggestions = queue.truequeue_items(QueueAccess.SUGGESTIONS);
                if (suggestions.length > 0) firstRest = queue.truequeue_id(suggestions[0]);
            }
        }
        QueueSections.show(new QueueSections.Sections(
                mine.isEmpty() ? null : ids.get(first), firstRest, mine.size(), canUndo));
    }

    /**
     * Hook: the app opens, and chooses between the queue it saved on this device and the one saved by its server.
     * The server does not know the order of the user's songs, so the queue of this device is used if it has some.
     *
     * @param savedAt When the queue of this device was saved. The most recent queue is used.
     */
    public static long savedQueueTime(long savedAt) {
        try {
            if (Feature.PERSONAL_QUEUE.isOn() && SavedQueue.exists(AppContext.get())) return Long.MAX_VALUE;
        } catch (Exception ex) {
            Log.error("savedQueueTime failed", ex);
        }
        return savedAt;
    }

    private static boolean isActive() {
        return Feature.PERSONAL_QUEUE.isOn() && queue != null && queue.truequeue_isLocal();
    }

    private static Object[] items() {
        return queue.truequeue_items(QueueAccess.QUEUE);
    }

    private static List<Long> ids(Object[] items) {
        List<Long> ids = new ArrayList<>(items.length);
        for (Object item : items) ids.add(queue.truequeue_id(item));
        return ids;
    }

    private static void arrange() {
        try {
            if (!isActive()) return;
            Object[] items = items();
            int current = queue.truequeue_current();
            // The queue is empty for a moment while another playlist loads.
            if (current < 0 || current >= items.length) return;

            if (!restored) {
                restored = true;
                restore(items, current);
            }
            MINE.playing(
                    queue.truequeue_id(items[current]),
                    current + 1 < items.length ? queue.truequeue_id(items[current + 1]) : null);
            putBackMissing(items, current);
            moveIntoPlace();
            ITEMS.keySet().retainAll(MINE.ids());
            showSections(ids(items()), queue.truequeue_current(), MINE);
            if (SavedQueue.save(AppContext.get(), songs())) {
                MAIN.removeCallbacks(SAVE);
                MAIN.postDelayed(SAVE, SAVE_DELAY_MILLISECONDS);
            }
        } catch (Exception ex) {
            Log.error("arrange failed", ex);
        }
    }

    /** The app often saves its queue only once the next song starts, so the last changes would be lost when it closes. */
    private static void save() {
        try {
            if (saver != null) saver.truequeue_save();
        } catch (Exception ex) {
            Log.error("save failed", ex);
        }
    }

    /** The app replaces its whole queue when the user starts another playlist. */
    private static void putBackMissing(Object[] items, int current) {
        Set<Long> known = new HashSet<>(ids(items));
        List<Object> missing = new ArrayList<>();
        for (long id : MINE.ids()) {
            if (known.contains(id)) continue;
            Object item = ITEMS.get(id);
            if (item == null) {
                MINE.remove(id);
            } else {
                // The new playlist can play songs while the previous one played videos.
                if (item instanceof VersionedItem versioned) versioned.truequeue_followPlayer();
                missing.add(item);
            }
        }
        if (missing.isEmpty() || !CHANGES.allows(SystemClock.uptimeMillis())) return;
        Log.debug("Putting back " + missing.size());
        queue.truequeue_insert(current + 1, missing);
    }

    private static void moveIntoPlace() {
        List<Long> ids = ids(items());
        List<Long> arranged = QueueOrder.arrange(ids, queue.truequeue_current(), MINE.ids());
        if (arranged.equals(ids) || !CHANGES.allows(SystemClock.uptimeMillis())) return;
        for (QueueOrder.Move move : QueueOrder.moves(ids, arranged)) {
            Log.debug("Moving " + move.from() + " to " + move.to());
            queue.truequeue_move(move.from(), move.to());
        }
    }

    /** Finds the songs of the user again after the app was closed. */
    private static void restore(Object[] items, int current) {
        List<String> next = new ArrayList<>();
        for (int index = current + 1; index < items.length; index++) next.add(songOf(items[index]));

        List<String> saved = SavedQueue.load(AppContext.get());
        final int count = SavedQueue.countRestored(saved, next);
        List<Long> ids = new ArrayList<>();
        for (int index = current + 1; index <= current + count; index++) {
            long id = queue.truequeue_id(items[index]);
            ids.add(id);
            ITEMS.put(id, items[index]);
        }
        MINE.addLast(ids);
        Log.debug("Restored " + count + " of " + saved.size() + ", " + next.size() + " songs come next");
    }

    private static List<String> songs() {
        List<String> songs = new ArrayList<>();
        for (long id : MINE.ids()) songs.add(songOf(ITEMS.get(id)));
        return songs;
    }

    /** Identifies a song whether the player plays its song or its video. */
    private static String songOf(Object item) {
        return TextUtils.join("/", queue.truequeue_videoIds(item));
    }

    /** The user turned the personal queue on or off. The songs stay in the queue of the app. */
    public static void turned(boolean on) {
        try {
            forget();
            CLEARED.clear();
            QueueSections.show(QueueSections.Sections.NONE);
        } catch (Exception ex) {
            Log.error("turned failed", ex);
        }
    }

    /** Hook: the user closed the player, and the queue with it. */
    public static void dismissed() {
        try {
            forget();
        } catch (Exception ex) {
            Log.error("dismissed failed", ex);
        }
    }

    private static void forget() {
        Log.debug("Forgetting " + MINE.size());
        MINE.clear();
        ITEMS.clear();
        SavedQueue.save(AppContext.get(), List.of());
    }
}
