package dev.murph.aurora;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.LinearInterpolator;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loads and rotates the Unsplash photos for the home slideshow.
 *
 * <p>Bitmap ownership contract: the controller owns the decoded
 * {@code current} and {@code previous} bitmaps and is the only code that
 * recycles them (when they leave those slots, or on {@link #close()}).
 * {@link SlideshowView} only borrows the references for drawing and must
 * never recycle them. The photo cache owns the compressed bytes it holds;
 * a decoded bitmap is a fresh copy, so cache eviction can never invalidate
 * a bitmap on screen.
 *
 * <p>Memory bound: the cache holds at most {@link #CACHE_MAX_BYTES} of
 * compressed JPEG (all 18 photos at a few hundred KiB each fit comfortably,
 * so a full rotation cycle is served without re-downloading), plus the two
 * decoded bitmaps (1600x900 RGB_565 is ~2.9 MB each).
 *
 * <p>Threading: {@code running}/{@code generation} are written on the main
 * thread and read on the loader thread, hence volatile. Everything else is
 * main-thread only, except the cache and the in-flight connection, which are
 * safe to touch from both.
 */
final class SlideshowController {
    interface Listener {
        void onCategory(String category);
    }

    static final int CACHE_MAX_BYTES = 16 * 1024 * 1024;
    static final int CACHE_MAX_ENTRIES = 32;

    private static final long SHOW_MS = 14000L;
    private static final long FADE_MS = 1200L;
    private static final int MAX_FETCH_BYTES = 6 * 1024 * 1024;
    private static final int MAX_DECODE_EDGE = 1600;

    private final SlideshowView view;
    private final Listener listener;
    private final List<PhotoSource.Photo> photos = PhotoSource.rotation();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final PhotoCache<byte[]> cache =
            new PhotoCache<>(CACHE_MAX_BYTES, CACHE_MAX_ENTRIES, bytes -> bytes.length);
    private final Random jitterRandom = new Random();
    private final Runnable advance = () -> requestNext(true);
    private int nextIndex;
    private int consecutiveFailures;
    private volatile int generation;
    private volatile boolean running;
    private boolean closed;
    private Bitmap current;
    private Bitmap previous;
    private ValueAnimator fadeAnimator;
    /** Connection of the in-flight download, so stop()/close() can abort it. */
    private volatile HttpURLConnection activeConnection;

    SlideshowController(SlideshowView view, Listener listener) {
        this.view = view;
        this.listener = listener;
    }

    void start() {
        if (closed || running) return;
        running = true;
        // A fresh start retries promptly instead of inheriting an old backoff.
        consecutiveFailures = 0;
        if (current != null) {
            // Keep the photo that was visible on pause; move on after the normal interval.
            handler.removeCallbacks(advance);
            handler.postDelayed(advance, SHOW_MS);
        } else {
            requestNext(false);
        }
    }

    void stop() {
        running = false;
        generation++;
        handler.removeCallbacksAndMessages(null);
        cancelFade();
        // Abort an in-flight download so it cannot block the single loader
        // thread (and with it the first load after the next start()).
        HttpURLConnection conn = activeConnection;
        if (conn != null) conn.disconnect();
        // Hold the current photo while paused; do not reset to the fallback sky.
        if (previous != null && previous != current) recycle(previous);
        previous = null;
        if (current != null && !current.isRecycled()) view.setBitmaps(null, current, 1f);
    }

    void close() {
        stop();
        closed = true;
        loader.shutdownNow();
        cache.clear();
        recycle(current);
        recycle(previous);
        current = null;
        previous = null;
        view.clear();
    }

    private void requestNext(final boolean animate) {
        if (!running || photos.isEmpty()) return;
        final int gen = ++generation;
        final PhotoSource.Photo photo = photos.get(nextIndex);
        nextIndex = (nextIndex + 1) % photos.size();
        loader.execute(() -> {
            // Queued behind a download that stop() aborted, or superseded:
            // do not even start fetching for a stale generation.
            if (!running || gen != generation) return;
            final FetchResult result = fetch(photo.url, gen);
            handler.post(() -> {
                if (!running || gen != generation) {
                    recycle(result.bitmap);
                    return;
                }
                if (result.bitmap == null) {
                    consecutiveFailures++;
                    long delay = RetryBackoff.delayMs(result.failure,
                            consecutiveFailures, result.retryAfterMs,
                            jitterRandom.nextDouble());
                    handler.removeCallbacks(advance);
                    handler.postDelayed(advance, delay);
                    return;
                }
                consecutiveFailures = 0;
                show(result.bitmap, photo.category, animate);
            });
        });
    }

    private void show(final Bitmap bitmap, String category, boolean animate) {
        // A fade from a previous show() must not write fade values or recycle
        // bitmaps that this show() is about to put on screen.
        cancelFade();
        Bitmap oldPrevious = previous;
        if (oldPrevious != null && oldPrevious != current) recycle(oldPrevious);
        previous = animate ? current : null;
        if (!animate && current != null && current != bitmap) recycle(current);
        current = bitmap;
        if (!animate) {
            view.setBitmaps(null, current, 1f);
        } else {
            view.setBitmaps(previous, current, 0f);
            final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            fadeAnimator = animator;
            animator.setDuration(FADE_MS);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                if (fadeAnimator == animator) {
                    view.setFade((float) a.getAnimatedValue());
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    // Identity guard: a superseded/cancelled fade must not
                    // recycle the bitmaps of the fade that replaced it.
                    if (fadeAnimator != animator) return;
                    fadeAnimator = null;
                    if (!running) return;
                    Bitmap old = previous;
                    previous = null;
                    if (old != null && old != current) recycle(old);
                    view.setBitmaps(null, current, 1f);
                }
            });
            animator.start();
        }
        // Schedule rotation before notifying, and isolate the listener: a
        // throwing listener must not stop the slideshow.
        handler.removeCallbacks(advance);
        handler.postDelayed(advance, SHOW_MS);
        if (listener != null) {
            try {
                listener.onCategory(category);
            } catch (RuntimeException ignored) {
                // Rotation is already scheduled; a broken listener is not fatal.
            }
        }
    }

    private void cancelFade() {
        if (fadeAnimator == null) return;
        ValueAnimator animator = fadeAnimator;
        fadeAnimator = null;
        animator.removeAllUpdateListeners();
        animator.removeAllListeners();
        animator.cancel();
    }

    private static void recycle(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
    }

    /** Outcome of one load attempt: a bitmap, or how the failure should be retried. */
    private static final class FetchResult {
        final Bitmap bitmap;
        /** Compressed bytes behind {@link #bitmap} when freshly downloaded, else null. */
        final byte[] bytes;
        final RetryBackoff.FailureKind failure;
        final long retryAfterMs;

        private FetchResult(Bitmap bitmap, byte[] bytes,
                            RetryBackoff.FailureKind failure, long retryAfterMs) {
            this.bitmap = bitmap;
            this.bytes = bytes;
            this.failure = failure;
            this.retryAfterMs = retryAfterMs;
        }

        static FetchResult success(Bitmap bitmap, byte[] bytes) {
            return new FetchResult(bitmap, bytes, null, -1L);
        }

        static FetchResult failed(RetryBackoff.FailureKind failure) {
            return new FetchResult(null, null, failure, -1L);
        }

        static FetchResult rateLimited(long retryAfterMs) {
            return new FetchResult(null, null,
                    RetryBackoff.FailureKind.RATE_LIMITED, retryAfterMs);
        }
    }

    /** Cache-first load: decode cached bytes, otherwise download, decode, then cache. */
    private FetchResult fetch(String urlString, int gen) {
        byte[] cached = cache.get(urlString);
        if (cached != null) {
            Bitmap bitmap = decode(cached);
            if (bitmap != null) return FetchResult.success(bitmap, null);
            cache.remove(urlString); // Corrupt entry: drop it and fetch fresh below.
        }
        FetchResult downloaded = download(urlString, gen);
        // Only bytes that decoded successfully enter the cache.
        if (downloaded.bitmap != null && downloaded.bytes != null) {
            cache.put(urlString, downloaded.bytes);
        }
        return downloaded;
    }

    private FetchResult download(String urlString, int gen) {
        URL url;
        try {
            url = new URL(urlString);
        } catch (IOException e) {
            return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
        }
        if (!PhotoDownloadPolicy.isAllowedUrl(url)) {
            return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
        }
        for (int redirects = 0; ; redirects++) {
            if (gen != generation) {
                // stop()/a newer request superseded us; free the loader thread.
                return FetchResult.failed(RetryBackoff.FailureKind.NETWORK);
            }
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) url.openConnection();
                activeConnection = conn;
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                // Redirects are followed manually so every hop is validated.
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("User-Agent", "AuroraLauncher/2.0 (Android)");
                conn.setRequestProperty("Accept", "image/*");
                if (gen != generation) {
                    return FetchResult.failed(RetryBackoff.FailureKind.NETWORK);
                }
                int status = conn.getResponseCode();
                if (PhotoDownloadPolicy.isRedirectStatus(status)) {
                    if (redirects >= PhotoDownloadPolicy.MAX_REDIRECTS) {
                        return FetchResult.failed(RetryBackoff.FailureKind.NETWORK);
                    }
                    URL next = PhotoDownloadPolicy.resolveRedirect(
                            url, conn.getHeaderField("Location"));
                    if (next == null) {
                        // Redirect off the expected host (or downgrade to http).
                        return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
                    }
                    url = next;
                    continue;
                }
                long retryAfterMs = RetryBackoff.parseRetryAfterMs(
                        conn.getHeaderField("Retry-After"), System.currentTimeMillis());
                if (PhotoDownloadPolicy.isRateLimitStatus(status) || retryAfterMs > 0) {
                    // Honor Retry-After on any error status that carries one.
                    return FetchResult.rateLimited(retryAfterMs);
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    return FetchResult.failed(PhotoDownloadPolicy.isSkipStatus(status)
                            ? RetryBackoff.FailureKind.SKIP_PHOTO
                            : RetryBackoff.FailureKind.NETWORK);
                }
                if (!PhotoDownloadPolicy.isImageContentType(conn.getContentType())) {
                    return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
                }
                byte[] data;
                try (InputStream in = conn.getInputStream()) {
                    data = PhotoDownloadPolicy.readBounded(
                            // getContentLength(), not ...Long(): the latter is API 24+, minSdk is 23.
                            in, MAX_FETCH_BYTES, conn.getContentLength());
                }
                if (data == null) {
                    return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
                }
                Bitmap bitmap = decode(data);
                if (bitmap == null) {
                    return FetchResult.failed(RetryBackoff.FailureKind.SKIP_PHOTO);
                }
                return FetchResult.success(bitmap, data);
            } catch (IOException e) {
                return FetchResult.failed(RetryBackoff.FailureKind.NETWORK);
            } catch (OutOfMemoryError e) {
                return FetchResult.failed(RetryBackoff.FailureKind.NETWORK);
            } finally {
                if (activeConnection == conn) activeConnection = null;
                if (conn != null) conn.disconnect();
            }
        }
    }

    private static Bitmap decode(byte[] data) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (!PhotoDownloadPolicy.isDecodableBounds(bounds.outWidth, bounds.outHeight)) {
                return null;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = PhotoDownloadPolicy.decodeSampleSize(
                    bounds.outWidth, bounds.outHeight, MAX_DECODE_EDGE);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            return bitmap != null && !bitmap.isRecycled() ? bitmap : null;
        } catch (OutOfMemoryError e) {
            return null;
        }
    }
}
