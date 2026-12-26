package dev.murph.aurora;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Loads launchable Fire TV apps off the UI thread. No permissions required. */
public final class AppRepository {
    public interface Callback {
        void onApps(List<AppEntry> apps);

        /**
         * The scan failed (e.g. PackageManager threw). Default no-op so
         * existing lambda callers keep working; UI callers override it to
         * show a retry state instead of waiting forever.
         */
        default void onError() {}
    }

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger generation = new AtomicInteger();

    public AppRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public void load(Callback callback) {
        final int gen = generation.incrementAndGet();
        executor.execute(() -> {
            final List<AppEntry> apps;
            try {
                apps = query();
            } catch (Exception e) {
                main.post(() -> {
                    if (gen == generation.get()) callback.onError();
                });
                return;
            }
            main.post(() -> {
                if (gen == generation.get()) callback.onApps(apps);
            });
        });
    }

    public void close() {
        generation.incrementAndGet();
        executor.shutdownNow();
    }

    private List<AppEntry> query() {
        PackageManager pm = context.getPackageManager();
        Map<String, AppEntry> byKey = new LinkedHashMap<>();
        String self = context.getPackageName();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        collect(pm, pm.queryIntentActivities(leanback, 0), Intent.CATEGORY_LEANBACK_LAUNCHER, self, byKey);
        collect(pm, pm.queryIntentActivities(launcher, 0), Intent.CATEGORY_LAUNCHER, self, byKey);
        List<AppEntry> apps = new ArrayList<>(byKey.values());
        final Collator collator = Collator.getInstance(Locale.getDefault());
        Collections.sort(apps, (a, b) -> {
            int c = collator.compare(a.label, b.label);
            return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
        });
        return apps;
    }

    private static void collect(PackageManager pm, List<ResolveInfo> infos, String category,
                                String self, Map<String, AppEntry> out) {
        if (infos == null) return;
        for (ResolveInfo ri : infos) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || ai.packageName == null || ai.name == null) continue;
            if (self.equals(ai.packageName) || !ai.enabled) continue;
            String label;
            try {
                CharSequence cs = ai.loadLabel(pm);
                label = cs == null ? ai.name : cs.toString();
            } catch (Exception e) {
                label = ai.name;
            }
            Drawable icon = null;
            try {
                icon = ai.loadIcon(pm);
            } catch (Exception ignored) {
            }
            if (icon == null) {
                try {
                    icon = pm.getDefaultActivityIcon();
                } catch (Exception ignored) {
                }
            }
            String key = AppEntry.flattenShort(ai.packageName, ai.name);
            if (!out.containsKey(key)) {
                out.put(key, new AppEntry(ai.packageName, ai.name, category, label, icon));
            }
        }
    }
}
