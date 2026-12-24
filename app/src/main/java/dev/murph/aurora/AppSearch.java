package dev.murph.aurora;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Text search over installed apps. Pure Java so it can be unit tested. */
public final class AppSearch {
    private AppSearch() {}

    /** Lowercase, strip accents, and turn runs of punctuation or spaces into one space. */
    public static String normalize(String text) {
        if (text == null) return "";
        String n = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(n.length());
        boolean pendingSpace = false;
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (Character.isLetterOrDigit(c)) {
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
     * An empty query returns all apps in their original order.
     */
    public static List<AppEntry> filter(List<AppEntry> apps, String rawQuery) {
        List<AppEntry> out = new ArrayList<>();
        if (apps == null) return out;
        String query = normalize(rawQuery);
        if (query.isEmpty()) {
            out.addAll(apps);
            return out;
        }
        String[] tokens = query.split(" ");
        List<Scored> hits = new ArrayList<>();
        for (int i = 0; i < apps.size(); i++) {
            AppEntry app = apps.get(i);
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
        String pkg = app.searchPackage;
        String cls = app.searchClass;
        String all = label + " " + pkg + " " + cls;
        for (String t : tokens) {
            if (!containsWordPrefix(all, t) && !compact(all).contains(t)) return -1;
        }
        if (label.equals(query)) return 0;
        if (label.startsWith(query)) return 1;
        if (containsWordPrefix(label, tokens[0]) && allTokensIn(label, tokens)) return 2;
        if (compact(label).contains(tokens[0])) return 3;
        if (containsWordPrefix(pkg, tokens[0])) return 4;
        if (compact(pkg).contains(tokens[0])) return 5;
        if (containsWordPrefix(cls, tokens[0]) || compact(cls).contains(tokens[0])) return 6;
        return 7;
    }

    private static boolean allTokensIn(String field, String[] tokens) {
        String c = compact(field);
        for (String t : tokens) {
            if (!containsWordPrefix(field, t) && !c.contains(t)) return false;
        }
        return true;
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
