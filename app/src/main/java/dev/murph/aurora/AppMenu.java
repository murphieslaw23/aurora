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

    static AlertDialog show(Activity activity, AppEntry entry, AppPrefs prefs,
                            boolean hiddenMode, OnChanged onChanged) {
        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        if (hiddenMode) {
            labels.add(activity.getString(R.string.unhide_app));
            actions.add(ACTION_UNHIDE);
        } else {
            boolean pinned = prefs.isPinned(entry.key);
            labels.add(activity.getString(pinned ? R.string.unpin_app : R.string.pin_app));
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
                    int action = actions.get(which);
                    if (action == ACTION_PIN) {
                        prefs.togglePinned(entry.key);
                        onChanged.onChanged();
                    } else if (action == ACTION_HIDE) {
                        prefs.hide(entry.key);
                        onChanged.onChanged();
                    } else if (action == ACTION_UNHIDE) {
                        prefs.unhide(entry.key);
                        onChanged.onChanged();
                    } else if (action == ACTION_APP_INFO) {
                        Ui.openAppInfo(activity, entry);
                    }
                })
                .create();
        dialog.show();
        return dialog;
    }
}
