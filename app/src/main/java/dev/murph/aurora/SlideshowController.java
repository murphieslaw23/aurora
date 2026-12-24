package dev.murph.aurora;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.LinearInterpolator;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads and rotates the Unsplash photos for the home slideshow. */
final class SlideshowController {
    interface Listener {
        void onCategory(String category);
    }

    private static final long SHOW_MS = 14000L;
    private static final long RETRY_MS = 4000L;
    private static final long FADE_MS = 1200L;
    private static final int MAX_FETCH_BYTES = 6 * 1024 * 1024;
    private static final int MAX_DECODE_EDGE = 1600;

    private final SlideshowView view;
    private final Listener listener;
    private final List<PhotoSource.Photo> photos = PhotoSource.rotation();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Runnable advance = () -> requestNext(true);
    private int nextIndex;
    private int generation;
    private boolean running;
    private boolean closed;
    private Bitmap current;
    private Bitmap previous;
    private ValueAnimator fadeAnimator;

    SlideshowController(SlideshowView view, Listener listener) {
        this.view = view;
        this.listener = listener;
    }

    void start() {
        if (closed || running) return;
        running = true;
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
        if (fadeAnimator != null) {
            fadeAnimator.removeAllUpdateListeners();
            fadeAnimator.removeAllListeners();
            fadeAnimator.cancel();
            fadeAnimator = null;
        }
        // Hold the current photo while paused; do not reset to the fallback sky.
        if (previous != null && previous != current) recycle(previous);
        previous = null;
        if (current != null && !current.isRecycled()) view.setBitmaps(null, current, 1f);
    }

    void close() {
        stop();
        closed = true;
        loader.shutdownNow();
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
            final Bitmap bitmap = download(photo.url);
            handler.post(() -> {
                if (!running || gen != generation) {
                    recycle(bitmap);
                    return;
                }
                if (bitmap == null) {
                    handler.removeCallbacks(advance);
                    handler.postDelayed(advance, RETRY_MS);
                    return;
                }
                show(bitmap, photo.category, animate);
            });
        });
    }

    private void show(final Bitmap bitmap, String category, boolean animate) {
        Bitmap oldPrevious = previous;
        if (oldPrevious != null && oldPrevious != current) recycle(oldPrevious);
        previous = animate ? current : null;
        current = bitmap;
        if (!animate) {
            view.setBitmaps(null, current, 1f);
        } else {
            view.setBitmaps(previous, current, 0f);
            fadeAnimator = ValueAnimator.ofFloat(0f, 1f);
            fadeAnimator.setDuration(FADE_MS);
            fadeAnimator.setInterpolator(new LinearInterpolator());
            fadeAnimator.addUpdateListener(a -> view.setFade((float) a.getAnimatedValue()));
            fadeAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (!running) return;
                    Bitmap old = previous;
                    previous = null;
                    if (old != null && old != current) recycle(old);
                    fadeAnimator = null;
                    view.setBitmaps(null, current, 1f);
                }
            });
            fadeAnimator.start();
        }
        if (listener != null) listener.onCategory(category);
        handler.removeCallbacks(advance);
        handler.postDelayed(advance, SHOW_MS);
    }

    private static void recycle(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
    }

    private static Bitmap download(String urlString) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "AuroraLauncher/2.0 (Android)");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                    if (out.size() > MAX_FETCH_BYTES) return null;
                }
            }
            byte[] data = out.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > MAX_DECODE_EDGE) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
