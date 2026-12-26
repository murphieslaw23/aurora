package dev.murph.aurora;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Persists pins and hidden apps in the same format as Aurora v1:
 * SharedPreferences file "aurora", keys "pinned" and "hidden", JSON string arrays.
 */
public final class AppPrefs {
    public static final String PREFS = "aurora";
    public static final String KEY_PINNED = "pinned";
    public static final String KEY_HIDDEN = "hidden";
    public static final String KEY_LAUNCH_COUNTS = "launch_counts";

    private final SharedPreferences prefs;

    public AppPrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<String> pinned() {
        return readList(KEY_PINNED);
    }

    public List<String> hidden() {
        return readList(KEY_HIDDEN);
    }

    public boolean isPinned(String key) {
        return pinned().contains(key);
    }

    /** Returns true if the app is now pinned. */
    public boolean togglePinned(String key) {
        return setPinned(key, !isPinned(key));
    }

    /**
     * Explicitly pins or unpins. Callers that captured the desired state
     * (e.g. a menu label) use this instead of toggling, so a state change
     * between showing the menu and tapping it cannot invert the result.
     */
    public boolean setPinned(String key, boolean pinned) {
        List<String> list = pinned();
        boolean changed = pinned ? !list.contains(key) : list.contains(key);
        if (pinned && changed) list.add(key);
        if (!pinned) list.remove(key);
        if (changed) writeList(KEY_PINNED, list);
        return pinned;
    }

    public void hide(String key) {
        List<String> list = hidden();
        if (!list.contains(key)) {
            list.add(key);
            writeList(KEY_HIDDEN, list);
        }
    }

    public void unhide(String key) {
        List<String> list = hidden();
        if (list.remove(key)) writeList(KEY_HIDDEN, list);
    }

    public void clearHidden() {
        writeList(KEY_HIDDEN, new ArrayList<>());
    }

    /** Local launch counts per app key; used for the home "Most used" row. */
    public Map<String, Integer> launchCounts() {
        Map<String, Integer> out = new HashMap<>();
        String raw = prefs.getString(KEY_LAUNCH_COUNTS, null);
        if (raw == null) return out;
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> it = obj.keys();
            while (it.hasNext()) {
                String key = it.next();
                int value = obj.optInt(key, 0);
                if (value > 0) out.put(key, value);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void incrementLaunch(String key) {
        if (key == null) return;
        Map<String, Integer> counts = launchCounts();
        Integer old = counts.get(key);
        counts.put(key, (old == null ? 0 : old) + 1);
        JSONObject obj = new JSONObject();
        try {
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                obj.put(entry.getKey(), entry.getValue());
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_LAUNCH_COUNTS, obj.toString()).apply();
    }

    private List<String> readList(String key) {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString(key, "[]");
        if (raw == null) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, null);
                if (s != null && !s.isEmpty() && !out.contains(s)) out.add(s);
            }
        } catch (Exception ignored) {
            // Keep whatever could be read; a broken value behaves as an empty list.
        }
        return out;
    }

    private void writeList(String key, List<String> values) {
        JSONArray arr = new JSONArray();
        for (String v : values) arr.put(v);
        prefs.edit().putString(key, arr.toString()).apply();
    }
}
