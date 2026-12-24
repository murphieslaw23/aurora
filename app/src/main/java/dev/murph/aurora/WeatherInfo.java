package dev.murph.aurora;

import org.json.JSONObject;

/** Immutable current-weather snapshot with a small JSON cache format. */
public final class WeatherInfo {
    public final String city;
    public final double temp;
    public final String unit;
    public final int code;
    public final boolean isDay;
    public final long fetchedAt;

    public WeatherInfo(String city, double temp, String unit, int code, boolean isDay, long fetchedAt) {
        this.city = city == null ? "" : city;
        this.temp = temp;
        this.unit = unit == null ? "°C" : unit;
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
        return Math.round(temp) + unit;
    }

    public String toJson() {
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
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(raw);
            double temp = o.optDouble("temp", Double.NaN);
            long fetchedAt = o.optLong("fetchedAt", 0);
            if (Double.isNaN(temp) || fetchedAt <= 0 || !o.has("code")) return null;
            return new WeatherInfo(
                    o.optString("city", ""),
                    temp,
                    o.optString("unit", "°C"),
                    o.optInt("code", 0),
                    o.optBoolean("isDay", true),
                    fetchedAt);
        } catch (Exception e) {
            return null;
        }
    }
}
