package dev.murph.aurora;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure list-building rules for {@link AppRepository}: eligibility, exact-
 * duplicate removal, total sort order and icon downscale sizing.
 *
 * <p>Distinct activities of the same package stay separate tiles; that is a
 * product decision. Only exact component duplicates (the same activity found
 * via both the leanback and the launcher query) are removed, keeping the
 * first occurrence so the leanback category wins.
 */
final class AppListBuilder {
    /** Icon edge drawn by TileView, in dp. Keep in sync with TileView.iconSize. */
    static final float TILE_ICON_DP = 42f;

    private AppListBuilder() {}

    /**
     * A tile is only useful if it can actually be launched: the activity and
     * its application must be enabled, and the activity must be exported
     * (starting a non-exported activity of another app throws).
     */
    static boolean isEligible(boolean activityEnabled, boolean applicationEnabled,
                              boolean exported) {
        return activityEnabled && applicationEnabled && exported;
    }

    /** Indices of the first occurrence of each key, in input order. */
    static List<Integer> dedupeIndices(List<String> keys) {
        List<Integer> kept = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < keys.size(); i++) {
            if (seen.add(keys.get(i))) kept.add(i);
        }
        return kept;
    }

    /**
     * Label order with a total tie-break: equal labels (two "Player" apps, or
     * one app with two activities) order by package, then activity, so the
     * grid does not reshuffle between loads depending on PackageManager order.
     */
    static Comparator<AppEntry> comparator(final Collator collator) {
        return (a, b) -> {
            int c = collator.compare(a.label, b.label);
            if (c != 0) return c;
            c = a.label.compareToIgnoreCase(b.label);
            if (c != 0) return c;
            c = a.label.compareTo(b.label);
            if (c != 0) return c;
            c = a.packageName.compareTo(b.packageName);
            if (c != 0) return c;
            c = a.activityName.compareTo(b.activityName);
            if (c != 0) return c;
            return a.key.compareTo(b.key);
        };
    }

    /** Tile icon size in px for a display density; falls back to mdpi if unknown. */
    static int iconTargetPx(float density) {
        if (!(density > 0f) || Float.isNaN(density)) return Math.round(TILE_ICON_DP);
        return Math.max(1, Math.round(TILE_ICON_DP * density));
    }

    static boolean needsDownscale(int intrinsicWidth, int intrinsicHeight, int targetPx) {
        return intrinsicWidth > 0 && intrinsicHeight > 0
                && Math.max(intrinsicWidth, intrinsicHeight) > targetPx;
    }

    /** Aspect-preserving size with the longest edge at {@code targetPx}, each edge >= 1. */
    static int[] scaledSize(int width, int height, int targetPx) {
        float scale = (float) targetPx / Math.max(width, height);
        return new int[]{
                Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale))};
    }
}
