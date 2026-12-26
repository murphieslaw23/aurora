package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AppSearchTest {
    private static AppEntry app(String pkg, String cls, String label) {
        return new AppEntry(pkg, cls, "android.intent.category.LEANBACK_LAUNCHER", label, null);
    }

    private static List<String> labels(List<AppEntry> apps) {
        List<String> out = new ArrayList<>();
        for (AppEntry app : apps) out.add(app.label);
        return out;
    }

    @Test
    public void normalizeLowercasesAndStripsAccentsAndPunctuation() {
        assertEquals("uber", AppSearch.normalize("Über"));
        assertEquals("total commander", AppSearch.normalize("Total  Commander!"));
        assertEquals("stubebox legacy org", AppSearch.normalize("stubebox.legacy.org"));
        assertEquals("", AppSearch.normalize("   "));
        assertEquals("", AppSearch.normalize(null));
    }

    @Test
    public void emptyQueryReturnsAllAppsInOrder() {
        List<AppEntry> apps = Arrays.asList(
                app("a", "a.A", "Zeta"), app("b", "b.B", "Alpha"));
        List<AppEntry> out = AppSearch.filter(apps, "   ");
        assertEquals(labels(apps), labels(out));
    }

    @Test
    public void prefixMatchesRankBeforeSubstringMatches() {
        List<AppEntry> apps = Arrays.asList(
                app("org.smarttube.stable", "org.smarttube.stable.Main", "SmartTube"),
                app("com.streamflixreborn.streamflix", "com.streamflixreborn.streamflix.Main", "StreamFlix"),
                app("com.streampunk.tv", "com.streampunk.tv.Main", "StreamPunk"),
                app("io.gh.reisxd.tizentube.cobalt", "io.gh.reisxd.tizentube.cobalt.Main", "TizenTube"));
        assertEquals(Arrays.asList("StreamFlix", "StreamPunk"),
                labels(AppSearch.filter(apps, "stream")));
        assertEquals("streamflix", AppSearch.normalize("StreamFlix"));
    }

    @Test
    public void diacriticsAndCaseAreIgnored() {
        List<AppEntry> apps = Arrays.asList(
                app("com.example.uber", "com.example.uber.Main", "Über"),
                app("com.example.vlc", "com.example.vlc.Main", "VLC"));
        assertEquals(Arrays.asList("Über"), labels(AppSearch.filter(apps, "UBER")));
    }

    @Test
    public void matchesPackageName() {
        List<AppEntry> apps = Arrays.asList(
                app("com.amazon.tv.settings.v2", "com.amazon.tv.settings.v2.Main", "Fire TV Settings"),
                app("org.videolan.vlc", "org.videolan.vlc.Main", "VLC"));
        assertEquals(Arrays.asList("Fire TV Settings"), labels(AppSearch.filter(apps, "amazon")));
    }

    @Test
    public void matchesActivityClassName() {
        List<AppEntry> apps = Arrays.asList(
                app("stubebox.legacy.org", "org.xbmc.kodi.Splash", "StubeBoxLegacy"),
                app("org.videolan.vlc", "org.videolan.vlc.Main", "VLC"));
        assertEquals(Arrays.asList("StubeBoxLegacy"), labels(AppSearch.filter(apps, "kodi")));
    }

    @Test
    public void multiWordQueryMatchesAllTokens() {
        List<AppEntry> apps = Arrays.asList(
                app("com.ghisler.android.TotalCommander", "com.ghisler.android.TotalCommander.Main", "Total Commander"),
                app("org.smarttube.stable", "org.smarttube.stable.Main", "SmartTube"));
        assertEquals(Arrays.asList("Total Commander"), labels(AppSearch.filter(apps, "total comm")));
        assertEquals(Arrays.asList("SmartTube"), labels(AppSearch.filter(apps, "tube smart")));
    }

    @Test
    public void partialWordAndSubstringMatchesWork() {
        List<AppEntry> apps = Arrays.asList(
                app("org.smarttube.stable", "org.smarttube.stable.Main", "SmartTube"),
                app("io.gh.reisxd.tizentube.cobalt", "io.gh.reisxd.tizentube.cobalt.Main", "TizenTube"),
                app("org.videolan.vlc", "org.videolan.vlc.Main", "VLC"));
        assertEquals(Arrays.asList("SmartTube", "TizenTube"), labels(AppSearch.filter(apps, "tube")));
    }

    @Test
    public void noMatchReturnsEmptyList() {
        List<AppEntry> apps = Arrays.asList(
                app("org.videolan.vlc", "org.videolan.vlc.Main", "VLC"));
        assertTrue(AppSearch.filter(apps, "netflix").isEmpty());
    }

    @Test
    public void keysMatchAuroraV1Format() {
        AppEntry app = app("org.smarttube.stable", "org.smarttube.stable.ui.MainActivity", "SmartTube");
        assertEquals("org.smarttube.stable/.ui.MainActivity", app.key);
        AppEntry other = app("stubebox.legacy.org", "org.xbmc.kodi.Splash", "StubeBoxLegacy");
        assertEquals("stubebox.legacy.org/org.xbmc.kodi.Splash", other.key);
        assertFalse(app.key.equals(other.key));
    }

    @Test
    public void sharpSFoldsToDoubleS() {
        assertEquals("strasse", AppSearch.normalize("Stra\u00dfe"));
        assertEquals("strasse", AppSearch.normalize("STRASSE"));
        java.util.List<AppEntry> apps = Arrays.asList(
                app("com.example.strasse", "com.example.strasse.Main", "Stra\u00dfe TV"),
                app("org.videolan.vlc", "org.videolan.vlc.Main", "VLC"));
        assertEquals(Arrays.asList("Stra\u00dfe TV"), labels(AppSearch.filter(apps, "strasse")));
        assertEquals(Arrays.asList("Stra\u00dfe TV"), labels(AppSearch.filter(apps, "stra\u00dfe")));
    }

    @Test
    public void tokensDoNotMatchAcrossFieldBoundaries() {
        java.util.List<AppEntry> apps = Arrays.asList(
                app("tv.example", "tv.example.Main", "Fire"),
                app("tube.example", "tube.example.Main", "Smart"));
        // "firetv" only exists by concatenating label + package.
        assertTrue(AppSearch.filter(apps, "firetv").isEmpty());
        assertTrue(AppSearch.filter(apps, "smarttube").isEmpty());
        // Separate tokens may still match separate fields.
        assertEquals(Arrays.asList("Fire"), labels(AppSearch.filter(apps, "fire tv")));
    }

    @Test
    public void rankingConsidersLaterTokens() {
        java.util.List<AppEntry> apps = Arrays.asList(
                app("com.beta", "com.beta.Main", "Alpha Aardvark"),
                app("com.example", "com.example.Main", "Alpha Beta"));
        // Both match "alpha" in the label; only the second matches "beta"
        // in the label too, so it must rank first despite label order.
        assertEquals(Arrays.asList("Alpha Beta", "Alpha Aardvark"),
                labels(AppSearch.filter(apps, "alpha beta")));
    }
}
