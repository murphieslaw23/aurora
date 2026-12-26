package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class AppPrefsCodecTest {
    @Test
    public void parsesValidListAndDedupes() {
        PrefsCodec.ListResult r = PrefsCodec.parseList("[\"a/.Main\",\"b/.Main\",\"a/.Main\",\"\"]");
        assertFalse(r.corrupt);
        assertEquals(Arrays.asList("a/.Main", "b/.Main"), r.values);
        assertFalse(PrefsCodec.parseList(null).corrupt);
        assertTrue(PrefsCodec.parseList(null).values.isEmpty());
        assertFalse(PrefsCodec.parseList("[]").corrupt);
    }

    @Test
    public void corruptListIsFlaggedButSalvageableEntriesKept() {
        PrefsCodec.ListResult trailing = PrefsCodec.parseList("[\"a/.Main\"] garbage");
        assertTrue(trailing.corrupt);
        assertEquals(Arrays.asList("a/.Main"), trailing.values);

        PrefsCodec.ListResult nonString = PrefsCodec.parseList("[\"a/.Main\",42,null,true]");
        assertTrue(nonString.corrupt);
        assertEquals(Arrays.asList("a/.Main"), nonString.values);

        assertTrue(PrefsCodec.parseList("{\"a\":1}").corrupt);
        assertTrue(PrefsCodec.parseList("not json").corrupt);
        assertTrue(PrefsCodec.parseList("").corrupt);
        assertTrue(PrefsCodec.parseList("[\"unterminated]").corrupt);
    }

    @Test
    public void listEncodingRoundTripsEscapes() {
        java.util.List<String> values = Arrays.asList("a\"b", "c\\d", "e\nf\u0001g", "ü/.Main");
        String encoded = PrefsCodec.encodeList(values);
        PrefsCodec.ListResult r = PrefsCodec.parseList(encoded);
        assertFalse(r.corrupt);
        assertEquals(values, r.values);
        // Unicode escapes in stored data decode too.
        assertEquals(Arrays.asList("ü/.Main"),
                PrefsCodec.parseList("[\"\\u00fc/.Main\"]").values);
    }

    @Test
    public void countsParsingRejectsNegativeFractionalAndStringValues() {
        PrefsCodec.CountsResult ok = PrefsCodec.parseCounts("{\"a/.Main\":3,\"b/.Main\":1}");
        assertFalse(ok.corrupt);
        assertEquals(Integer.valueOf(3), ok.values.get("a/.Main"));

        PrefsCodec.CountsResult bad = PrefsCodec.parseCounts(
                "{\"a/.Main\":-2,\"b/.Main\":1.5,\"c/.Main\":\"4\",\"d/.Main\":7,\"e/.Main\":0}");
        assertTrue(bad.corrupt);
        assertEquals(Collections.singletonMap("d/.Main", 7), bad.values);

        assertTrue(PrefsCodec.parseCounts("[1,2]").corrupt);
        assertFalse(PrefsCodec.parseCounts(null).corrupt);
    }

    @Test
    public void countsEncodingIsDeterministicAndRoundTrips() {
        Map<String, Integer> counts = new HashMap<>();
        counts.put("b/.Main", 2);
        counts.put("a/.Main", 1);
        assertEquals("{\"a/.Main\":1,\"b/.Main\":2}", PrefsCodec.encodeCounts(counts));
        assertEquals(counts, PrefsCodec.parseCounts(PrefsCodec.encodeCounts(counts)).values);
    }

    @Test
    public void corruptValueIsQuarantinedBeforeOverwrite() {
        FakePrefs fake = new FakePrefs();
        fake.map.put(AppPrefs.KEY_PINNED, "[\"a/.Main\"] broken");
        AppPrefs prefs = new AppPrefs(fake);
        assertEquals(Arrays.asList("a/.Main"), prefs.pinned());
        // Reading alone must not rewrite anything.
        assertEquals("[\"a/.Main\"] broken", fake.map.get(AppPrefs.KEY_PINNED));

        prefs.togglePinned("b/.Main");
        assertEquals("[\"a/.Main\"] broken",
                fake.map.get(AppPrefs.quarantineKey(AppPrefs.KEY_PINNED)));
        assertEquals(Arrays.asList("a/.Main", "b/.Main"), prefs.pinned());
    }

    @Test
    public void wrongTypedValueDoesNotThrowAndIsQuarantined() {
        FakePrefs fake = new FakePrefs();
        fake.map.put(AppPrefs.KEY_HIDDEN, Integer.valueOf(42));
        fake.map.put(AppPrefs.KEY_LAUNCH_COUNTS, Boolean.TRUE);
        AppPrefs prefs = new AppPrefs(fake);
        assertTrue(prefs.hidden().isEmpty());
        assertTrue(prefs.launchCounts().isEmpty());

        prefs.hide("a/.Main");
        assertEquals(Arrays.asList("a/.Main"), prefs.hidden());
        assertTrue(String.valueOf(fake.map.get(AppPrefs.quarantineKey(AppPrefs.KEY_HIDDEN)))
                .contains("42"));

        prefs.incrementLaunch("a/.Main");
        assertEquals(Integer.valueOf(1), prefs.launchCounts().get("a/.Main"));
        assertTrue(fake.map.containsKey(AppPrefs.quarantineKey(AppPrefs.KEY_LAUNCH_COUNTS)));
    }

    @Test
    public void clearHiddenQuarantinesCorruptValue() {
        FakePrefs fake = new FakePrefs();
        fake.map.put(AppPrefs.KEY_HIDDEN, "###");
        AppPrefs prefs = new AppPrefs(fake);
        prefs.clearHidden();
        assertEquals("###", fake.map.get(AppPrefs.quarantineKey(AppPrefs.KEY_HIDDEN)));
        assertTrue(prefs.hidden().isEmpty());
    }

    @Test
    public void legacyKeyMigratesOnToggleHideAndIncrement() {
        AppEntry app = new AppEntry("com.foo", "com.foobar.Main", "cat", "FooBar", null);
        assertEquals("com.foo/com.foobar.Main", app.key);
        assertEquals("com.foo/bar.Main", app.legacyKey);

        FakePrefs fake = new FakePrefs();
        fake.map.put(AppPrefs.KEY_PINNED, "[\"com.foo/bar.Main\"]");
        fake.map.put(AppPrefs.KEY_LAUNCH_COUNTS, "{\"com.foo/bar.Main\":5}");
        AppPrefs prefs = new AppPrefs(fake);
        assertTrue(prefs.isPinned(app));
        // Toggling a legacy-pinned app unpins it and drops the legacy key.
        assertFalse(prefs.togglePinned(app));
        assertTrue(prefs.pinned().isEmpty());
        // Pinning again stores only the canonical key.
        assertTrue(prefs.togglePinned(app));
        assertEquals(Arrays.asList(app.key), prefs.pinned());

        prefs.incrementLaunch(app);
        assertEquals(Integer.valueOf(6), prefs.launchCounts().get(app.key));
        assertFalse(prefs.launchCounts().containsKey(app.legacyKey));
    }

    @Test
    public void incrementDoesNotOverflow() {
        FakePrefs fake = new FakePrefs();
        fake.map.put(AppPrefs.KEY_LAUNCH_COUNTS,
                "{\"a/.Main\":" + Integer.MAX_VALUE + "}");
        AppPrefs prefs = new AppPrefs(fake);
        prefs.incrementLaunch("a/.Main");
        assertEquals(Integer.valueOf(Integer.MAX_VALUE),
                prefs.launchCounts().get("a/.Main"));
    }

    /** Minimal in-memory SharedPreferences with real wrong-type behaviour. */
    static final class FakePrefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String k, String def) {
            Object v = map.get(k);
            if (v == null) return def;
            return (String) v; // ClassCastException on wrong type, like Android
        }
        @Override public Set<String> getStringSet(String k, Set<String> def) {
            Object v = map.get(k);
            return v == null ? def : (Set<String>) v;
        }
        @Override public int getInt(String k, int def) {
            Object v = map.get(k);
            return v == null ? def : (Integer) v;
        }
        @Override public long getLong(String k, long def) {
            Object v = map.get(k);
            return v == null ? def : (Long) v;
        }
        @Override public float getFloat(String k, float def) {
            Object v = map.get(k);
            return v == null ? def : (Float) v;
        }
        @Override public boolean getBoolean(String k, boolean def) {
            Object v = map.get(k);
            return v == null ? def : (Boolean) v;
        }
        @Override public boolean contains(String k) { return map.containsKey(k); }
        @Override public Editor edit() { return new FakeEditor(); }
        @Override public void registerOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener l) {}

        final class FakeEditor implements Editor {
            private final Map<String, Object> pending = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clear;

            @Override public Editor putString(String k, String v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor putStringSet(String k, Set<String> v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor putInt(String k, int v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor putLong(String k, long v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor putFloat(String k, float v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor putBoolean(String k, boolean v) {
                pending.put(k, v); removals.remove(k); return this;
            }
            @Override public Editor remove(String k) {
                pending.remove(k); removals.add(k); return this;
            }
            @Override public Editor clear() { clear = true; return this; }
            @Override public boolean commit() { apply(); return true; }
            @Override public void apply() {
                if (clear) map.clear();
                for (String k : removals) map.remove(k);
                map.putAll(pending);
            }
        }
    }
}
