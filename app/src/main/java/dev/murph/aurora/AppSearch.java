package dev.murph.aurora;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Text search over installed apps. Pure Java so it can be unit tested. */
public final class AppSearch {
    /** Bounds so a pathological label or query cannot make search quadratic. */
    private static final int MAX_NORMALIZED_LENGTH = 1024;
    private static final int MAX_QUERY_LENGTH = 256;
    private static final int MAX_SCORED_TOKENS = 8;

    private AppSearch() {}

    /**
     * Lowercase, strip accents, fold ß to ss, and turn runs of punctuation
     * or spaces into one space.
     */
    public static String normalize(String text) {
        if (text == null) return "";
        if (text.length() > MAX_NORMALIZED_LENGTH) {
            text = text.substring(0, MAX_NORMALIZED_LENGTH);
        }
        String n = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(n.length());
        boolean pendingSpace = false;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (c == 'ß' || c == 'ẞ') {
                if (pendingSpace && sb.length() > 0) sb.append(' ');
                pendingSpace = false;
                sb.append("ss");
            } else if (Character.isLetterOrDigit(c)) {
                if (pendingSpace && sb.length() > 0) sb.append(' ');
                pendingSpace = false;
                sb.append(Character.toLowerCase(c));
            } else {
                pendingSpace = true;
            }
        }
        return sb.toString();
    }

    /**
     * Returns apps that match every query token, best matches first.
     * An empty query returns all apps in their original order. Each token
     * must match within a single field (label, package, or class); tokens
     * never match by spanning a field boundary.
     */
    public static List<AppEntry> filter(List<AppEntry> apps, String rawQuery) {
        List<AppEntry> out = new ArrayList<>();
        if (apps == null) return out;
        String query = normalize(rawQuery);
        if (query.length() > MAX_QUERY_LENGTH) query = query.substring(0, MAX_QUERY_LENGTH).trim();
        if (query.isEmpty()) {
            for (AppEntry app : apps) {
                if (app != null) out.add(app);
            }
            return out;
        }
        String[] tokens = query.split(" ");
        List<Scored> hits = new ArrayList<>();
        for (int i = 0; i < apps.size(); i++) {
            AppEntry app = apps.get(i);
            if (app == null) continue;
            int score = score(app, query, tokens);
            if (score >= 0) hits.add(new Scored(app, score, i));
        }
        Collections.sort(hits, (a, b) -> {
            if (a.score != b.score) return Integer.compare(a.score, b.score);
            int c = a.app.label.compareToIgnoreCase(b.app.label);
            if (c != 0) return c;
            return Integer.compare(a.index, b.index);
        });
        for (Scored s : hits) out.add(s.app);
        return out;
    }

    private static int score(AppEntry app, String query, String[] tokens) {
        String label = app.searchLabel;
        // Every token must match somewhere, each within one field.
        int total = 0;
        for (int i = 0; i < tokens.length; i++) {
            int tokenScore = tokenScore(app, tokens[i]);
            if (tokenScore < 0) return -1;
            // Ranking considers later tokens too, bounded to the first few
            // so very long queries stay cheap; matching above is unbounded.
            if (i < MAX_SCORED_TOKENS) total += tokenScore;
        }
        if (label.equals(query)) return 0;
        if (label.startsWith(query)) return 1;
        return 10 + total;
    }

    /**
     * Best field rank for one token: label word-prefix, label substring,
     * package word-prefix, package substring, then class. -1 if the token
     * matches no single field.
     */
    private static int tokenScore(AppEntry app, String token) {
        if (containsWordPrefix(app.searchLabel, token)) return 0;
        if (compact(app.searchLabel).contains(token)) return 1;
        if (containsWordPrefix(app.searchPackage, token)) return 2;
        if (compact(app.searchPackage).contains(token)) return 3;
        if (containsWordPrefix(app.searchClass, token)
                || compact(app.searchClass).contains(token)) return 4;
        return -1;
    }

    private static boolean containsWordPrefix(String normalized, String token) {
        int i = 0;
        int n = normalized.length();
        int m = token.length();
        while (i < n) {
            while (i < n && normalized.charAt(i) == ' ') i++;
            int start = i;
            while (i < n && normalized.charAt(i) != ' ') i++;
            if (i - start >= m && normalized.regionMatches(start, token, 0, m)) return true;
        }
        return false;
    }

    private static String compact(String normalized) {
        return normalized.replace(" ", "");
    }

    private static final class Scored {
        final AppEntry app;
        final int score;
        final int index;

        Scored(AppEntry app, int score, int index) {
            this.app = app;
            this.score = score;
            this.index = index;
        }
    }
}
