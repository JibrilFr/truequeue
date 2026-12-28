package io.github.jibrilfr.truequeue.extension.settings;

import android.content.Context;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.preference.SwitchPreference;

import io.github.jibrilfr.truequeue.extension.app.AppResources;
import io.github.jibrilfr.truequeue.extension.app.Log;
import io.github.jibrilfr.truequeue.extension.queue.QueueKeeper;

/** Adds the settings to those of Morphe, if its patches are used too. */
@SuppressWarnings({"deprecation", "unused"})
public final class SettingsScreen {

    private static final String KEY = "truequeue_settings";

    private SettingsScreen() {
    }

    /** Hook: Morphe creates its settings. */
    public static void add(PreferenceFragment fragment) {
        try {
            Context context = fragment.getActivity();
            PreferenceScreen main = fragment.getPreferenceScreen();
            if (context == null || main == null || main.findPreference(KEY) != null) return;

            PreferenceScreen screen = fragment.getPreferenceManager().createPreferenceScreen(context);
            screen.setKey(KEY);
            screen.setPersistent(false);
            screen.setTitle(AppResources.text(context, "settings"));
            screen.setSummary(AppResources.text(context, "settings_summary"));
            if (hasPersonalQueue()) addSwitch(screen, Feature.PERSONAL_QUEUE, "personal_queue");
            if (hasSwipeToQueue()) addSwitch(screen, Feature.SWIPE_TO_QUEUE, "swipe_to_queue");
            main.addPreference(screen);
        } catch (Exception ex) {
            Log.error("add failed", ex);
        }
    }

    private static void addSwitch(PreferenceScreen screen, Feature feature, String text) {
        Context context = screen.getContext();
        SwitchPreference preference = new SwitchPreference(context);
        preference.setKey("truequeue_" + text);
        // Saved by the feature.
        preference.setPersistent(false);
        preference.setTitle(AppResources.text(context, text));
        preference.setSummary(AppResources.text(context, text + "_summary"));
        preference.setChecked(feature.isOn());
        preference.setOnPreferenceChangeListener((changed, value) -> {
            feature.set(context, (boolean) value);
            if (feature == Feature.PERSONAL_QUEUE) QueueKeeper.turned((boolean) value);
            return true;
        });
        screen.addPreference(preference);
    }

    /** The patch changes the value if it is applied. */
    private static boolean hasPersonalQueue() {
        return false;
    }

    /** The patch changes the value if it is applied. */
    private static boolean hasSwipeToQueue() {
        return false;
    }
}
