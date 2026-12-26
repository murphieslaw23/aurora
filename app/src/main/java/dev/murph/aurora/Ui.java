package dev.murph.aurora;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import java.util.Locale;

final class Ui {
    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    @SuppressWarnings("deprecation")
    static void hideSystemBars(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    /** Records the launch for the "Most used" row, then starts the app. */
    static void launchApp(Context context, AppPrefs prefs, AppEntry entry) {
        if (context == null || entry == null) return;
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(entry.category.isEmpty() ? Intent.CATEGORY_LAUNCHER : entry.category);
        intent.setComponent(entry.component());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            context.startActivity(intent);
            // Only count launches that actually started.
            if (prefs != null) prefs.incrementLaunch(entry);
        } catch (Exception e) {
            Toast.makeText(context, context.getString(R.string.could_not_open, entry.label), Toast.LENGTH_SHORT).show();
        }
    }

    /** Callers hide the app-info item when no activity resolves this intent. */
    static boolean canOpenAppInfo(Context context) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.getPackageName(), null));
        return intent.resolveActivity(context.getPackageManager()) != null;
    }

    static void openAppInfo(Context context, AppEntry entry) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", entry.packageName, null));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(context, R.string.app_info_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    /** Opens Fire TV Settings, like Aurora v1 does, with a standard fallback. */
    static void openFireTvSettings(Context context) {
        Intent explicit = new Intent(Intent.ACTION_MAIN);
        explicit.setComponent(new ComponentName("com.amazon.tv.settings.v2",
                "com.amazon.tv.settings.v2.tv.device.DeviceActivity"));
        if (explicit.resolveActivity(context.getPackageManager()) != null) {
            try {
                explicit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(explicit);
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(context, R.string.settings_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * On Fire OS, open Display & Sounds directly (Fire TV has no Android dream
     * picker; its DREAM_SETTINGS intent is answered by a third-party helper).
     * On other devices, open the standard dream picker where Aurora Screensaver
     * is listed. Fall back to the other intent if the first one fails.
     */
    static void openScreensaverSettings(Context context) {
        boolean fireOs = Build.MANUFACTURER != null
                && Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("amazon");
        Intent first = new Intent(fireOs ? Settings.ACTION_DISPLAY_SETTINGS : Settings.ACTION_DREAM_SETTINGS);
        Intent second = new Intent(fireOs ? Settings.ACTION_DREAM_SETTINGS : Settings.ACTION_DISPLAY_SETTINGS);
        if (tryStart(context, first)) return;
        if (tryStart(context, second)) return;
        Toast.makeText(context, R.string.screensaver_settings_unavailable, Toast.LENGTH_SHORT).show();
    }

    private static boolean tryStart(Context context, Intent intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
