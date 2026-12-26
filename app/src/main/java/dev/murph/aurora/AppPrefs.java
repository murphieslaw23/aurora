package dev.murph.aurora;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Persists pins and hidden apps in the same format as Aurora v1:
 * SharedPreferences file "aurora", keys "pinned" and "hidden", JSON string arrays.
 *
 * <p>Hardening: a corrupt or wrong-typed stored value is never silently
 * overwritten — before a write replaces it, the raw value is quarantined
 * under {@code <key>_corrupt_backup} in the same edit. Reads salvage what
 * they can and never throw on a wrong-typed value. All read-modify-write
 * cycles run under one process-wide lock, because each activity creates its
 * own AppPrefs instance over the same file. Writes keep using apply().
 */
public final class AppPrefs {
    public static final String PREFS = "aurora";
    public static final String KEY_PINNED = "pinned";
    public static final String KEY_HIDDEN = "hidden";
    public static final String KEY_LAUNCH_COUNTS = "launch_counts";

    private static final Object LOCK = new Object();
    private static final int MAX_QUARANTINE_LENGTH = 64 * 1024;

    private final SharedPreferences prefs;

    public AppPrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Visible for tests. */
    AppPrefs(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    static String quarantineKey(String key) {
        return key + "_corrupt_backup";
    }

    public List<String> pinned() {
        synchronized (LOCK) {
            return readListLocked(KEY_PINNED).values;
        }
    }

    public List<String> hidden() {
        synchronized (LOCK) {
            return readListLocked(KEY_HIDDEN).values;
        }
    }

    public boolean isPinned(String key) {
        if (key == null) return false;
        return pinned().contains(key);
    }

    /** True if the app is pinned under its canonical or legacy key. */
    public boolean isPinned(AppEntry app) {
        return app != null && app.matchesAny(pinned());
    }

    /** Returns true if the app is now pinned. */
    public boolean togglePinned(String key) {
        if (key == null || key.isEmpty()) return false;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_PINNED);
            List<String> list = new ArrayList<>(current.values);
            boolean nowPinned = !list.remove(key);
            if (nowPinned) list.add(key);
            writeListLocked(KEY_PINNED, list, current);
            return nowPinned;
        }
    }

    /**
     * Toggles pin state for an app, matching a legacy stored key and
     * migrating it to the canonical key. Returns true if now pinned.
     */
    public boolean togglePinned(AppEntry app) {
        if (app == null) return false;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_PINNED);
            List<String> list = new ArrayList<>(current.values);
            boolean wasPinned = app.matchesAny(list);
            list.remove(app.key);
            list.remove(app.legacyKey);
            if (!wasPinned) list.add(app.key);
            writeListLocked(KEY_PINNED, list, current);
            return !wasPinned;
        }
    }

    public void hide(String key) {
        if (key == null || key.isEmpty()) return;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_HIDDEN);
            if (!current.values.contains(key)) {
                List<String> list = new ArrayList<>(current.values);
                list.add(key);
                writeListLocked(KEY_HIDDEN, list, current);
            }
        }
    }

    /** Hides an app under its canonical key, dropping any legacy key. */
    public void hide(AppEntry app) {
        if (app == null) return;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_HIDDEN);
            List<String> list = new ArrayList<>(current.values);
            boolean changed = list.remove(app.legacyKey);
            if (!list.contains(app.key)) {
                list.add(app.key);
                changed = true;
            }
            if (changed) writeListLocked(KEY_HIDDEN, list, current);
        }
    }

    public void unhide(String key) {
        if (key == null) return;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_HIDDEN);
            List<String> list = new ArrayList<>(current.values);
            if (list.remove(key)) writeListLocked(KEY_HIDDEN, list, current);
        }
    }

    /** Unhides an app stored under either its canonical or legacy key. */
    public void unhide(AppEntry app) {
        if (app == null) return;
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_HIDDEN);
            List<String> list = new ArrayList<>(current.values);
            boolean changed = list.remove(app.key);
            changed |= list.remove(app.legacyKey);
            if (changed) writeListLocked(KEY_HIDDEN, list, current);
        }
    }

    public void clearHidden() {
        synchronized (LOCK) {
            PrefsCodec.ListResult current = readListLocked(KEY_HIDDEN);
            writeListLocked(KEY_HIDDEN, new ArrayList<>(), current);
        }
    }

    /** Local launch counts per app key; used for the home "Most used" row. */
    public Map<String, Integer> launchCounts() {
        synchronized (LOCK) {
            return new HashMap<>(readCountsLocked().values);
        }
    }

    public void incrementLaunch(String key) {
        if (key == null || key.isEmpty()) return;
        synchronized (LOCK) {
            PrefsCodec.CountsResult current = readCountsLocked();
            Map<String, Integer> counts = new HashMap<>(current.values);
            counts.put(key, nextCount(counts.get(key)));
            writeCountsLocked(counts, current);
        }
    }

    /**
     * Increments an app's launch count, folding any count stored under its
     * legacy key into the canonical key.
     */
    public void incrementLaunch(AppEntry app) {
        if (app == null) return;
        synchronized (LOCK) {
            PrefsCodec.CountsResult current = readCountsLocked();
            Map<String, Integer> counts = new HashMap<>(current.values);
            long total = valueOrZero(counts.get(app.key));
            if (!app.legacyKey.equals(app.key)) {
                total += valueOrZero(counts.remove(app.legacyKey));
            }
            counts.put(app.key, (int) Math.min(Integer.MAX_VALUE, total + 1));
            writeCountsLocked(counts, current);
        }
    }

    private static int valueOrZero(Integer value) {
        return value == null || value < 0 ? 0 : value;
    }

    private static int nextCount(Integer old) {
        int value = valueOrZero(old);
        return value >= Integer.MAX_VALUE ? Integer.MAX_VALUE : value + 1;
    }

    // -- storage helpers; callers hold LOCK --

    /** Raw stored value plus whether it is corrupt / wrong-typed. */
    private static final class RawValue {
        final String raw;       // null when absent or wrong-typed
        final boolean corrupt;
        final String quarantine; // value to back up before overwriting, if corrupt

        RawValue(String raw, boolean corrupt, String quarantine) {
            this.raw = raw;
            this.corrupt = corrupt;
            this.quarantine = quarantine;
        }
    }

    private RawValue readRawLocked(String key) {
        Object value;
        try {
            value = prefs.getAll().get(key);
        } catch (Exception e) {
            return new RawValue(null, true, null);
        }
        if (value == null) return new RawValue(null, false, null);
        if (value instanceof String) return new RawValue((String) value, false, null);
        // Wrong-typed value (e.g. an int where a JSON string belongs):
        // getString would throw ClassCastException. Treat as corrupt and
        // quarantine a description of it before any overwrite.
        String description = value.getClass().getSimpleName() + ":" + value;
        return new RawValue(null, true, description);
    }

    private PrefsCodec.ListResult readListLocked(String key) {
        RawValue raw = readRawLocked(key);
        if (raw.corrupt) {
            return new PrefsCodec.ListResult(new ArrayList<>(), true);
        }
        return PrefsCodec.parseList(raw.raw);
    }

    private PrefsCodec.CountsResult readCountsLocked() {
        RawValue raw = readRawLocked(KEY_LAUNCH_COUNTS);
        if (raw.corrupt) {
            return new PrefsCodec.CountsResult(new HashMap<>(), true);
        }
        return PrefsCodec.parseCounts(raw.raw);
    }

    private void writeListLocked(String key, List<String> values,
                                 PrefsCodec.ListResult previous) {
        SharedPreferences.Editor editor = prefs.edit();
        if (previous.corrupt) quarantineLocked(editor, key);
        editor.putString(key, PrefsCodec.encodeList(values));
        editor.apply();
    }

    private void writeCountsLocked(Map<String, Integer> counts,
                                   PrefsCodec.CountsResult previous) {
        SharedPreferences.Editor editor = prefs.edit();
        if (previous.corrupt) quarantineLocked(editor, KEY_LAUNCH_COUNTS);
        editor.putString(KEY_LAUNCH_COUNTS, PrefsCodec.encodeCounts(counts));
        editor.apply();
    }

    /**
     * Backs up the current (corrupt) raw value under the quarantine key in
     * the same edit that overwrites it. An existing different backup is not
     * clobbered; a timestamped key is used instead.
     */
    private void quarantineLocked(SharedPreferences.Editor editor, String key) {
        RawValue raw = readRawLocked(key);
        String backup = raw.quarantine != null ? raw.quarantine : raw.raw;
        if (backup == null) return;
        if (backup.length() > MAX_QUARANTINE_LENGTH) {
            backup = backup.substring(0, MAX_QUARANTINE_LENGTH) + "...[truncated]";
        }
        String backupKey = quarantineKey(key);
        Object existing;
        try {
            existing = prefs.getAll().get(backupKey);
        } catch (Exception e) {
            existing = null;
        }
        if (existing != null && !backup.equals(existing)) {
            backupKey = backupKey + "_" + System.currentTimeMillis();
        }
        editor.putString(backupKey, backup);
    }
}
