package dev.murph.aurora;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TopAppsTest {
    private static AppEntry app(String pkg, String label) {
        return new AppEntry(pkg, pkg + ".Main", "android.intent.category.LAUNCHER", label, null);
    }

    private static List<String> labels(List<AppEntry> apps) {
        List<String> out = new ArrayList<>();
        for (AppEntry app : apps) out.add(app.label);
        return out;
    }

    @Test
    public void mostLaunchedComesFirstAndResultIsLimitedToFive() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry b = app("b.app", "Beta");
        AppEntry c = app("c.app", "Gamma");
        AppEntry d = app("d.app", "Delta");
        AppEntry e = app("e.app", "Epsilon");
        AppEntry f = app("f.app", "Zeta");
        List<AppEntry> apps = Arrays.asList(a, b, c, d, e, f);
        Map<String, Integer> counts = new HashMap<>();
        counts.put(f.key, 3);
        counts.put(a.key, 9);
        counts.put(c.key, 5);
        counts.put(b.key, 1);
        counts.put(d.key, 7);
        counts.put(e.key, 2);
        assertEquals(Arrays.asList("Alpha", "Delta", "Gamma", "Zeta", "Epsilon"),
                labels(TopApps.rank(apps, Collections.emptyList(), counts, 5)));
    }

    @Test
    public void pinnedAppsComeFirstInPinOrderEvenWithFewerLaunches() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry b = app("b.app", "Beta");
        AppEntry c = app("c.app", "Gamma");
        AppEntry d = app("d.app", "Delta");
        List<AppEntry> apps = Arrays.asList(a, b, c, d);
        Map<String, Integer> counts = new HashMap<>();
        counts.put(a.key, 20);
        counts.put(c.key, 10);
        counts.put(d.key, 1);
        // Delta and Beta are pinned; their counts do not matter for the first slots.
        List<AppEntry> top = TopApps.rank(apps, Arrays.asList(d.key, b.key), counts, 5);
        assertEquals(Arrays.asList("Delta", "Beta", "Alpha", "Gamma"), labels(top));
    }

    @Test
    public void pinnedAppsFillSlotsBeforeUsage() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry b = app("b.app", "Beta");
        AppEntry c = app("c.app", "Gamma");
        List<AppEntry> apps = Arrays.asList(a, b, c);
        Map<String, Integer> counts = new HashMap<>();
        counts.put(c.key, 8);
        counts.put(b.key, 4);
        counts.put(a.key, 2);
        assertEquals(Arrays.asList("Beta", "Gamma", "Alpha"),
                labels(TopApps.rank(apps, Arrays.asList(b.key), counts, 3)));
        assertEquals(Arrays.asList("Beta", "Gamma"),
                labels(TopApps.rank(apps, Arrays.asList(b.key), counts, 2)));
    }

    @Test
    public void withoutUsagePinnedOrderWinsThenLabel() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry b = app("b.app", "Beta");
        AppEntry c = app("c.app", "Gamma");
        List<AppEntry> apps = Arrays.asList(c, b, a);
        List<String> pinned = Arrays.asList(c.key, a.key);
        assertEquals(Arrays.asList("Gamma", "Alpha", "Beta"),
                labels(TopApps.rank(apps, pinned, Collections.emptyMap(), 5)));
    }

    @Test
    public void handlesEmptyAndZeroLimit() {
        assertEquals(0, TopApps.rank(Collections.emptyList(), null, null, 5).size());
        AppEntry a = app("a.app", "Alpha");
        assertEquals(0, TopApps.rank(Arrays.asList(a), null, null, 0).size());
    }

    @Test
    public void duplicateKeysAppearOnceFirstWins() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry dup = app("a.app", "Alpha Clone");
        AppEntry b = app("b.app", "Beta");
        java.util.List<AppEntry> top = TopApps.rank(
                Arrays.asList(a, dup, b), null, Collections.emptyMap(), 5);
        assertEquals(Arrays.asList("Alpha", "Beta"), labels(top));
    }

    @Test
    public void negativeCountsAreTreatedAsZero() {
        AppEntry a = app("a.app", "Alpha");
        AppEntry b = app("b.app", "Beta");
        AppEntry c = app("c.app", "Gamma");
        Map<String, Integer> counts = new HashMap<>();
        counts.put(a.key, -100);
        counts.put(c.key, 1);
        // Alpha (negative -> 0) ties with Beta (0) and wins on label,
        // instead of sinking below every zero-count app.
        assertEquals(Arrays.asList("Gamma", "Alpha", "Beta"),
                labels(TopApps.rank(Arrays.asList(b, a, c), null, counts, 5)));
    }

    @Test
    public void legacyPinnedAndCountKeysStillApply() {
        AppEntry legacy = new AppEntry("com.foo", "com.foobar.Main",
                "android.intent.category.LAUNCHER", "FooBar", null);
        AppEntry other = app("b.app", "Beta");
        Map<String, Integer> counts = new HashMap<>();
        counts.put(legacy.legacyKey, 4);
        counts.put(legacy.key, 3);
        counts.put(other.key, 6);
        // Legacy + canonical counts sum (7 > 6).
        assertEquals(Arrays.asList("FooBar", "Beta"),
                labels(TopApps.rank(Arrays.asList(other, legacy), null, counts, 5)));
        // A legacy pin still pins.
        assertEquals(Arrays.asList("FooBar", "Beta"),
                labels(TopApps.rank(Arrays.asList(other, legacy),
                        Arrays.asList(legacy.legacyKey), Collections.emptyMap(), 5)));
    }
}
