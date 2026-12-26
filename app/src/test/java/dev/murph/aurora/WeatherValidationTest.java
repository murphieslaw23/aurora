package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URL;

public class WeatherValidationTest {
    private static final long NOW = 1_700_000_000_000L;

    @Test
    public void validSnapshotPasses() {
        WeatherInfo info = WeatherInfo.validated("Dresden", 6.4, "°C", 61, false, NOW - 1000, NOW);
        assertNotNull(info);
        assertEquals("Dresden", info.city);
        assertEquals("6°C", info.temperatureText());
        assertNotNull(WeatherInfo.validated("Phoenix", 110.0, "°F", 0, true, NOW, NOW));
        assertNotNull(WeatherInfo.validated("", -40.0, "°C", 71, true, NOW, NOW));
    }

    @Test
    public void nonFiniteAndOutOfRangeTemperaturesAreRejected() {
        // 1e999 parses to Infinity; it must not reach the cache or the UI.
        double huge = Double.parseDouble("1e999");
        assertNull(WeatherInfo.validated("X", huge, "°C", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", Double.NaN, "°C", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 100.0, "°C", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", -100.0, "°C", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 200.0, "°F", 0, true, NOW, NOW));
        // Even a directly constructed info never renders Long.MAX_VALUE.
        WeatherInfo bad = new WeatherInfo("X", huge, "°C", 0, true, NOW);
        assertFalse(bad.temperatureText().contains("9223372036854775807"));
    }

    @Test
    public void coordinatesMustBeFiniteAndInRange() {
        assertTrue(WeatherInfo.isValidLatitude(51.05));
        assertTrue(WeatherInfo.isValidLatitude(-90.0));
        assertFalse(WeatherInfo.isValidLatitude(90.1));
        assertFalse(WeatherInfo.isValidLatitude(Double.parseDouble("1e999")));
        assertTrue(WeatherInfo.isValidLongitude(180.0));
        assertFalse(WeatherInfo.isValidLongitude(-180.1));
        assertFalse(WeatherInfo.isValidLongitude(Double.NaN));
    }

    @Test
    public void weatherCodeAndUnitAreValidated() {
        assertNull(WeatherInfo.validated("X", 10, "°C", -1, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 10, "°C", 100, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 10, "K", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 10, "°Celsius-very-long-unit", 0, true, NOW, NOW));
        assertNull(WeatherInfo.validated("X", 10, null, 0, true, NOW, NOW));
    }

    @Test
    public void futureFetchedAtCannotFreezeCache() {
        assertNull(WeatherInfo.validated("X", 10, "°C", 0, true, NOW + 3600_000L, NOW));
        assertNull(WeatherInfo.validated("X", 10, "°C", 0, true, 0, NOW));
        assertNull(WeatherInfo.validated("X", 10, "°C", 0, true, -5, NOW));
        // Small clock skew is clamped to now instead of extending freshness.
        WeatherInfo skewed = WeatherInfo.validated("X", 10, "°C", 0, true, NOW + 60_000L, NOW);
        assertNotNull(skewed);
        assertEquals(NOW, skewed.fetchedAt);
    }

    @Test
    public void cityNameIsBoundedAndSanitized() {
        StringBuilder longCity = new StringBuilder();
        for (int i = 0; i < 500; i++) longCity.append('a');
        WeatherInfo info = WeatherInfo.validated(longCity.toString(), 10, "°C", 0, true, NOW, NOW);
        assertNotNull(info);
        assertTrue(info.city.length() <= WeatherInfo.MAX_CITY_LENGTH);
        assertEquals("Dres den", WeatherInfo.sanitizeCity("  Dres\nden\t "));
        assertEquals("", WeatherInfo.sanitizeCity(null));
    }

    @Test
    public void strictNumberExtractionRejectsStringsAndNull() {
        Object jsonNull = new Object(); // stand-in for JSONObject.NULL
        assertNull(WeatherService.strictDouble(jsonNull));
        assertNull(WeatherService.strictDouble("21.5"));
        assertNull(WeatherService.strictDouble(null));
        assertNull(WeatherService.strictDouble(Double.POSITIVE_INFINITY));
        assertEquals(Double.valueOf(21.5), WeatherService.strictDouble(21.5));
        assertEquals(Double.valueOf(21.0), WeatherService.strictDouble(21));

        // weather_code null must not silently become 0 ("Clear").
        assertNull(WeatherService.strictInt(jsonNull));
        assertNull(WeatherService.strictInt("0"));
        assertNull(WeatherService.strictInt(0.5));
        assertNull(WeatherService.strictInt(Double.NaN));
        assertEquals(Integer.valueOf(0), WeatherService.strictInt(0));
        assertEquals(Integer.valueOf(61), WeatherService.strictInt(61.0));
    }

    @Test
    public void onlyExpectedHttpsHostsAreAllowed() throws Exception {
        assertTrue(WeatherService.isAllowedUrl("https://ipwho.is/?fields=city", "ipwho.is"));
        assertTrue(WeatherService.isAllowedUrl("https://api.open-meteo.com/v1/forecast",
                "api.open-meteo.com"));
        assertTrue(WeatherService.isAllowedUrl("https://ipwho.is:443/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("http://ipwho.is/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("https://evil.example/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("https://ipwho.is.evil.example/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("https://ipwho.is@evil.example/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("https://ipwho.is:8443/", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl("not a url", "ipwho.is"));
        assertFalse(WeatherService.isAllowedUrl(null, "ipwho.is"));
    }

    @Test
    public void redirectsMustStayOnExpectedHttpsHost() throws Exception {
        URL base = new URL("https://ipwho.is/?fields=city");
        assertTrue(WeatherService.isAllowedRedirect("/other", base, "ipwho.is"));
        assertTrue(WeatherService.isAllowedRedirect("https://ipwho.is/other", base, "ipwho.is"));
        assertFalse(WeatherService.isAllowedRedirect("http://ipwho.is/other", base, "ipwho.is"));
        assertFalse(WeatherService.isAllowedRedirect("//evil.example/other", base, "ipwho.is"));
        assertFalse(WeatherService.isAllowedRedirect(
                "https://api.open-meteo.com/v1/forecast", base, "ipwho.is"));
        assertFalse(WeatherService.isAllowedRedirect(null, base, "ipwho.is"));
    }

    @Test
    public void staleFetchDoesNotReplaceNewerCache() {
        WeatherInfo newer = new WeatherInfo("A", 10, "°C", 0, true, NOW);
        WeatherInfo stale = new WeatherInfo("B", 12, "°C", 61, true, NOW - 60_000L);
        assertFalse(WeatherService.shouldReplaceCache(newer, stale));
        assertTrue(WeatherService.shouldReplaceCache(stale, newer));
        assertTrue(WeatherService.shouldReplaceCache(null, newer));
        assertFalse(WeatherService.shouldReplaceCache(newer, null));
    }
}
