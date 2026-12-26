package dev.murph.aurora;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Loads launchable Fire TV apps off the UI thread. No permissions required. */
public final class AppRepository {
    public interface Callback {
        void onApps(List<AppEntry> apps);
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
            final List<AppEntry> apps = query();
            main.post(() -> {
                if (gen == generation.get()) callback.onApps(apps);
            });
        });
    }

    public void close() {
        generation.incrementAndGet();
        executor.shutdownNow();
    }

    /** A launchable component before its (expensive) label and icon are loaded. */
    private static final class Candidate {
        final ActivityInfo info;
        final String category;
        final String key;

        Candidate(ActivityInfo info, String category) {
            this.info = info;
            this.category = category;
            this.key = AppEntry.flattenShort(info.packageName, info.name);
        }
    }

    private List<AppEntry> query() {
        PackageManager pm = context.getPackageManager();
        String self = context.getPackageName();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        // Phase 1: collect lightweight candidates, leanback first so its
        // category wins for components found by both queries.
        List<Candidate> candidates = new ArrayList<>();
        collect(pm.queryIntentActivities(leanback, 0), Intent.CATEGORY_LEANBACK_LAUNCHER, self, candidates);
        collect(pm.queryIntentActivities(launcher, 0), Intent.CATEGORY_LAUNCHER, self, candidates);
        // Phase 2: drop exact duplicates before loading any label or icon, so
        // a component found twice is only ever loaded once. Distinct
        // activities of one package are kept as separate tiles.
        List<String> keys = new ArrayList<>(candidates.size());
        for (Candidate candidate : candidates) keys.add(candidate.key);
        int iconTargetPx = AppListBuilder.iconTargetPx(
                context.getResources().getDisplayMetrics().density);
        List<AppEntry> apps = new ArrayList<>();
        for (int index : AppListBuilder.dedupeIndices(keys)) {
            Candidate candidate = candidates.get(index);
            apps.add(loadEntry(pm, candidate, iconTargetPx));
        }
        // Collections.sort, not List.sort: the latter is API 24+, minSdk is 23.
        Collections.sort(apps,
                AppListBuilder.comparator(Collator.getInstance(Locale.getDefault())));
        return apps;
    }

    private static void collect(List<ResolveInfo> infos, String category,
                                String self, List<Candidate> out) {
        if (infos == null) return;
        for (ResolveInfo ri : infos) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || ai.packageName == null || ai.name == null) continue;
            if (self.equals(ai.packageName)) continue;
            // applicationInfo is normally populated; if it is missing, do not
            // hide the app on absent data — the activity flags still apply.
            boolean applicationEnabled =
                    ai.applicationInfo == null || ai.applicationInfo.enabled;
            if (!AppListBuilder.isEligible(ai.enabled, applicationEnabled, ai.exported)) {
                continue;
            }
            out.add(new Candidate(ai, category));
        }
    }

    private AppEntry loadEntry(PackageManager pm, Candidate candidate, int iconTargetPx) {
        ActivityInfo ai = candidate.info;
        String label;
        try {
            CharSequence cs = ai.loadLabel(pm);
            label = cs == null ? null : cs.toString().trim();
        } catch (Exception e) {
            label = null;
        }
        if (label == null || label.isEmpty()) label = ai.name;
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
        return new AppEntry(ai.packageName, ai.name, candidate.category, label,
                downscaleIcon(icon, iconTargetPx));
    }

    /**
     * Renders an oversized icon (e.g. a 320px banner-style drawable) down to
     * tile size once, instead of keeping the full-size bitmap per tile.
     * Icons already at or below tile size, and icons without an intrinsic
     * size, are returned unchanged; any failure falls back to the original.
     */
    private Drawable downscaleIcon(Drawable icon, int targetPx) {
        if (icon == null) return null;
        int width = icon.getIntrinsicWidth();
        int height = icon.getIntrinsicHeight();
        if (!AppListBuilder.needsDownscale(width, height, targetPx)) return icon;
        try {
            int[] size = AppListBuilder.scaledSize(width, height, targetPx);
            Bitmap bitmap = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            // Mutate so setting bounds cannot disturb a drawable shared with
            // other tiles (notably the default activity icon).
            Drawable copy = icon.mutate();
            copy.setBounds(0, 0, size[0], size[1]);
            copy.draw(canvas);
            return new BitmapDrawable(context.getResources(), bitmap);
        } catch (Exception | OutOfMemoryError e) {
            return icon;
        }
    }
}
