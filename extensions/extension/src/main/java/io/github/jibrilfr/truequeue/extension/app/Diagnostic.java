package io.github.jibrilfr.truequeue.extension.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Map;
import java.util.TreeMap;

/**
 * What the user can copy in a bug report. The pages of the app depend on its server, so a problem can exist on one phone
 * only. It never has the name of a song, of a playlist or of a person, and it only leaves the phone if the user pastes it.
 */
public final class Diagnostic {

    private static final Map<String, String> NOTES = new TreeMap<>();

    private Diagnostic() {
    }

    /** Keeps the last note on a subject. */
    public static synchronized void note(String subject, String note) {
        NOTES.put(subject, note);
    }

    public static synchronized void copy(Context context) {
        StringBuilder text = new StringBuilder("TrueQueue, YouTube Music ").append(versionOfApp(context))
                .append(", Android ").append(Build.VERSION.RELEASE);
        NOTES.forEach((subject, note) -> text.append('\n').append(subject).append(": ").append(note));
        context.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("TrueQueue", text));
    }

    private static String versionOfApp(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName;
        } catch (PackageManager.NameNotFoundException ex) {
            return "?";
        }
    }
}
