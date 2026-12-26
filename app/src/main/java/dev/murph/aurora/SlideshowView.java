package dev.murph.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

/** Fullscreen photo slideshow with crossfade and a dark, faded scrim. */
public final class SlideshowView extends View {
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint scrimPaint = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private Bitmap previous;
    private Bitmap current;
    private float fade = 1f;
    private int width;
    private int height;

    public SlideshowView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void clear() {
        previous = null;
        current = null;
        fade = 1f;
        invalidate();
    }

    public void setBitmaps(Bitmap previous, Bitmap current, float fade) {
        this.previous = previous;
        this.current = current;
        this.fade = clampFade(fade);
        invalidate();
    }

    public void setFade(float fade) {
        this.fade = clampFade(fade);
        invalidate();
    }

    private static float clampFade(float fade) {
        if (Float.isNaN(fade)) return 1f;
        return Math.max(0f, Math.min(1f, fade));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
        scrimPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xCC05080D, 0x5905080D, 0x4005080D, 0x9905080D, 0xE605080D},
                new float[]{0f, 0.24f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = width;
        int h = height;
        if (w <= 0 || h <= 0) return;
        if (previous != null) drawCover(canvas, previous, 255);
        if (current != null) drawCover(canvas, current, Math.round(fade * 255f));
        canvas.drawRect(0, 0, w, h, scrimPaint);
    }

    private void drawCover(Canvas canvas, Bitmap bitmap, int alpha) {
        if (bitmap == null || bitmap.isRecycled() || alpha <= 0) return;
        float bw = bitmap.getWidth();
        float bh = bitmap.getHeight();
        if (bw <= 0 || bh <= 0) return;
        float scale = Math.max(width / bw, height / bh);
        float sw = width / scale;
        float sh = height / scale;
        float left = (bw - sw) / 2f;
        float top = (bh - sh) / 2f;
        src.set(Math.round(left), Math.round(top), Math.round(left + sw), Math.round(top + sh));
        // Extreme aspect ratios can round the source rect to empty.
        if (src.width() <= 0 || src.height() <= 0) return;
        dst.set(0, 0, width, height);
        bitmapPaint.setAlpha(alpha);
        canvas.drawBitmap(bitmap, src, dst, bitmapPaint);
    }
}
