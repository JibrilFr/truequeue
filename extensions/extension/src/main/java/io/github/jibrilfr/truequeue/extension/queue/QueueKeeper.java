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
import java.util.WeakHashMap;

import io.github.jibrilfr.truequeue.extension.app.AppContext;
import io.github.jibrilfr.truequeue.extension.app.Log;
import io.github.jibrilfr.truequeue.extension.app.Messages;
import io.github.jibrilfr.truequeue.extension.commands.QueueCommands;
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
    /** The entries of the user that the app refuses in the present queue, until another one starts. */
    private static final Map<Long, Object> WAITING = new LinkedHashMap<>();
    /** The entries after the ones of the user. */
    private static List<Long> rest = List.of();

    /** The songs the app asked its server for, with the number of the request. */
    private static final Map<Object, Long> REQUESTS = new WeakHashMap<>();
    private static long lastRequest;
    private static final DragPath DRAG = new DragPath();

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
    /** Every entry the user cleared, since the app can bring them back later. */
    private static final Set<Long> UNWANTED = new HashSet<>();

    /** If the songs saved before the app closed were already looked for. */
    private static boolean restored;
    /** Each song to add again is a request to the server. */
    private static final int MAXIMUM_ADDED_AGAIN = 50;

    /** Between the ids of the song and of the video of an entry. */
    private static final String VERSIONS = "/";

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

    /**
     * Hook: the app asks its server for songs the user adds.
     *
     * @param request What receives the answer.
     */
    public static void asked(Object request) {
        REQUESTS.put(request, ++lastRequest);
    }

    /** Hook: if the request that adds songs must not tell the server which queue they are for. */
    public static boolean isHiddenFromServer() {
        try {
            // Songs added to an empty queue are the whole queue.
            return isActive() && queue.truequeue_current() >= 0;
        } catch (Exception ex) {
            Log.error("isHiddenFromServer failed", ex);
            return false;
        }
    }

    /**
     * Hook: the server answered to this request. Its answer can describe a new queue, which is not the one that plays.
     *
     * @param hasContext Not 0 if there is a description.
     * @return 0 to ignore it.
     */
    public static int keepQueueContext(int hasContext) {
        return isHiddenFromServer() ? 0 : hasContext;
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
     * @param request  What received the answer of the server.
     * @param position Where the user wanted them, a constant of an enum of the app.
     */
    public static void afterAdding(Object request, Enum<?> position) {
        try {
            Set<Long> before = idsBeforeAdding;
            idsBeforeAdding = null;
            if (before == null || !isActive()) return;

            List<Long> added = new ArrayList<>();
            Set<String> songs = new HashSet<>();
            for (Object item : items()) {
                long id = queue.truequeue_id(item);
                if (before.contains(id)) continue;
                added.add(id);
                songs.add(songOf(item));
            }
            Long number = REQUESTS.remove(request);
            add(added, position, number == null ? ++lastRequest : number);
            removeSuggestions(songs);
        } catch (Exception ex) {
            Log.error("afterAdding failed", ex);
        }
    }

    /** The app leaves a suggestion in its place when the user adds it to the queue, so it would play twice. */
    private static void removeSuggestions(Set<String> songs) {
        Object[] suggestions = queue.truequeue_items(QueueAccess.SUGGESTIONS);
        for (int index = suggestions.length - 1; index >= 0; index--) {
            if (songs.contains(songOf(suggestions[index]))) queue.truequeue_remove(QueueAccess.SUGGESTIONS, index);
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
            MINE.remove(id);
            add(List.of(id), position, ++lastRequest);
        } catch (Exception ex) {
            Log.error("afterMovingInstead failed", ex);
        }
    }

    private static void add(List<Long> added, Enum<?> position, long request) {
        if (isPlayNext(position)) {
            MINE.addFirst(added);
        } else {
            MINE.addLast(added, request);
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
            if (queue != null && MINE.remove(queue.truequeue_id(item))) changed();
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
            final boolean isBack = DRAG.isBack(to);
            DRAG.end();
            if (list != QueueAccess.QUEUE || !isActive()) return;
            changed();
            if (isBack) return;
            Object[] items = items();
            if (to < 0 || to >= items.length) return;

            long id = queue.truequeue_id(items[to]);
            Drag result = MINE.drag(ids(items), queue.truequeue_current(), id);
            if (result == Drag.JOINED) Messages.show("added");
            Log.debug("Dragged to " + to + ": " + result + ", now " + MINE.size());
        } catch (Exception ex) {
            Log.error("dragged failed", ex);
        }
    }

    /** Hook: the user moves an entry over another one, and did not drop it yet. */
    public static void dragging(int list, ShownList shown, int from, int to) {
        try {
            DRAG.move(from, to);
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
            if (!DRAG.isBack(to)) preview.drag(ids, current, ids.get(to));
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
        UNWANTED.addAll(CLEARED.keySet());
        removeUnwanted();
        saveSoon();

        // The button to undo is above the next song, so there is none without it.
        if (queue.truequeue_current() + 1 >= items().length
                && queue.truequeue_items(QueueAccess.SUGGESTIONS).length == 0) {
            Messages.show("cleared");
        }
        MAIN.removeCallbacks(FORGET_CLEARED);
        MAIN.postDelayed(FORGET_CLEARED, UNDO_MILLISECONDS);
        changed();
    }

    private static void removeUnwanted() {
        List<Integer> unwanted = QueueOrder.unwanted(ids(items()), queue.truequeue_current(), UNWANTED);
        for (int index : unwanted) queue.truequeue_remove(QueueAccess.QUEUE, index);
    }

    static void undoClear() {
        UNWANTED.removeAll(CLEARED.keySet());
        putBack(CLEARED);
        forgetCleared();
    }

    private static void forgetCleared() {
        MAIN.removeCallbacks(FORGET_CLEARED);
        CLEARED.clear();
        changed();
    }

    /** Puts entries that left the queue of the app back in the one of the user. */
    private static void putBack(Map<Long, Object> items) {
        ITEMS.putAll(items);
        MINE.addFirst(items.keySet());
        rest = List.of();
    }

    /** @return The id of an entry, or null if the queue does not exist yet. */
    @Nullable
    static Long idOf(Object item) {
        return queue == null || item == null || !Feature.PERSONAL_QUEUE.isOn() ? null : queue.truequeue_id(item);
    }

    private static void showSections(List<Long> ids, int current, PersonalQueue mine) {
        final int first = current + 1;
        final int afterMine = first + mine.size();
        final boolean canUndo = mine.isEmpty() && !CLEARED.isEmpty();
        Long firstRest = null;
        // The rest needs no title when it is alone.
        if (!mine.isEmpty() || canUndo) {
            if (afterMine < ids.size()) {
                firstRest = ids.get(afterMine);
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
            if (queue == null || !Feature.PERSONAL_QUEUE.isOn()) return;
            final boolean isLocal = queue.truequeue_isLocal();
            if (isLocal) removeUnwanted();

            Object[] items = items();
            int current = queue.truequeue_current();
            // The queue is empty for a moment while another playlist loads.
            if (current < 0 || current >= items.length) return;
            if (!isLocal) {
                followOtherDevice(items, current);
                return;
            }

            if (!restored) {
                restored = true;
                restore(items, current);
            }
            MINE.playing(
                    queue.truequeue_id(items[current]),
                    current + 1 < items.length ? queue.truequeue_id(items[current + 1]) : null);
            rememberItems(items);
            setAside(items[current]);
            if (!putBackMissing(ids(items), current)) return;
            moveIntoPlace();

            List<Long> arranged = ids(items());
            int playing = queue.truequeue_current();
            rest = QueueOrder.rest(arranged, playing, MINE.ids());
            showSections(arranged, playing, MINE);
            if (SavedQueue.save(AppContext.get(), songs())) saveSoon();
        } catch (Exception ex) {
            Log.error("arrange failed", ex);
        }
    }

    /** The other device has its own order. The songs it played must not come back once this device plays again. */
    private static void followOtherDevice(Object[] items, int current) {
        QueueSections.show(QueueSections.Sections.NONE);
        if (!restored) return;
        MINE.follow(ids(items), current);
        rememberItems(items);
        SavedQueue.save(AppContext.get(), songs());
    }

    private static void rememberItems(Object[] items) {
        Set<Long> mine = new HashSet<>(MINE.ids());
        for (Object item : items) {
            long id = queue.truequeue_id(item);
            if (mine.contains(id)) ITEMS.put(id, item);
        }
        ITEMS.keySet().retainAll(mine);
    }

    /** The app does not allow files of this device and songs of YouTube Music in the same queue. */
    private static void setAside(Object playing) {
        final boolean isDeviceFile = queue.truequeue_isDeviceFile(playing);
        Map<Long, Object> allowed = new LinkedHashMap<>();
        WAITING.forEach((id, item) -> {
            if (queue.truequeue_isDeviceFile(item) == isDeviceFile) allowed.put(id, item);
        });
        WAITING.keySet().removeAll(allowed.keySet());
        ITEMS.forEach((id, item) -> {
            if (queue.truequeue_isDeviceFile(item) != isDeviceFile && MINE.remove(id)) WAITING.put(id, item);
        });
        ITEMS.keySet().removeAll(WAITING.keySet());
        if (!allowed.isEmpty()) putBack(allowed);
    }

    private static void saveSoon() {
        MAIN.removeCallbacks(SAVE);
        MAIN.postDelayed(SAVE, SAVE_DELAY_MILLISECONDS);
    }

    /** The app often saves its queue only once the next song starts, so the last changes would be lost when it closes. */
    private static void save() {
        try {
            if (saver != null) saver.truequeue_save();
        } catch (Exception ex) {
            Log.error("save failed", ex);
        }
    }

    /**
     * The app replaces its whole queue when the user starts another playlist.
     *
     * @return If the queue now has the songs of the user.
     */
    private static boolean putBackMissing(List<Long> ids, int current) {
        Set<Long> known = new HashSet<>(ids);
        List<Object> missing = new ArrayList<>();
        final boolean wasReplaced = QueueOrder.wasReplaced(rest, ids);
        for (long id : MINE.ids()) {
            if (known.contains(id)) continue;
            Object item = ITEMS.get(id);
            if (item == null || !wasReplaced) {
                MINE.remove(id);
            } else {
                // The new playlist can play songs while the previous one played videos.
                if (item instanceof VersionedItem versioned) versioned.truequeue_followPlayer();
                missing.add(item);
            }
        }
        if (missing.isEmpty()) return true;
        if (!CHANGES.allows(SystemClock.uptimeMillis())) return false;
        Log.debug("Putting back " + missing.size());
        queue.truequeue_insert(current + 1, missing);
        return true;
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
        SavedQueue.Found found = SavedQueue.find(saved, songOf(items[current]), next);
        List<Long> ids = new ArrayList<>();
        for (int index = current + 1; index <= current + found.count(); index++) {
            ids.add(queue.truequeue_id(items[index]));
        }
        MINE.addFirst(ids);
        Log.debug("Restored " + ids.size() + " of " + saved.size() + ", " + next.size() + " songs come next, adding "
                + found.missing().size() + " again");

        if (queue.truequeue_isDeviceFile(items[current])) return;
        found.missing().stream().limit(MAXIMUM_ADDED_AGAIN).forEach(song -> queue.truequeue_enqueue(
                QueueCommands.addToQueue(new QueueCommands.Song(song.split(VERSIONS)[0], false))));
    }

    private static List<String> songs() {
        List<String> songs = new ArrayList<>();
        for (long id : MINE.ids()) songs.add(songOf(ITEMS.get(id)));
        for (Object item : WAITING.values()) songs.add(songOf(item));
        return songs;
    }

    /** Identifies a song whether the player plays its song or its video. */
    private static String songOf(Object item) {
        return TextUtils.join(VERSIONS, queue.truequeue_videoIds(item));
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
        WAITING.clear();
        SavedQueue.save(AppContext.get(), List.of());
    }
}
