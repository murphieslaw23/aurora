package dev.murph.aurora;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java codec for the JSON values AppPrefs stores (a string array for
 * pins/hidden, a string-to-int object for launch counts).
 *
 * <p>Kept free of org.json so it can be unit tested on the JVM, and strict
 * enough to tell "valid" apart from "corrupt": callers quarantine the raw
 * corrupt value before overwriting it instead of silently discarding it.
 * Salvageable entries in a corrupt value are still returned.
 */
final class PrefsCodec {
    static final int MAX_RAW_LENGTH = 1_000_000;
    static final int MAX_ENTRIES = 10_000;
    static final int MAX_KEY_LENGTH = 512;

    private PrefsCodec() {}

    static final class ListResult {
        final List<String> values;
        final boolean corrupt;

        ListResult(List<String> values, boolean corrupt) {
            this.values = values;
            this.corrupt = corrupt;
        }
    }

    static final class CountsResult {
        final Map<String, Integer> values;
        final boolean corrupt;

        CountsResult(Map<String, Integer> values, boolean corrupt) {
            this.values = values;
            this.corrupt = corrupt;
        }
    }

    static ListResult parseList(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return new ListResult(out, false);
        if (raw.length() > MAX_RAW_LENGTH) return new ListResult(out, true);
        Parser p = new Parser(raw);
        if (!p.consume('[')) return new ListResult(out, true);
        if (p.consume(']')) return new ListResult(out, !p.atEnd());
        while (true) {
            p.skipWhitespace();
            if (p.peek() == '"') {
                String s = p.parseString();
                if (s == null) return new ListResult(out, true);
                if (!s.isEmpty() && s.length() <= MAX_KEY_LENGTH && !out.contains(s)) {
                    if (out.size() >= MAX_ENTRIES) return new ListResult(out, true);
                    out.add(s);
                } else if (s.length() > MAX_KEY_LENGTH) {
                    p.corrupt = true;
                }
            } else {
                // Non-string element (number, null, object, ...): corrupt,
                // but keep parsing so later valid entries are salvaged.
                p.corrupt = true;
                if (!p.skipValue()) return new ListResult(out, true);
            }
            p.skipWhitespace();
            if (p.consume(',')) continue;
            if (p.consume(']')) break;
            return new ListResult(out, true);
        }
        return new ListResult(out, p.corrupt || !p.atEnd());
    }

