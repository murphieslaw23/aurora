package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

public class AppEntryKeyTest {
    private static AppEntry app(String pkg, String cls) {
        return new AppEntry(pkg, cls, "cat", "Label", null);
    }

    @Test
    public void flattenMatchesComponentNameShortString() {
        // Class in a sub-package: shortened with a leading dot.
        assertEquals("org.smarttube.stable/.ui.MainActivity",
                app("org.smarttube.stable", "org.smarttube.stable.ui.MainActivity").key);
        // Class in another package: fully qualified after the slash.
        assertEquals("stubebox.legacy.org/org.xbmc.kodi.Splash",
                app("stubebox.legacy.org", "org.xbmc.kodi.Splash").key);
        // Class name merely starts with the package string (no dot boundary):
        // ComponentName does NOT shorten this.
        assertEquals("com.foo/com.foobar.Main", app("com.foo", "com.foobar.Main").key);
        assertEquals("com.foo/com.fooMain", app("com.foo", "com.fooMain").key);
        assertEquals("com.foo/com.foo", app("com.foo", "com.foo").key);
    }

    @Test
    public void distinctComponentsDoNotCollide() {
        AppEntry a = app("com.foo", "com.foobar.Main");
        AppEntry b = app("com.foo", "bar.Main");
        assertFalse(a.key.equals(b.key));
    }

    @Test
    public void legacyStoredKeysStillMatch() {
        AppEntry app = app("com.foo", "com.foobar.Main");
        assertEquals("com.foo/bar.Main", app.legacyKey);
        assertTrue(app.matchesStoredKey("com.foo/com.foobar.Main"));
        assertTrue(app.matchesStoredKey("com.foo/bar.Main"));
        assertFalse(app.matchesStoredKey("com.foo/.Main"));
        assertFalse(app.matchesStoredKey(null));
        assertTrue(app.matchesAny(new HashSet<>(Arrays.asList("x/.Y", "com.foo/bar.Main"))));
        assertFalse(app.matchesAny(Collections.emptySet()));
        assertFalse(app.matchesAny(null));

        // Where old and new formats agree, legacyKey equals key.
        AppEntry normal = app("org.smarttube.stable", "org.smarttube.stable.ui.MainActivity");
        assertEquals(normal.key, normal.legacyKey);
    }

    @Test
    public void nullFieldsDoNotThrow() {
        AppEntry app = new AppEntry(null, null, null, null, null);
        assertEquals("", app.packageName);
        assertEquals("", app.label);
        assertEquals("/", app.key);
    }
}
