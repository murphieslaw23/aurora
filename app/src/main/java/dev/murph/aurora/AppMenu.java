package dev.murph.aurora;

import android.app.Activity;
import android.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;

/** Shared app options dialog used by Home, the app grid, and search. */
final class AppMenu {
    interface OnChanged {
        void onChanged();
    }

    private static final int ACTION_PIN = 0;
    private static final int ACTION_HIDE = 1;
    private static final int ACTION_UNHIDE = 2;
    private static final int ACTION_APP_INFO = 3;

    private AppMenu() {}

    /** Returns the shown dialog, or null if the activity is finishing/destroyed. */
    static AlertDialog show(Activity activity, AppEntry entry, AppPrefs prefs,
                            boolean hiddenMode, OnChanged onChanged) {
        if (activity == null || entry == null || prefs == null
                || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        // Capture the desired pin state now; tapping applies exactly this
        // state instead of toggling whatever is current at tap time.
        final boolean desiredPinned = !prefs.isPinned(entry.key);
        if (hiddenMode) {
            labels.add(activity.getString(R.string.unhide_app));
            actions.add(ACTION_UNHIDE);
        } else {
            labels.add(activity.getString(desiredPinned ? R.string.pin_app : R.string.unpin_app));
            actions.add(ACTION_PIN);
            labels.add(activity.getString(R.string.hide_app));
            actions.add(ACTION_HIDE);
        }
        if (Ui.canOpenAppInfo(activity)) {
            labels.add(activity.getString(R.string.app_info));
            actions.add(ACTION_APP_INFO);
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(entry.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    int action = actions.get(which);
                    if (action == ACTION_PIN) {
                        prefs.setPinned(entry.key, desiredPinned);
                        if (onChanged != null) onChanged.onChanged();
                    } else if (action == ACTION_HIDE) {
                        prefs.hide(entry.key);
                        if (onChanged != null) onChanged.onChanged();
                    } else if (action == ACTION_UNHIDE) {
                        prefs.unhide(entry.key);
                        if (onChanged != null) onChanged.onChanged();
                    } else if (action == ACTION_APP_INFO) {
                        Ui.openAppInfo(activity, entry);
                    }
                })
                .create();
        if (activity.isFinishing() || activity.isDestroyed()) return null;
        dialog.show();
        return dialog;
    }
}
