package dev.murph.aurora;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Current weather without a location permission: approximate city from the
 * network address (ipwho.is) and current conditions from Open-Meteo.
 */
final class WeatherService {
    interface Callback {
        void onWeather(WeatherInfo info);
    }

    private static final String CACHE_KEY = "weather_cache";
    private static final long MAX_AGE_MS = 30 * 60 * 1000L;

    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger generation = new AtomicInteger();

    WeatherService(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(AppPrefs.PREFS, Context.MODE_PRIVATE);
    }

    /** Delivers a cached value right away when available; refreshes if older than 30 minutes. */
    void load(Callback callback) {
        WeatherInfo cached = readCache();
        if (cached != null) callback.onWeather(cached);
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < MAX_AGE_MS) return;
        final int gen = generation.incrementAndGet();
        executor.execute(() -> {
            WeatherInfo fresh = fetch();
            if (fresh == null) return;
            writeCache(fresh);
            main.post(() -> {
                if (gen == generation.get()) callback.onWeather(fresh);
            });
        });
    }

    void close() {
        generation.incrementAndGet();
        executor.shutdownNow();
    }

    private WeatherInfo readCache() {
        return WeatherInfo.fromJson(prefs.getString(CACHE_KEY, null));
    }

    private void writeCache(WeatherInfo info) {
        prefs.edit().putString(CACHE_KEY, info.toJson()).apply();
    }

    private static String get(String urlString) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "AuroraLauncher/2.0 (Android)");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            StringBuilder sb = new StringBuilder();
            try (InputStream in = conn.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static WeatherInfo fetch() {
        try {
            String geoRaw = get("https://ipwho.is/?fields=success,city,country,latitude,longitude");
            if (geoRaw == null) return null;
            JSONObject geo = new JSONObject(geoRaw);
            if (!geo.optBoolean("success", false)) return null;
            double lat = geo.optDouble("latitude", Double.NaN);
            double lon = geo.optDouble("longitude", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            String city = geo.optString("city", "");
            String country = geo.optString("country", "");
            boolean us = "United States".equalsIgnoreCase(country);
            String raw = get(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,weather_code,is_day&timezone=auto"
                            + "&temperature_unit=" + (us ? "fahrenheit" : "celsius"),
                    lat, lon));
            if (raw == null) return null;
            JSONObject json = new JSONObject(raw);
            JSONObject current = json.optJSONObject("current");
            if (current == null) return null;
            double temp = current.optDouble("temperature_2m", Double.NaN);
            if (Double.isNaN(temp) || !current.has("weather_code")) return null;
            int code = current.optInt("weather_code", 0);
            boolean isDay = current.optInt("is_day", 1) == 1;
            return new WeatherInfo(city, temp, us ? "°F" : "°C", code, isDay, System.currentTimeMillis());
        } catch (Exception e) {
            return null;
        }
    }
}
