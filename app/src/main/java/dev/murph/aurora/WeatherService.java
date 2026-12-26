package dev.murph.aurora;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Current weather without a location permission: approximate city from the
 * network address (ipwho.is) and current conditions from Open-Meteo.
 *
 * <p>Hardening: responses are size-bounded, redirects are followed manually
 * only to the expected HTTPS host, JSON values are type-checked strictly
 * (a null or string weather_code never becomes 0/"Clear"), and all values
 * pass {@link WeatherInfo#validated} before they can replace the cache.
 * Repeated loads join the in-flight fetch, callbacks (cache included) are
 * delivered on the main thread, and nothing is delivered or written after
 * {@link #close()}. A stale fetch never overwrites a newer cache entry.
 */
final class WeatherService {
    interface Callback {
        void onWeather(WeatherInfo info);
    }

    interface ErrorCallback {
        void onError(Exception error);
    }

    private static final String CACHE_KEY = "weather_cache";
    private static final long MAX_AGE_MS = 30 * 60 * 1000L;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final int MAX_REDIRECTS = 3;
    private static final String GEO_HOST = "ipwho.is";
    private static final String FORECAST_HOST = "api.open-meteo.com";

    private static final class Pending {
        final Callback callback;
        final ErrorCallback errorCallback;

        Pending(Callback callback, ErrorCallback errorCallback) {
            this.callback = callback;
            this.errorCallback = errorCallback;
        }
    }

    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LoadCoordinator<Pending> coordinator = new LoadCoordinator<>();
    /** Serializes cache read-compare-write across instances in this process. */
    private static final Object CACHE_WRITE_LOCK = new Object();
    private final Object cacheLock = new Object();
    private boolean closed; // guarded by cacheLock

    WeatherService(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(AppPrefs.PREFS, Context.MODE_PRIVATE);
    }

    /** Delivers a cached value right away when available; refreshes if older than 30 minutes. */
    void load(Callback callback) {
        load(callback, null);
    }

    void load(Callback callback, ErrorCallback errorCallback) {
        if (callback == null) return;
        if (coordinator.isClosed()) {
            postError(errorCallback, new IllegalStateException("WeatherService is closed"), true);
            return;
        }
        WeatherInfo cached = readCache();
        if (cached != null) {
            main.post(() -> {
                if (!coordinator.isClosed()) callback.onWeather(cached);
            });
            long age = System.currentTimeMillis() - cached.fetchedAt;
            if (age >= 0 && age < MAX_AGE_MS) return;
        }
        Pending pending = new Pending(callback, errorCallback);
        final int token = coordinator.beginCurrent(pending);
        if (token < 0) {
            postError(errorCallback, new IllegalStateException("WeatherService is closed"), true);
            return;
        }
        if (token == 0) return; // joined the in-flight fetch
        try {
            executor.execute(() -> runFetch(token));
        } catch (RejectedExecutionException e) {
            // Executor shut down concurrently with close(): fail the waiters
            // that are still registered instead of throwing to the caller.
            List<Pending> waiters = coordinator.complete(token).callbacks;
            for (Pending waiter : waiters) postError(waiter.errorCallback, e, false);
        }
    }

    void close() {
        synchronized (cacheLock) {
            closed = true;
        }
        coordinator.close();
        executor.shutdownNow();
    }

    private void runFetch(int token) {
        WeatherInfo fresh = null;
        Exception failure = null;
        try {
            fresh = fetch();
            if (fresh == null) failure = new Exception("Weather fetch failed or was invalid");
        } catch (Exception e) {
            failure = e;
        }
        List<Pending> waiters = coordinator.complete(token).callbacks;
        if (waiters.isEmpty()) return; // closed or superseded: no write, no delivery
        if (fresh == null) {
            for (Pending waiter : waiters) postError(waiter.errorCallback, failure, false);
            return;
        }
        WeatherInfo toDeliver = writeCacheIfNewer(fresh);
        if (toDeliver == null) return; // closed while fetching
        main.post(() -> {
            if (coordinator.isClosed()) return;
            for (Pending waiter : waiters) waiter.callback.onWeather(toDeliver);
        });
    }

    private void postError(ErrorCallback errorCallback, Exception error, boolean evenIfClosed) {
        if (errorCallback == null) return;
        main.post(() -> {
            if (evenIfClosed || !coordinator.isClosed()) errorCallback.onError(error);
        });
    }

    private WeatherInfo readCache() {
        String raw;
        try {
            raw = prefs.getString(CACHE_KEY, null);
        } catch (ClassCastException e) {
            return null; // wrong-typed cache value behaves as no cache
        }
        return WeatherInfo.fromJson(raw);
    }

    /**
     * Writes {@code fresh} unless a newer entry is already cached (e.g.
     * written by another instance while this fetch was in flight).
     *
     * @return the entry to deliver, or null if closed before the write
     */
    private WeatherInfo writeCacheIfNewer(WeatherInfo fresh) {
        synchronized (CACHE_WRITE_LOCK) {
            synchronized (cacheLock) {
                if (closed) return null;
            }
            WeatherInfo existing = readCache();
            if (!shouldReplaceCache(existing, fresh)) return existing;
            String json = fresh.toJson();
            if (!json.isEmpty()) {
                prefs.edit().putString(CACHE_KEY, json).apply();
            }
            return fresh;
        }
    }

    static boolean shouldReplaceCache(WeatherInfo existing, WeatherInfo fresh) {
        if (fresh == null) return false;
        return existing == null || fresh.fetchedAt >= existing.fetchedAt;
    }

    // -- strict JSON value extraction (org.json opt* coerces strings/null) --

    /** The value as a finite double, only if it is actually a JSON number. */
    static Double strictDouble(Object value) {
        if (!(value instanceof Number)) return null;
        double d = ((Number) value).doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) return null;
        return d;
    }

    /** The value as an int, only if it is an integral JSON number. */
    static Integer strictInt(Object value) {
        Long l = strictLong(value);
        if (l == null || l < Integer.MIN_VALUE || l > Integer.MAX_VALUE) return null;
        return l.intValue();
    }

    static Long strictLong(Object value) {
        if (!(value instanceof Number)) return null;
        double d = ((Number) value).doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d) || d != Math.floor(d)) return null;
        if (d < Long.MIN_VALUE || d > Long.MAX_VALUE) return null;
        return ((Number) value).longValue();
    }

    // -- HTTP with bounded body and validated redirects --

    static boolean isAllowedUrl(String urlString, String expectedHost) {
        if (urlString == null || expectedHost == null) return false;
        try {
            return isAllowedUrl(new URL(urlString), expectedHost);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isAllowedUrl(URL url, String expectedHost) {
        return "https".equals(url.getProtocol())
                && expectedHost.equalsIgnoreCase(url.getHost())
                && url.getUserInfo() == null
                && (url.getPort() == -1 || url.getPort() == 443);
    }

    static boolean isAllowedRedirect(String location, URL base, String expectedHost) {
        if (location == null || location.isEmpty() || base == null) return false;
        try {
            return isAllowedUrl(new URL(base, location), expectedHost);
        } catch (Exception e) {
            return false;
        }
    }

    private static String get(String urlString, String expectedHost) throws Exception {
        URL url = new URL(urlString);
        if (!isAllowedUrl(url, expectedHost)) return null;
        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "AuroraLauncher/2.0 (Android)");
                conn.setRequestProperty("Accept", "application/json");
                int status = conn.getResponseCode();
                if (status == HttpURLConnection.HTTP_MOVED_PERM
                        || status == HttpURLConnection.HTTP_MOVED_TEMP
                        || status == HttpURLConnection.HTTP_SEE_OTHER
                        || status == 307 || status == 308) {
                    String location = conn.getHeaderField("Location");
                    if (!isAllowedRedirect(location, url, expectedHost)) return null;
                    url = new URL(url, location);
                    continue;
                }
                if (status != HttpURLConnection.HTTP_OK) return null;
                if (conn.getContentLength() > MAX_RESPONSE_BYTES) return null;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (out.size() + read > MAX_RESPONSE_BYTES) return null;
                        out.write(buffer, 0, read);
                    }
                    return new String(out.toByteArray(), StandardCharsets.UTF_8);
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null; // too many redirects
    }

    private static WeatherInfo fetch() {
        try {
            String geoRaw = get("https://" + GEO_HOST
                    + "/?fields=success,city,country,latitude,longitude", GEO_HOST);
            if (geoRaw == null) return null;
            JSONObject geo = new JSONObject(geoRaw);
            Object success = geo.opt("success");
            if (!(success instanceof Boolean) || !((Boolean) success)) return null;
            Double lat = strictDouble(geo.opt("latitude"));
            Double lon = strictDouble(geo.opt("longitude"));
            if (lat == null || lon == null
                    || !WeatherInfo.isValidLatitude(lat)
                    || !WeatherInfo.isValidLongitude(lon)) return null;
            Object cityValue = geo.opt("city");
            Object countryValue = geo.opt("country");
            if (cityValue != null && !(cityValue instanceof String)) return null;
            if (countryValue != null && !(countryValue instanceof String)) return null;
            String city = cityValue == null ? "" : (String) cityValue;
            boolean us = "United States".equalsIgnoreCase(
                    countryValue == null ? "" : (String) countryValue);
            String raw = get(String.format(Locale.US,
                    "https://" + FORECAST_HOST + "/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,weather_code,is_day&timezone=auto"
                            + "&temperature_unit=" + (us ? "fahrenheit" : "celsius"),
                    lat, lon), FORECAST_HOST);
            if (raw == null) return null;
            JSONObject json = new JSONObject(raw);
            Object currentValue = json.opt("current");
            if (!(currentValue instanceof JSONObject)) return null;
            JSONObject current = (JSONObject) currentValue;
            Double temp = strictDouble(current.opt("temperature_2m"));
            Integer code = strictInt(current.opt("weather_code"));
            if (temp == null || code == null) return null;
            boolean isDay = true;
            Object isDayValue = current.opt("is_day");
            if (isDayValue != null) {
                Integer isDayInt = strictInt(isDayValue);
                if (isDayInt == null || (isDayInt != 0 && isDayInt != 1)) return null;
                isDay = isDayInt == 1;
            }
            long now = System.currentTimeMillis();
            return WeatherInfo.validated(city, temp, us ? "°F" : "°C", code, isDay, now, now);
        } catch (Exception e) {
            return null;
        }
    }
}
