package dev.murph.aurora;

/** Maps WMO weather codes to short text and an icon kind. Pure Java. */
public final class WeatherCodes {
    public static final int ICON_SUN = 0;
    public static final int ICON_MOON = 1;
    public static final int ICON_PARTLY_DAY = 2;
    public static final int ICON_PARTLY_NIGHT = 3;
    public static final int ICON_CLOUD = 4;
    public static final int ICON_FOG = 5;
    public static final int ICON_RAIN = 6;
    public static final int ICON_SNOW = 7;
    public static final int ICON_STORM = 8;

    private WeatherCodes() {}

    public static String describe(int code) {
        switch (code) {
            case 0:
                return "Clear";
            case 1:
                return "Mainly clear";
            case 2:
                return "Partly cloudy";
            case 3:
                return "Overcast";
            case 45:
            case 48:
                return "Fog";
            case 51:
            case 53:
            case 55:
                return "Drizzle";
            case 56:
            case 57:
                return "Freezing drizzle";
            case 61:
            case 63:
            case 65:
                return "Rain";
            case 66:
            case 67:
                return "Freezing rain";
            case 71:
            case 73:
            case 75:
            case 77:
                return "Snow";
            case 80:
            case 81:
            case 82:
                return "Rain showers";
            case 85:
            case 86:
                return "Snow showers";
            case 95:
                return "Thunderstorm";
            case 96:
            case 99:
                return "Thunderstorm with hail";
            default:
                return code >= 95 ? "Thunderstorm" : "Weather";
        }
    }

    public static int icon(int code, boolean isDay) {
        if (code == 0) return isDay ? ICON_SUN : ICON_MOON;
        if (code == 1 || code == 2) return isDay ? ICON_PARTLY_DAY : ICON_PARTLY_NIGHT;
        if (code == 3) return ICON_CLOUD;
        if (code == 45 || code == 48) return ICON_FOG;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return ICON_RAIN;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return ICON_SNOW;
        if (code >= 95) return ICON_STORM;
        return ICON_CLOUD;
    }
}
