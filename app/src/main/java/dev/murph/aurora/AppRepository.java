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
import java.util.concurrent.RejectedExecutionException;

/**
 * Loads launchable Fire TV apps off the UI thread. No permissions required.
 *
 * <p>Loader semantics: repeated loads while a scan is in flight are
 * coalesced into a single rerun instead of queueing unbounded scans;
 * load() after close() reports through the error callback instead of
 * throwing RejectedExecutionException; scan failures are delivered to the
 * error callback on the main thread; nothing is delivered after close().
 */
public final class AppRepository {
    public interface Callback {
        void onApps(List<AppEntry> apps);
    }

    public interface ErrorCallback {
        void onError(Exception error);
    }

    private static final class Pending {
        final Callback callback;
        final ErrorCallback errorCallback;

        Pending(Callback callback, ErrorCallback errorCallback) {
            this.callback = callback;
            this.errorCallback = errorCallback;
        }
    }

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LoadCoordinator<Pending> coordinator = new LoadCoordinator<>();

    public AppRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public void load(Callback callback) {
        load(callback, null);
    }

    public void load(Callback callback, ErrorCallback errorCallback) {
        if (callback == null) return;
        int token = coordinator.beginNext(new Pending(callback, errorCallback));
        if (token < 0) {
            postError(errorCallback,
                    new IllegalStateException("AppRepository is closed"), true);
            return;
        }
        if (token == 0) return; // coalesced into the rerun after the in-flight scan
        startScan(token);
    }

    public void close() {
        coordinator.close();
        executor.shutdownNow();
    }

    private void startScan(final int token) {
        try {
            executor.execute(() -> runScan(token));
        } catch (RejectedExecutionException e) {
            // Executor shut down concurrently with close().
            List<Pending> waiters = coordinator.complete(token).callbacks;
            for (Pending waiter : waiters) postError(waiter.errorCallback, e, false);
        }
    }

    private void runScan(int token) {
        int currentToken = token;
        while (true) {
            List<AppEntry> apps = null;
            Exception failure = null;
            try {
                apps = query();
                if (apps == null) apps = Collections.emptyList();
            } catch (Exception e) {
                failure = e;
            }
            LoadCoordinator.Result<Pending> result = coordinator.complete(currentToken);
            if (result.callbacks.isEmpty()) return; // closed mid-scan
            final List<AppEntry> deliverApps = apps;
            final Exception deliverFailure = failure;
            main.post(() -> {
                if (coordinator.isClosed()) return;
                for (Pending waiter : result.callbacks) {
                    if (deliverFailure == null) {
                        waiter.callback.onApps(deliverApps);
                    } else if (waiter.errorCallback != null) {
                        waiter.errorCallback.onError(deliverFailure);
                    }
                }
            });
            if (result.rerunToken == 0) return;
            currentToken = result.rerunToken;
        }
    }

    private void postError(ErrorCallback errorCallback, Exception error, boolean evenIfClosed) {
        if (errorCallback == null) return;
        main.post(() -> {
            if (evenIfClosed || !coordinator.isClosed()) errorCallback.onError(error);
        });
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
