package io.github.jibrilfr.truequeue.extension.shortcut;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import java.util.HashSet;
import java.util.Set;

import io.github.jibrilfr.truequeue.extension.app.Log;
import io.github.jibrilfr.truequeue.extension.app.Messages;

/**
 * Opens the page of a playlist, or the one of its downloaded songs if the network is missing or too slow. Everything runs on
 * the main thread.
 */
final class PageOpener {

    private static final long SLOW_MS = 2000;
    /** How the app names the two pages that a playlist can have, with its id in the middle. */
    private static final String ONLINE_PAGE = "playlist_tagVL%sfalse";
    private static final String DOWNLOADED_PAGE = "entity_tagVL%s";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** If the page that is opening has something to show. */
    private static boolean isShown;
    /** The playlists whose downloaded songs the app does not show, for example without a subscription. */
    private static final Set<String> EMPTY = new HashSet<>();

    private PageOpener() {
    }

    static void open(Context context, BarAccess access, String playlistId) {
        MAIN.removeCallbacksAndMessages(null);
        final boolean isDownloaded = !EMPTY.contains(playlistId) && Downloads.has(context, playlistId);
        if (isDownloaded && !hasNetwork(context)) {
            show(access, playlistId, true);
            return;
        }

        final boolean wasOpen = name(playlistId, false).equals(access.truequeue_page());
        show(access, playlistId, false);
        if (!isDownloaded || wasOpen) return;
        isShown = false;
        MAIN.postDelayed(() -> {
            try {
                // The user can have gone elsewhere.
                if (isShown || !name(playlistId, false).equals(access.truequeue_page())) return;
                show(access, playlistId, true);
                Messages.show("shortcut_slow");
            } catch (Exception ex) {
                Log.error("Could not open the downloaded songs", ex);
            }
        }, SLOW_MS);
    }

    /** The app shows the top of a page, so the network is fast enough. */
    static void pageShown() {
        isShown = true;
    }

    /** The app shows an empty playlist. If it is the one of the downloaded songs, the usual page is better. */
    static void emptyPageShown(BarAccess access, String playlistId) {
        MAIN.post(() -> {
            if (!name(playlistId, true).equals(access.truequeue_page()) || !EMPTY.add(playlistId)) return;
            show(access, playlistId, false);
        });
    }

    /** The two pages of a playlist replace each other, so going back does not show the other one. */
    private static void show(BarAccess access, String playlistId, boolean downloaded) {
        if (name(playlistId, !downloaded).equals(access.truequeue_page())) access.truequeue_back();
        access.truequeue_run(PlaylistCommands.open(playlistId, downloaded));
    }

    private static String name(String playlistId, boolean downloaded) {
        return String.format(downloaded ? DOWNLOADED_PAGE : ONLINE_PAGE, playlistId);
    }

    /** A network that Android could not check can still work, so only the absence of any is sure. */
    @SuppressLint("MissingPermission") // The app has it.
    private static boolean hasNetwork(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return network != null && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
