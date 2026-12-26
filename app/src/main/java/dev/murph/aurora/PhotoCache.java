package dev.murph.aurora;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded LRU cache for slideshow photo bytes. Pure Java, thread-safe.
 *
 * <p>The controller caches the <em>compressed</em> image bytes, not decoded
 * bitmaps: 18 photos at 1600x900 RGB_565 would be ~52 MB decoded, while the
 * JPEGs are a few hundred KiB each. The byte bound is the hard memory limit
 * (plus one decoded current/previous bitmap pair owned by the controller);
 * the entry bound is a second guard so many tiny entries cannot accumulate.
 *
 * <p>Ownership: the cache owns the values it holds. Callers must not mutate a
 * value after putting it, and must not retain a value after it may have been
 * evicted except as a short-lived local reference. Eviction simply drops the
 * reference; values need no explicit release (byte arrays).
 */
final class PhotoCache<V> {
    interface Sizer<V> {
        long sizeOf(V value);
    }

    private final long maxBytes;
    private final int maxEntries;
    private final Sizer<V> sizer;
    // Access-order map: iteration order is least- to most-recently used.
    private final LinkedHashMap<String, V> entries =
            new LinkedHashMap<>(16, 0.75f, true);
    private long sizeBytes;

    PhotoCache(long maxBytes, int maxEntries, Sizer<V> sizer) {
        this.maxBytes = maxBytes;
        this.maxEntries = maxEntries;
        this.sizer = sizer;
    }

    synchronized V get(String key) {
        return entries.get(key);
    }

    /**
     * Stores {@code value}, evicting least-recently-used entries until both
     * bounds hold. A single value larger than the byte bound is not stored
     * (and does not flush the existing cache).
     *
     * @return true if stored
     */
    synchronized boolean put(String key, V value) {
        long valueBytes = sizer.sizeOf(value);
        if (valueBytes < 0 || valueBytes > maxBytes || maxEntries <= 0) return false;
        V replaced = entries.put(key, value);
        sizeBytes += valueBytes - (replaced == null ? 0 : sizer.sizeOf(replaced));
        Iterator<Map.Entry<String, V>> it = entries.entrySet().iterator();
        while ((sizeBytes > maxBytes || entries.size() > maxEntries) && it.hasNext()) {
            Map.Entry<String, V> eldest = it.next();
            // The just-put entry is most-recently used, so it is evicted last;
            // it fits by the check above, so the loop ends before reaching it.
            sizeBytes -= sizer.sizeOf(eldest.getValue());
            it.remove();
        }
        return entries.containsKey(key);
    }

    synchronized void remove(String key) {
        V removed = entries.remove(key);
        if (removed != null) sizeBytes -= sizer.sizeOf(removed);
    }

    synchronized void clear() {
        entries.clear();
        sizeBytes = 0;
    }

    synchronized long sizeBytes() {
        return sizeBytes;
    }

    synchronized int size() {
        return entries.size();
    }
}
