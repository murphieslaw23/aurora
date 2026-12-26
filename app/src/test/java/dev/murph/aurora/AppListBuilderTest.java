package dev.murph.aurora;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AppListBuilderTest {
    private static AppEntry entry(String pkg, String cls, String label) {
        return new AppEntry(pkg, cls, "android.intent.category.LAUNCHER", label, null);
    }

    @Test
    public void eligibilityRequiresEnabledActivityAppAndExported() {
        assertTrue(AppListBuilder.isEligible(true, true, true));
        assertFalse(AppListBuilder.isEligible(false, true, true));  // activity disabled
        assertFalse(AppListBuilder.isEligible(true, false, true));  // app disabled
        assertFalse(AppListBuilder.isEligible(true, true, false));  // not exported
    }

    @Test
    public void dedupeKeepsFirstOccurrenceOnly() {
        // Leanback results are collected before launcher results, so the first
        // occurrence of a component is the one whose category must win.
        List<String> keys = Arrays.asList(
                "com.a/.Main", "com.b/.Main", "com.a/.Main", "com.a/.Other", "com.b/.Main");
        assertEquals(Arrays.asList(0, 1, 3), AppListBuilder.dedupeIndices(keys));
        assertEquals(Arrays.asList(0), AppListBuilder.dedupeIndices(
                Arrays.asList("com.a/.Main", "com.a/.Main")));
        assertTrue(AppListBuilder.dedupeIndices(new ArrayList<>()).isEmpty());
    }

    @Test
    public void dedupeKeepsDistinctActivitiesOfSamePackage() {
        // Multi-activity packages keep separate tiles (product decision);
        // only exact component duplicates are removed.
        List<String> keys = Arrays.asList("com.a/.Main", "com.a/.Tv", "com.a/.Main");
        assertEquals(Arrays.asList(0, 1), AppListBuilder.dedupeIndices(keys));
    }

    @Test
    public void sortIsStableForEqualLabels() {
        List<AppEntry> apps = new ArrayList<>(Arrays.asList(
                entry("com.zeta", "com.zeta.Main", "Player"),
                entry("com.alpha", "com.alpha.Main", "Player"),
                entry("com.alpha", "com.alpha.Tv", "Player"),
                entry("com.mid", "com.mid.Main", "Player"),
                entry("com.beta", "com.beta.Main", "Browser")));
        apps.sort(AppListBuilder.comparator(Collator.getInstance(Locale.US)));
        assertEquals("Browser", apps.get(0).label);
        // Equal labels fall back to package, then activity: total order,
        // independent of the order PackageManager returned them in.
        assertEquals("com.alpha", apps.get(1).packageName);
        assertEquals("com.alpha.Main", apps.get(1).activityName);
        assertEquals("com.alpha.Tv", apps.get(2).activityName);
        assertEquals("com.mid", apps.get(3).packageName);
        assertEquals("com.zeta", apps.get(4).packageName);
    }

    @Test
    public void sortOrderDoesNotDependOnInputOrder() {
        List<AppEntry> a = new ArrayList<>(Arrays.asList(
                entry("com.zeta", "com.zeta.Main", "Player"),
                entry("com.alpha", "com.alpha.Main", "Player")));
        List<AppEntry> b = new ArrayList<>(Arrays.asList(
                entry("com.alpha", "com.alpha.Main", "Player"),
                entry("com.zeta", "com.zeta.Main", "Player")));
        a.sort(AppListBuilder.comparator(Collator.getInstance(Locale.US)));
        b.sort(AppListBuilder.comparator(Collator.getInstance(Locale.US)));
        assertEquals(a.get(0).key, b.get(0).key);
        assertEquals(a.get(1).key, b.get(1).key);
        assertEquals("com.alpha", a.get(0).packageName);
    }

    @Test
    public void iconTargetMatchesTileSize() {
        assertEquals(42, AppListBuilder.iconTargetPx(1.0f));
        assertEquals(84, AppListBuilder.iconTargetPx(2.0f));   // typical 1080p TV
        assertEquals(126, AppListBuilder.iconTargetPx(3.0f));
        assertEquals(42, AppListBuilder.iconTargetPx(0f));     // unknown density
        assertEquals(42, AppListBuilder.iconTargetPx(-1f));
    }

    @Test
    public void downscaleDecisionAndDimensions() {
        assertTrue(AppListBuilder.needsDownscale(320, 180, 84));   // leanback banner-ish
        assertTrue(AppListBuilder.needsDownscale(192, 192, 84));
        assertFalse(AppListBuilder.needsDownscale(84, 84, 84));
        assertFalse(AppListBuilder.needsDownscale(48, 48, 84));    // never upscale
        assertFalse(AppListBuilder.needsDownscale(-1, -1, 84));    // no intrinsic size
        assertArrayEquals(new int[]{84, 47}, AppListBuilder.scaledSize(320, 180, 84));
        assertArrayEquals(new int[]{84, 84}, AppListBuilder.scaledSize(192, 192, 84));
        assertArrayEquals(new int[]{42, 84}, AppListBuilder.scaledSize(100, 200, 84));
        // Extreme aspect ratios still produce a drawable bitmap size.
        int[] thin = AppListBuilder.scaledSize(2000, 10, 84);
        assertEquals(84, thin[0]);
        assertTrue(thin[1] >= 1);
    }
}
