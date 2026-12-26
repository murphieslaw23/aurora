package dev.murph.aurora;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class PhotoDownloadPolicyTest {
    @Test
    public void onlyHttpsUnsplashImageHostIsAllowed() throws Exception {
        assertTrue(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://images.unsplash.com/photo-1?fm=jpg")));
        assertTrue(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://IMAGES.UNSPLASH.COM/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(
                new URL("http://images.unsplash.com/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://evil.example/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://images.unsplash.com.evil.example/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://images.unsplash.com@evil.example/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(
                new URL("https://images.unsplash.com:8443/photo-1")));
        assertFalse(PhotoDownloadPolicy.isAllowedUrl(null));
    }

    @Test
    public void redirectsMustStayOnAllowedHost() throws Exception {
        URL current = new URL("https://images.unsplash.com/photo-1");
        assertEquals("https://images.unsplash.com/photo-2",
                PhotoDownloadPolicy.resolveRedirect(current, "/photo-2").toString());
        assertEquals("https://images.unsplash.com/photo-2",
                PhotoDownloadPolicy.resolveRedirect(
                        current, "https://images.unsplash.com/photo-2").toString());
        assertNull(PhotoDownloadPolicy.resolveRedirect(current, "https://evil.example/x"));
        assertNull(PhotoDownloadPolicy.resolveRedirect(current, "http://images.unsplash.com/x"));
        assertNull(PhotoDownloadPolicy.resolveRedirect(current, null));
        assertNull(PhotoDownloadPolicy.resolveRedirect(current, ""));
        // A malformed absolute URL is treated as a relative path and so can
        // only ever land back on the allowed host.
        assertEquals("images.unsplash.com",
                PhotoDownloadPolicy.resolveRedirect(current, "ht!tp://[bad").getHost());
    }

    @Test
    public void contentTypeMustBeImage() {
        assertTrue(PhotoDownloadPolicy.isImageContentType("image/jpeg"));
        assertTrue(PhotoDownloadPolicy.isImageContentType("image/webp; charset=binary"));
        assertTrue(PhotoDownloadPolicy.isImageContentType(" IMAGE/PNG "));
        assertFalse(PhotoDownloadPolicy.isImageContentType("text/html"));
        assertFalse(PhotoDownloadPolicy.isImageContentType("application/octet-stream"));
        assertFalse(PhotoDownloadPolicy.isImageContentType("image/"));
        assertFalse(PhotoDownloadPolicy.isImageContentType(null));
        assertFalse(PhotoDownloadPolicy.isImageContentType(""));
    }

    @Test
    public void statusClassification() {
        assertTrue(PhotoDownloadPolicy.isRedirectStatus(301));
        assertTrue(PhotoDownloadPolicy.isRedirectStatus(308));
        assertFalse(PhotoDownloadPolicy.isRedirectStatus(200));
        assertFalse(PhotoDownloadPolicy.isRedirectStatus(304));
        assertTrue(PhotoDownloadPolicy.isSkipStatus(404));
        assertTrue(PhotoDownloadPolicy.isSkipStatus(410));
        assertFalse(PhotoDownloadPolicy.isSkipStatus(500));
        assertTrue(PhotoDownloadPolicy.isRateLimitStatus(429));
        assertTrue(PhotoDownloadPolicy.isRateLimitStatus(503));
        assertFalse(PhotoDownloadPolicy.isRateLimitStatus(404));
    }

    @Test
    public void readBoundedReadsExactContentLength() throws Exception {
        byte[] data = "hello photo".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(data, PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(data), 1024, data.length));
    }

    @Test
    public void readBoundedReadsUnknownLengthAndShortStreams() throws Exception {
        byte[] data = new byte[20000];
        Arrays.fill(data, (byte) 7);
        assertArrayEquals(data, PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(data), 30000, -1));
        // Declared length longer than the stream: return what arrived, trimmed.
        assertArrayEquals(new byte[]{1, 2, 3}, PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(new byte[]{1, 2, 3}), 1024, 100));
    }

    @Test
    public void readBoundedRejectsOversizedAndEmpty() throws Exception {
        assertNull(PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(new byte[2048]), 1024, 2048));
        assertNull(PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(new byte[2048]), 1024, -1));
        assertNull(PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(new byte[0]), 1024, 0));
        assertNull(PhotoDownloadPolicy.readBounded(
                new ByteArrayInputStream(new byte[0]), 1024, -1));
    }

    @Test
    public void readBoundedDoesNotTreatZeroReadAsEof() throws Exception {
        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(data, PhotoDownloadPolicy.readBounded(zeroFirst(data), 1024, -1));
        assertArrayEquals(data,
                PhotoDownloadPolicy.readBounded(zeroFirst(data), 1024, data.length));
    }

    private static InputStream zeroFirst(byte[] data) {
        return new InputStream() {
            private int calls;
            private int pos;

            @Override
            public int read(byte[] b, int off, int len) {
                calls++;
                if (calls <= 3) return 0; // pathological but must not end the read
                if (pos >= data.length) return -1;
                int n = Math.min(len, data.length - pos);
                System.arraycopy(data, pos, b, off, n);
                pos += n;
                return n;
            }

            @Override
            public int read() {
                return pos < data.length ? data[pos++] : -1;
            }
        };
    }

    @Test
    public void readBoundedGivesUpOnEndlessZeroReads() throws Exception {
        InputStream alwaysZero = new InputStream() {
            @Override
            public int read(byte[] b, int off, int len) {
                return 0;
            }

            @Override
            public int read() {
                return 0;
            }
        };
        try {
            PhotoDownloadPolicy.readBounded(alwaysZero, 1024, -1);
            org.junit.Assert.fail("expected IOException");
        } catch (IOException expected) {
            // Bounded: a broken stream must not spin the loader forever.
        }
    }

    @Test
    public void decodeBoundsAndSampleSize() {
        assertTrue(PhotoDownloadPolicy.isDecodableBounds(1600, 900));
        assertFalse(PhotoDownloadPolicy.isDecodableBounds(0, 900));
        assertFalse(PhotoDownloadPolicy.isDecodableBounds(1600, -1));
        assertFalse(PhotoDownloadPolicy.isDecodableBounds(20000, 100));
        assertFalse(PhotoDownloadPolicy.isDecodableBounds(9000, 9000)); // pixel cap
        assertEquals(1, PhotoDownloadPolicy.decodeSampleSize(1600, 900, 1600));
        assertEquals(2, PhotoDownloadPolicy.decodeSampleSize(3200, 1800, 1600));
        assertEquals(4, PhotoDownloadPolicy.decodeSampleSize(6400, 900, 1600));
        assertEquals(1, PhotoDownloadPolicy.decodeSampleSize(800, 600, 1600));
    }
}