    static CountsResult parseCounts(String raw) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (raw == null) return new CountsResult(out, false);
        if (raw.length() > MAX_RAW_LENGTH) return new CountsResult(out, true);
        Parser p = new Parser(raw);
        if (!p.consume('{')) return new CountsResult(out, true);
        if (p.consume('}')) return new CountsResult(out, !p.atEnd());
        while (true) {
            p.skipWhitespace();
            if (p.peek() != '"') return new CountsResult(out, true);
            String key = p.parseString();
            if (key == null) return new CountsResult(out, true);
            if (!p.consume(':')) return new CountsResult(out, true);
            p.skipWhitespace();
            Integer value = p.parseCountValue();
            if (value == null) {
                p.corrupt = true;
                if (!p.skipValue()) return new CountsResult(out, true);
            } else if (key.isEmpty() || key.length() > MAX_KEY_LENGTH) {
                p.corrupt = true;
            } else if (value > 0) {
                if (!out.containsKey(key) && out.size() >= MAX_ENTRIES) {
                    return new CountsResult(out, true);
                }
                out.put(key, value);
            }
            // Zero counts are dropped without flagging corruption; negative
            // or fractional values never reach here (parseCountValue rejects
            // them and they are flagged above).
            p.skipWhitespace();
            if (p.consume(',')) continue;
            if (p.consume('}')) break;
            return new CountsResult(out, true);
        }
        return new CountsResult(out, p.corrupt || !p.atEnd());
    }

    static String encodeList(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        if (values != null) {
            for (String v : values) {
                if (v == null || v.isEmpty()) continue;
                if (!first) sb.append(',');
                first = false;
                appendJsonString(sb, v);
            }
        }
        return sb.append(']').toString();
    }

    static String encodeCounts(Map<String, Integer> counts) {
        StringBuilder sb = new StringBuilder("{");
        if (counts != null) {
            List<String> keys = new ArrayList<>(counts.keySet());
            Collections.sort(keys, (a, b) -> {
                if (a == null) return b == null ? 0 : -1;
                return b == null ? 1 : a.compareTo(b);
            });
            boolean first = true;
            for (String key : keys) {
                Integer value = counts.get(key);
                if (key == null || key.isEmpty() || value == null || value <= 0) continue;
                if (!first) sb.append(',');
                first = false;
                appendJsonString(sb, key);
                sb.append(':').append(value.intValue());
            }
        }
        return sb.append('}').toString();
    }

    private static void appendJsonString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append("\\u");
                        String hex = Integer.toHexString(c);
                        for (int j = hex.length(); j < 4; j++) sb.append('0');
                        sb.append(hex);
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    private static final class Parser {
        private final String raw;
        private int pos;
        boolean corrupt;

        Parser(String raw) {
            this.raw = raw;
            if (raw.length() > MAX_RAW_LENGTH) corrupt = true;
        }

        void skipWhitespace() {
            while (pos < raw.length()) {
                char c = raw.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        int peek() {
            return pos < raw.length() ? raw.charAt(pos) : -1;
        }

        boolean consume(char expected) {
            skipWhitespace();
            if (peek() == expected) {
                pos++;
                return true;
            }
            return false;
        }

        boolean atEnd() {
            skipWhitespace();
            return pos >= raw.length();
        }

        /** Parses a JSON string at the cursor; null (and corrupt) on failure. */
        String parseString() {
            if (peek() != '"') {
                corrupt = true;
                return null;
            }
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < raw.length()) {
                char c = raw.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c < 0x20) {
                    corrupt = true;
                    return null;
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (pos >= raw.length()) break;
                char esc = raw.charAt(pos++);
                switch (esc) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u': {
                        if (pos + 4 > raw.length()) {
                            corrupt = true;
                            return null;
                        }
                        int code = 0;
                        for (int i = 0; i < 4; i++) {
                            int digit = Character.digit(raw.charAt(pos++), 16);
                            if (digit < 0) {
                                corrupt = true;
                                return null;
                            }
                            code = (code << 4) + digit;
                        }
                        sb.append((char) code);
                        break;
                    }
                    default:
                        corrupt = true;
                        return null;
                }
            }
            corrupt = true;
            return null;
        }

        /**
         * Parses a non-negative integer count at the cursor. Returns null
         * without consuming a well-formed value if the token is negative,
         * fractional, a string, or otherwise not a plain integer; the
         * caller then skips it as a generic value. A zero is returned as 0.
         */
        Integer parseCountValue() {
            int start = pos;
            if (peek() == '-') {
                // Negative counts are corruption; let skipValue consume it.
                return null;
            }
            long value = 0;
            int digits = 0;
            while (pos < raw.length() && Character.isDigit(raw.charAt(pos))) {
                value = value * 10 + (raw.charAt(pos) - '0');
                if (value > Integer.MAX_VALUE) {
                    pos = start;
                    return null;
                }
                pos++;
                digits++;
            }
            if (digits == 0) return null;
            int next = peek();
            if (next == '.' || next == 'e' || next == 'E') {
                pos = start;
                return null;
            }
            return (int) value;
        }

        /** Skips one JSON value; false if it cannot be skipped cleanly. */
        boolean skipValue() {
            skipWhitespace();
            int c = peek();
            if (c == '"') return parseString() != null;
            if (c == '{' || c == '[') {
                int depth = 0;
                while (pos < raw.length()) {
                    char ch = raw.charAt(pos);
                    if (ch == '"') {
                        if (parseString() == null) return false;
                        continue;
                    }
                    pos++;
                    if (ch == '{' || ch == '[') depth++;
                    else if (ch == '}' || ch == ']') {
                        depth--;
                        if (depth == 0) return true;
                        if (depth < 0) return false;
                    }
                }
                return false;
            }
            int start = pos;
            while (pos < raw.length()) {
                char ch = raw.charAt(pos);
                if (ch == ',' || ch == ']' || ch == '}' || ch == ' '
                        || ch == '\t' || ch == '\n' || ch == '\r') break;
                pos++;
            }
            return pos > start;
        }
    }
}
