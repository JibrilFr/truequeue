package io.github.jibrilfr.truequeue.extension.shortcut;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.io.File;

import io.github.jibrilfr.truequeue.extension.app.Log;

/** Reads which playlists the app has downloaded, in its own list. */
final class Downloads {

    /** The app has one list for each account. */
    private static final String FILE_PREFIX = "offline.";
    private static final String FILE_SUFFIX = ".db";

    private Downloads() {
    }

    static boolean has(Context context, String playlistId) {
        File folder = context.getDatabasePath(FILE_PREFIX).getParentFile();
        File[] lists = folder == null ? null : folder.listFiles((parent, name) ->
                name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX));
        if (lists == null) return false;
        for (File list : lists) {
            try (SQLiteDatabase database = SQLiteDatabase.openDatabase(list.getPath(), null, SQLiteDatabase.OPEN_READONLY);
                 Cursor found = database.rawQuery("SELECT 1 FROM playlist_video WHERE playlist_id = ? LIMIT 1",
                         new String[]{playlistId})) {
                if (found.moveToFirst()) return true;
            } catch (SQLiteException ex) {
                // The lists can change with the versions of the app. The playlist then opens as if it was not downloaded.
                Log.error("Could not read the downloads", ex);
            }
        }
        return false;
    }
}
