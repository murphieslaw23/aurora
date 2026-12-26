package dev.murph.aurora;

import org.json.JSONObject;

/**
 * Immutable current-weather snapshot with a small JSON cache format.
 *
 * <p>Untrusted data (network responses, the on-disk cache) must go through
 * {@link #validated} / {@link #fromJson}, which reject non-finite or
 * out-of-range temperatures and coordinates, unknown units, out-of-range
 * weather codes and implausible fetch timestamps. A value like {@code 1e999}
 * (which parses to Infinity) therefore never reaches the cache or the UI.
 */
public final class WeatherInfo {
    public static final int MAX_CITY_LENGTH = 64;
    /** How far fetchedAt may lie in the future (clock skew) before rejection. */
    static final long MAX_FUTURE_SKEW_MS = 5 * 60 * 1000L;
    private static final int MAX_CACHE_LENGTH = 4096;

    public final String city;
    public final double temp;
    public final String unit;
    public final int code;
    public final boolean isDay;
    public final long fetchedAt;

    public WeatherInfo(String city, double temp, String unit, int code, boolean isDay, long fetchedAt) {
        this.city = sanitizeCity(city);
        this.temp = temp;
        this.unit = isValidUnit(unit) ? unit : "°C";
        this.code = code;
        this.isDay = isDay;
        this.fetchedAt = fetchedAt;
    }

    public String description() {
        return WeatherCodes.describe(code);
    }

    public int icon() {
        return WeatherCodes.icon(code, isDay);
    }

    public String temperatureText() {
        if (!isValidTemperature(temp, unit)) return "--" + unit;
        return Math.round(temp) + unit;
    }

    /**
     * Builds a snapshot from untrusted values, or returns null if any value
     * is implausible. A fetchedAt slightly in the future is clamped to
     * {@code now} so it cannot extend the cache freshness window; one far in
     * the future is rejected so it cannot freeze the cache.
     */
    public static WeatherInfo validated(String city, double temp, String unit, int code,
                                        boolean isDay, long fetchedAt, long now) {
        if (!isValidUnit(unit) || !isValidTemperature(temp, unit)) return null;
        if (!isValidCode(code)) return null;
        if (fetchedAt <= 0 || fetchedAt > now + MAX_FUTURE_SKEW_MS) return null;
        return new WeatherInfo(city, temp, unit, code, isDay, Math.min(fetchedAt, now));
    }

    public static boolean isValidUnit(String unit) {
        return "°C".equals(unit) || "°F".equals(unit);
    }

    /** Finite and within recorded Earth-surface extremes for the unit. */
    public static boolean isValidTemperature(double temp, String unit) {
        if ((Double.isNaN(temp) || Double.isInfinite(temp))) return false;
        if ("°F".equals(unit)) return temp >= -130.0 && temp <= 140.0;
        if ("°C".equals(unit)) return temp >= -90.0 && temp <= 60.0;
        return false;
    }

    public static boolean isValidLatitude(double lat) {
        return (!Double.isNaN(lat) && !Double.isInfinite(lat)) && lat >= -90.0 && lat <= 90.0;
    }

    public static boolean isValidLongitude(double lon) {
        return (!Double.isNaN(lon) && !Double.isInfinite(lon)) && lon >= -180.0 && lon <= 180.0;
    }

    /** WMO weather interpretation codes are two-digit values. */
    public static boolean isValidCode(int code) {
        return code >= 0 && code <= 99;
    }

    /** Trims, collapses whitespace/control characters, and bounds length. */
    public static String sanitizeCity(String city) {
        if (city == null) return "";
        StringBuilder sb = new StringBuilder(Math.min(city.length(), MAX_CITY_LENGTH));
        boolean pendingSpace = false;
        for (int i = 0; i < city.length() && sb.length() < MAX_CITY_LENGTH; i++) {
            char c = city.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                pendingSpace = sb.length() > 0;
                continue;
            }
            if (pendingSpace) {
                if (sb.length() >= MAX_CITY_LENGTH - 1) break;
                sb.append(' ');
                pendingSpace = false;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public String toJson() {
        if (!isValidTemperature(temp, unit)) return "";
        try {
            JSONObject o = new JSONObject();
            o.put("city", city);
            o.put("temp", temp);
            o.put("unit", unit);
            o.put("code", code);
            o.put("isDay", isDay);
            o.put("fetchedAt", fetchedAt);
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static WeatherInfo fromJson(String raw) {
        return fromJson(raw, System.currentTimeMillis());
    }

    static WeatherInfo fromJson(String raw, long now) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_CACHE_LENGTH) return null;
        try {
            JSONObject o = new JSONObject(raw);
            Object cityValue = o.opt("city");
            Object unitValue = o.opt("unit");
            Object isDayValue = o.opt("isDay");
            if (cityValue != null && !(cityValue instanceof String)) return null;
            if (unitValue != null && !(unitValue instanceof String)) return null;
            if (isDayValue != null && !(isDayValue instanceof Boolean)) return null;
            Double temp = WeatherService.strictDouble(o.opt("temp"));
            Integer code = WeatherService.strictInt(o.opt("code"));
            Long fetchedAt = WeatherService.strictLong(o.opt("fetchedAt"));
            if (temp == null || code == null || fetchedAt == null) return null;
            return validated(
                    cityValue == null ? "" : (String) cityValue,
                    temp,
                    unitValue == null ? "°C" : (String) unitValue,
                    code,
                    isDayValue == null || (Boolean) isDayValue,
                    fetchedAt,
                    now);
        } catch (Exception e) {
            return null;
        }
    }
}
