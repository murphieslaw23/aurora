package dev.murph.aurora;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranks the home row: pinned apps first in pin order, then the rest by launch
 * count, then label. Counts are kept locally by Aurora, so no usage-access
 * permission is needed.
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
                if (!pinOrder.containsKey(pinnedKeys.get(i))) pinOrder.put(pinnedKeys.get(i), i);
            }
        }
        final Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < apps.size(); i++) index.put(apps.get(i).key, i);

        List<AppEntry> sorted = new ArrayList<>(apps);
        Collections.sort(sorted, (a, b) -> {
            int pa = pinOrder.containsKey(a.key) ? pinOrder.get(a.key) : Integer.MAX_VALUE;
            int pb = pinOrder.containsKey(b.key) ? pinOrder.get(b.key) : Integer.MAX_VALUE;
            if (pa != pb) return Integer.compare(pa, pb);
            int ca = count(counts, a.key);
            int cb = count(counts, b.key);
            if (ca != cb) return Integer.compare(cb, ca);
            int c = a.label.compareToIgnoreCase(b.label);
            if (c != 0) return c;
            return Integer.compare(indexOf(index, a.key), indexOf(index, b.key));
        });
        int max = Math.min(limit, sorted.size());
        return new ArrayList<>(sorted.subList(0, max));
    }

    private static int count(Map<String, Integer> counts, String key) {
        Integer n = counts.get(key);
        return n == null ? 0 : n;
    }

    private static int indexOf(Map<String, Integer> index, String key) {
        Integer i = index.get(key);
        return i == null ? Integer.MAX_VALUE : i;
    }
}
