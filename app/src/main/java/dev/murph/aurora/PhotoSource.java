package dev.murph.aurora;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Curated Unsplash photos in five categories, rotated category by category. */
public final class PhotoSource {
    public static final class Photo {
        public final String category;
        public final String url;

        Photo(String category, String url) {
            this.category = category;
            this.url = url;
        }
    }

    private static final String BASE = "https://images.unsplash.com/photo-%s?fm=jpg&fit=crop&w=1600&h=900&q=60";

    private static final String[][] CATEGORIES = {
            {"Mountains", "1506905925346-21bda4d32df4", "1501785888041-af3ef285b470",
                    "1469474968028-56623f02e42e", "1519681393784-d120267933ba"},
            {"Forest", "1441974231531-c6227db76b6e", "1470071459604-3b5ec3a7fe05",
                    "1472214103451-9374bd1c798e", "1500534314209-a25ddb2bd429"},
            {"Ocean", "1507525428034-b723cf961d3e", "1518837695005-2083093ee35b",
                    "1439405326854-014607f694d7"},
            {"Space", "1446776811953-b23d57bd21aa", "1462331940025-496dfbfc7564",
                    "1419242902214-272b3f66ee7a"},
            {"City", "1519501025264-65ba15a82390", "1477959858617-67f85cf4f1df",
                    "1449824913935-59a10b8d2000", "1444723121867-7a241cacace9"}
    };

    private PhotoSource() {}

    /** One photo from each of the five categories per round, then the next round. */
    public static List<Photo> rotation() {
        List<Photo> out = new ArrayList<>();
        int max = 0;
        for (String[] category : CATEGORIES) max = Math.max(max, category.length - 1);
        for (int round = 1; round <= max; round++) {
            for (String[] category : CATEGORIES) {
                if (round < category.length) {
                    out.add(new Photo(category[0], String.format(Locale.ROOT, BASE, category[round])));
                }
            }
        }
        return out;
    }
}
