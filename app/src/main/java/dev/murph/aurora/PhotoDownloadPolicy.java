package dev.murph.aurora;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.Locale;

/**
 * Validation and bounded-read rules for slideshow photo downloads. Pure Java.
 *
 * <p>Photos come from a fixed set of {@code images.unsplash.com} URLs, so the
 * download follows redirects manually and refuses to leave that host over
 * anything but HTTPS, requires an {@code image/*} content type (a captive
 * portal answering 200 with HTML must not be fed to the decoder or cached),
 * and caps both the transferred bytes and the decoded dimensions.
 */
final class PhotoDownloadPolicy {
    static final String ALLOWED_HOST = "images.unsplash.com";
    static final int MAX_REDIRECTS = 5;
    /** Decoded-dimension guards against decompression bombs / OOM. */
    static final int MAX_DECODE_EDGE_PX = 16384;
    static final long MAX_DECODE_PIXELS = 64L * 1024L * 1024L;
    private static final int MAX_CONSECUTIVE_ZERO_READS = 100;

    private PhotoDownloadPolicy() {}

    static boolean isAllowedUrl(URL url) {
        if (url == null) return false;
        if (!"https".equalsIgnoreCase(url.getProtocol())) return false;
        if (!ALLOWED_HOST.equalsIgnoreCase(url.getHost())) return false;
        if (url.getUserInfo() != null) return false;
        int port = url.getPort();
        return port == -1 || port == 443;
    }

    /** Resolves a redirect {@code Location} against the current URL, or null if not allowed. */
    static URL resolveRedirect(URL current, String location) {
        if (current == null || location == null || location.trim().isEmpty()) return null;
        try {
            URL next = new URL(current, location.trim());
            return isAllowedUrl(next) ? next : null;
        } catch (MalformedURLException e) {
            return null;
        }
    }

    static boolean isImageContentType(String contentType) {
        if (contentType == null) return false;
        String type = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return type.startsWith("image/") && type.length() > "image/".length();
    }

    static boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303
                || status == 307 || status == 308;
    }

    /** The photo itself is gone; skipping to the next one is the right move. */
    static boolean isSkipStatus(int status) {
        return status == 404 || status == 410;
    }

    static boolean isRateLimitStatus(int status) {
        return status == 429 || status == 503;
    }

    /**
     * Reads a stream fully, bounded by {@code maxBytes}.
     *
     * <p>A {@code read()} returning 0 is not EOF (the old loop treated it as
     * such and could truncate a photo); it is retried, but a stream that only
     * ever returns 0 fails instead of spinning the loader thread forever.
     * When the content length is known and within bounds the bytes are read
     * into a single exact-size array, avoiding a second full copy.
     *
     * @return the bytes, or null if empty or larger than {@code maxBytes}
     */
    static byte[] readBounded(InputStream in, int maxBytes, long contentLength)
            throws IOException {
        if (contentLength > maxBytes) return null;
        if (contentLength > 0) {
            byte[] data = new byte[(int) contentLength];
            int offset = 0;
            int zeroReads = 0;
            while (offset < data.length) {
                int n = in.read(data, offset, data.length - offset);
                if (n < 0) break;
                if (n == 0) {
                    if (++zeroReads > MAX_CONSECUTIVE_ZERO_READS) {
                        throw new IOException("stream made no progress");
                    }
                    continue;
                }
                zeroReads = 0;
                offset += n;
            }
            if (offset == 0) return null;
            return offset == data.length ? data : Arrays.copyOf(data, offset);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        byte[] buffer = new byte[8192];
        int zeroReads = 0;
        while (true) {
            int n = in.read(buffer);
            if (n < 0) break;
            if (n == 0) {
                if (++zeroReads > MAX_CONSECUTIVE_ZERO_READS) {
                    throw new IOException("stream made no progress");
                }
                continue;
            }
            zeroReads = 0;
            if (out.size() + n > maxBytes) return null;
            out.write(buffer, 0, n);
        }
        return out.size() == 0 ? null : out.toByteArray();
    }

    static boolean isDecodableBounds(int width, int height) {
        if (width <= 0 || height <= 0) return false;
        if (width > MAX_DECODE_EDGE_PX || height > MAX_DECODE_EDGE_PX) return false;
        return (long) width * (long) height <= MAX_DECODE_PIXELS;
    }

    /** Power-of-two sample size bringing the longest edge to at most {@code maxEdge}. */
    static int decodeSampleSize(int width, int height, int maxEdge) {
        int sample = 1;
        while (Math.max(width / sample, height / sample) > maxEdge) sample *= 2;
        return sample;
    }
}
