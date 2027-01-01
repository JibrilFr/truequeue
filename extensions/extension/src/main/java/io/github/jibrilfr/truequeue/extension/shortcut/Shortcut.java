package io.github.jibrilfr.truequeue.extension.shortcut;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.jibrilfr.truequeue.extension.app.AppContext;
import io.github.jibrilfr.truequeue.extension.app.AppResources;
import io.github.jibrilfr.truequeue.extension.app.Diagnostic;
import io.github.jibrilfr.truequeue.extension.app.Log;
import io.github.jibrilfr.truequeue.extension.settings.Feature;

/** A button for a playlist in the bar at the bottom of the app. Everything runs on the main thread. */
@SuppressWarnings("unused")
public final class Shortcut {

    /** The id of the button. Those of the app start with other letters. */
    private static final String ID = "truequeue_shortcut";
    private static final int ADD_ICON = 274;
    private static final int REMOVE_ICON = 1281;
    private static final int KNOWN_PAGES = 50;

    /** The pages that were shown, by playlist. The menu of a page does not have its name or its picture. */
    private static final Map<String, Page> PAGES = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Entry<String, Page> eldest) {
            return size() > KNOWN_PAGES;
        }
    };

    private static WeakReference<BarAccess> bar = new WeakReference<>(null);
    /** The buttons of the bar with the shortcut, in their order. */
    private static List<BarButton> buttons = List.of();
    private static final Map<String, WeakReference<View>> TABS = new HashMap<>();
    /** What the views of the buttons are in. */
    private static WeakReference<ViewGroup> strip = new WeakReference<>(null);
    /** If a menu offered the shortcut, so its command can come. */
    private static volatile boolean isOffered;

    private Shortcut() {
    }

    /**
     * Hook: the app is about to show the header of a page.
     *
     * @return Always null, since the header stays the same.
     */
    @Nullable
    public static byte[] readHeader(byte[] data) {
        try {
            if (!Feature.PLAYLIST_SHORTCUT.isOn()) return null;
            Page page = Page.of(data);
            PageOpener.pageShown();
            Diagnostic.note("Shortcut", page == null ? "not a playlist"
                    : "playlist " + page.playlistId().substring(0, Math.min(2, page.playlistId().length()))
                            + (Covers.isAllowed(page.coverUrl()) ? " with a cover" : " without a cover"));
            if (page == null) return null;
            if (page.isEmpty()) {
                BarAccess access = bar.get();
                Page saved = SavedPage.get(AppContext.get());
                if (access != null && saved != null) PageOpener.emptyPageShown(access, saved.playlistId());
                return null;
            }
            PAGES.put(page.playlistId(), page);
            update(page);
        } catch (Exception ex) {
            Log.error("readHeader failed", ex);
        }
        return null;
    }

    /**
     * Hook: the app is about to open a menu.
     *
     * @return The data to use instead, or null to change nothing.
     */
    @Nullable
    public static byte[] changeMenu(byte[] data) {
        try {
            Context context = AppContext.get();
            if (context == null || !Feature.PLAYLIST_SHORTCUT.isOn()) return null;
            String playlistId = ShortcutMenu.playlistOf(data, PAGES::containsKey);
            if (playlistId == null) return null;

            final boolean isInBar = isInBar(context, playlistId);
            isOffered = true;
            return ShortcutMenu.add(data, AppResources.text(context, isInBar ? "shortcut_remove" : "shortcut_add"),
                    isInBar ? REMOVE_ICON : ADD_ICON, PlaylistCommands.shortcut(playlistId));
        } catch (Exception ex) {
            Log.error("changeMenu failed", ex);
            return null;
        }
    }

    /** Hook: avoids preparing the commands of the app when none can be the one of the shortcut. */
    public static boolean isOffered() {
        return isOffered;
    }

    /**
     * Hook: the app is about to run a command.
     *
     * @return If it is the one of the shortcut, which the app does not know.
     */
    public static boolean run(byte[] command) {
        try {
            String playlistId = PlaylistCommands.shortcutOf(command);
            if (playlistId == null) return false;
            Context context = AppContext.get();
            if (context == null) return true;

            final boolean isInBar = isInBar(context, playlistId);
            Page page = PAGES.get(playlistId);
            if (!isInBar && page == null) return true;
            SavedPage.set(context, isInBar ? null : page);
            refresh();
            String message = isInBar ? AppResources.text(context, "shortcut_removed")
                    : AppResources.text(context, "shortcut_added", page.title());
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            return true;
        } catch (Exception ex) {
            Log.error("run failed", ex);
            return false;
        }
    }

    /**
     * Hook: the app is about to show the buttons of the bar.
     *
     * @param access The class that shows them.
     * @param shown  The buttons, which the hook changes.
     */
    public static void addTo(BarAccess access, List<Object> shown) {
        try {
            bar = new WeakReference<>(access);
            resetTabs();
            List<BarButton> named = new ArrayList<>();
            for (Object button : shown) {
                BarButton known = BarButton.of(access.truequeue_data(button));
                named.add(known == null ? new BarButton("", "") : known);
            }
            Context context = AppContext.get();
            Page page = context == null || !Feature.PLAYLIST_SHORTCUT.isOn() ? null : SavedPage.get(context);
            final boolean isThere = named.stream().anyMatch(button -> button.id().equals(ID));
            if (page != null && !isThere && !shown.isEmpty()) {
                byte[] data = BarButton.create(ID, page.title(), PlaylistCommands.open(page.playlistId(), false));
                List<String> ids = named.stream().map(BarButton::id).collect(Collectors.toList());
                final int place = BarButton.place(ids, Position.get(context));
                shown.add(place, access.truequeue_button(data));
                named.add(place, new BarButton(ID, page.title()));
            }
            buttons = named;
            TABS.clear();
        } catch (Exception ex) {
            Log.error("addTo failed", ex);
        }
    }

    /**
     * The app is about to use the views of the buttons again, maybe for other ones. Other patches can have hidden a view, or
     * changed what a touch on it does, which must not go to another button. They do it again for the button they want.
     */
    private static void resetTabs() {
        ViewGroup tabs = strip.get();
        if (tabs == null) return;
        for (int index = 0; index < tabs.getChildCount(); index++) {
            View tab = tabs.getChildAt(index);
            tab.setVisibility(View.VISIBLE);
            tab.setOnTouchListener(null);
            tab.setAccessibilityDelegate(null);
            tab.setOnLongClickListener(null);
            tab.setLongClickable(false);
        }
    }

    /** Hook: the app added the view of a button to the bar. */
    public static void tabCreated(View tab) {
        try {
            if (!(tab.getParent() instanceof ViewGroup tabs)) return;
            strip = new WeakReference<>(tabs);
            final int index = tabs.indexOfChild(tab);
            if (index >= buttons.size()) return;
            String id = buttons.get(index).id();
            TABS.put(id, new WeakReference<>(tab));
            if (!id.equals(ID)) return;

            Context context = tab.getContext();
            Page page = SavedPage.get(context);
            if (page != null && tab.findViewById(AppResources.viewId(context, "icon")) instanceof ImageView icon) {
                CoverView cover = CoverView.replace(icon);
                Covers.load(context, page.coverUrl(), cover::show);
            }
        } catch (Exception ex) {
            Log.error("tabCreated failed", ex);
        }
    }

    /**
     * Hook: the user taps a button of the bar.
     *
     * @return If it is the one of the shortcut, which opens a page and is not a tab.
     */
    public static boolean open(String id) {
        if (!ID.equals(id)) return false;
        try {
            Context context = AppContext.get();
            BarAccess access = bar.get();
            Page page = context == null ? null : SavedPage.get(context);
            if (access != null && page != null) PageOpener.open(context, access, page.playlistId());
        } catch (Exception ex) {
            Log.error("open failed", ex);
        }
        return true;
    }

    /** Shows the bar again after a change. */
    public static void refresh() {
        BarAccess access = bar.get();
        if (access != null) access.truequeue_refresh();
    }

    /** @return The title of the playlist in the bar, or null if there is none. */
    @Nullable
    public static String title(Context context) {
        Page page = SavedPage.get(context);
        return page == null ? null : page.title();
    }

    /** @return The names of the other buttons that the user sees in the bar, by id, in their order. */
    public static Map<String, String> otherButtons() {
        Map<String, String> others = new LinkedHashMap<>();
        for (BarButton button : buttons) {
            WeakReference<View> reference = TABS.get(button.id());
            View tab = reference == null ? null : reference.get();
            // Other patches can hide a button once it is there.
            final boolean isHidden = tab == null || tab.getVisibility() != View.VISIBLE;
            if (!isHidden && !button.id().equals(ID) && !button.label().isEmpty()) others.put(button.id(), button.label());
        }
        return others;
    }

    private static boolean isInBar(Context context, String playlistId) {
        Page page = SavedPage.get(context);
        return page != null && page.playlistId().equals(playlistId);
    }

    /** The user or the server can change the name and the picture of the playlist. */
    private static void update(Page page) {
        Context context = AppContext.get();
        Page saved = context == null ? null : SavedPage.get(context);
        if (saved == null || !saved.playlistId().equals(page.playlistId())) return;
        WeakReference<View> reference = TABS.get(ID);
        View tab = reference == null ? null : reference.get();

        if (!saved.title().equals(page.title())) {
            SavedPage.set(context, new Page(page.playlistId(), page.title(), saved.coverUrl()));
            if (tab != null && tab.findViewById(AppResources.viewId(context, "text1")) instanceof TextView label) {
                label.setText(page.title());
            }
        }

        if (tab == null || !(tab.findViewById(AppResources.viewId(context, "icon")) instanceof CoverView cover)) return;
        if (cover.hasCover() && saved.coverUrl().equals(page.coverUrl())) return;
        Covers.load(context, page.coverUrl(), picture -> {
            cover.show(picture);
            // Only now, or the button would lose its picture without a network.
            if (isInBar(context, page.playlistId())) SavedPage.set(context, page);
        });
    }
}
