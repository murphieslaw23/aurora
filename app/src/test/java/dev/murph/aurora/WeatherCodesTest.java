package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WeatherCodesTest {
    @Test
    public void clearMapsToSunOrMoon() {
        assertEquals("Clear", WeatherCodes.describe(0));
        assertEquals(WeatherCodes.ICON_SUN, WeatherCodes.icon(0, true));
        assertEquals(WeatherCodes.ICON_MOON, WeatherCodes.icon(0, false));
    }

    @Test
    public void cloudRainSnowAndStormMapCorrectly() {
        assertEquals("Partly cloudy", WeatherCodes.describe(2));
        assertEquals(WeatherCodes.ICON_PARTLY_DAY, WeatherCodes.icon(2, true));
        assertEquals(WeatherCodes.ICON_PARTLY_NIGHT, WeatherCodes.icon(2, false));
        assertEquals("Overcast", WeatherCodes.describe(3));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.icon(3, true));
        assertEquals("Fog", WeatherCodes.describe(45));
        assertEquals(WeatherCodes.ICON_FOG, WeatherCodes.icon(45, true));
        assertEquals("Rain", WeatherCodes.describe(61));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.icon(61, true));
        assertEquals("Snow", WeatherCodes.describe(71));
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.icon(71, true));
        assertEquals("Thunderstorm", WeatherCodes.describe(95));
        assertEquals(WeatherCodes.ICON_STORM, WeatherCodes.icon(95, true));
    }

    @Test
    public void unknownCodesStillProduceTextAndCloud() {
        assertEquals("Weather", WeatherCodes.describe(42));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.icon(42, true));
        assertTrue(WeatherCodes.describe(99).contains("Thunderstorm"));
    }

    @Test
    public void infoFormatsTemperature() {
        WeatherInfo info = new WeatherInfo("Dresden", 6.4, "°C", 61, false, 0);
        assertEquals("6°C", info.temperatureText());
        assertEquals("Rain", info.description());
        assertEquals(WeatherCodes.ICON_RAIN, info.icon());
    }
}
