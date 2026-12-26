package dev.murph.aurora;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ranks the home row: pinned apps first in pin order, then the rest by launch
 * count, then label. Counts are kept locally by Aurora, so no usage-access
 * permission is needed.
 *
 * <p>Guards: duplicate app keys appear once (first entry wins), negative
 * counts count as zero, and pins/counts stored under a legacy key (see
 * {@link AppEntry#legacyKey}) still apply.
 */
public final class TopApps {
    private TopApps() {}

    public static List<AppEntry> rank(List<AppEntry> apps, List<String> pinnedKeys,
                                      Map<String, Integer> launchCounts, int limit) {
        if (apps == null || apps.isEmpty() || limit <= 0) return new ArrayList<>();
        final Map<String, Integer> counts = launchCounts == null ? Collections.emptyMap() : launchCounts;
        final Map<String, Integer> pinOrder = new HashMap<>();
        if (pinnedKeys != null) {
            for (int i = 0; i < pinnedKeys.size(); i++) {
                String key = pinnedKeys.get(i);
                if (key != null && !pinOrder.containsKey(key)) pinOrder.put(key, i);
            }
        }
        final List<AppEntry> unique = new ArrayList<>();
        final Map<String, Integer> index = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (AppEntry app : apps) {
            if (app == null || !seen.add(app.key)) continue;
            index.put(app.key, unique.size());
            unique.add(app);
        }

        Collections.sort(unique, (a, b) -> {
            int pa = pinPosition(pinOrder, a);
            int pb = pinPosition(pinOrder, b);
            if (pa != pb) return Integer.compare(pa, pb);
            int ca = count(counts, a);
            int cb = count(counts, b);
            if (ca != cb) return Integer.compare(cb, ca);
            int c = a.label.compareToIgnoreCase(b.label);
            if (c != 0) return c;
            c = a.key.compareTo(b.key);
            if (c != 0) return c;
            return Integer.compare(indexOf(index, a.key), indexOf(index, b.key));
        });
        int max = Math.min(limit, unique.size());
        return new ArrayList<>(unique.subList(0, max));
    }

    private static int pinPosition(Map<String, Integer> pinOrder, AppEntry app) {
        Integer canonical = pinOrder.get(app.key);
        Integer legacy = app.legacyKey.equals(app.key) ? null : pinOrder.get(app.legacyKey);
        if (canonical == null) return legacy == null ? Integer.MAX_VALUE : legacy;
        return legacy == null ? canonical : Math.min(canonical, legacy);
    }

    private static int count(Map<String, Integer> counts, AppEntry app) {
        long total = positive(counts.get(app.key));
        if (!app.legacyKey.equals(app.key)) total += positive(counts.get(app.legacyKey));
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private static int positive(Integer n) {
        return n == null || n < 0 ? 0 : n;
    }

    private static int indexOf(Map<String, Integer> index, String key) {
        Integer i = index.get(key);
        return i == null ? Integer.MAX_VALUE : i;
    }
}
