package dev.murph.aurora;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhotoCacheTest {
    private static PhotoCache<byte[]> cache(long maxBytes, int maxEntries) {
        return new PhotoCache<>(maxBytes, maxEntries, value -> value.length);
    }

    @Test
    public void evictsLeastRecentlyUsedOverByteBound() {
        PhotoCache<byte[]> c = cache(10, 100);
        assertTrue(c.put("a", new byte[4]));
        assertTrue(c.put("b", new byte[4]));
        assertTrue(c.put("c", new byte[4])); // 12 > 10: evicts a
        assertNull(c.get("a"));
        assertEquals(8L, c.sizeBytes());
        assertEquals(2, c.size());
    }

    @Test
    public void getRefreshesRecency() {
        PhotoCache<byte[]> c = cache(10, 100);
        c.put("a", new byte[4]);
        c.put("b", new byte[4]);
        assertArrayEquals(new byte[4], c.get("a")); // a now most-recent
        c.put("c", new byte[4]); // evicts b, not a
        assertNull(c.get("b"));
        assertArrayEquals(new byte[4], c.get("a"));
        assertArrayEquals(new byte[4], c.get("c"));
    }

    @Test
    public void entryCountBoundAlsoEvicts() {
        PhotoCache<byte[]> c = cache(1_000_000, 2);
        c.put("a", new byte[1]);
        c.put("b", new byte[1]);
        c.put("c", new byte[1]);
        assertNull(c.get("a"));
        assertEquals(2, c.size());
    }

    @Test
    public void oversizedEntryIsNotStoredAndDoesNotFlushCache() {
        PhotoCache<byte[]> c = cache(10, 100);
        c.put("a", new byte[4]);
        assertFalse(c.put("huge", new byte[11]));
        assertNull(c.get("huge"));
        assertArrayEquals(new byte[4], c.get("a"));
        assertEquals(4L, c.sizeBytes());
    }

    @Test
    public void replacingKeyAdjustsByteCount() {
        PhotoCache<byte[]> c = cache(10, 100);
        c.put("a", new byte[6]);
        c.put("a", new byte[3]);
        assertEquals(3L, c.sizeBytes());
        assertEquals(1, c.size());
        c.put("b", new byte[7]);
        assertEquals(10L, c.sizeBytes());
        assertArrayEquals(new byte[3], c.get("a"));
    }

    @Test
    public void removeAndClearReleaseBytes() {
        PhotoCache<byte[]> c = cache(100, 100);
        c.put("a", new byte[5]);
        c.put("b", new byte[5]);
        c.remove("a");
        assertNull(c.get("a"));
        assertEquals(5L, c.sizeBytes());
        c.clear();
        assertEquals(0L, c.sizeBytes());
        assertEquals(0, c.size());
        assertNull(c.get("b"));
    }

    @Test
    public void fullRotationFitsInProductionBound() {
        // 18 photos at a generous 800 KiB of JPEG each must fit the bound the
        // controller uses, so a full cycle is served without re-downloading.
        PhotoCache<byte[]> c = cache(SlideshowController.CACHE_MAX_BYTES,
                SlideshowController.CACHE_MAX_ENTRIES);
        for (int i = 0; i < 18; i++) {
            assertTrue(c.put("photo-" + i, new byte[800 * 1024]));
        }
        assertEquals(18, c.size());
        for (int i = 0; i < 18; i++) {
            assertTrue(c.get("photo-" + i) != null);
        }
    }
}
