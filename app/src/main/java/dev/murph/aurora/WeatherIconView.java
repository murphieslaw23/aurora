package dev.murph.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small drawn weather icon (sun, moon, clouds, rain, snow, storm, fog). */
public final class WeatherIconView extends View {
    private static final int COLOR_CLOUD = 0xFFE8EEF2;
    private static final int COLOR_SUN = 0xFFFFD27A;
    private static final int COLOR_MOON = 0xFFDCE7F5;
    private static final int COLOR_RAIN = 0xFF8FD3FF;
    private static final int COLOR_BOLT = 0xFFFFE07A;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path path = new Path();
    private final Path cutPath = new Path();
    private int kind = WeatherCodes.ICON_CLOUD;

    public WeatherIconView(Context context) {
        super(context);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setIcon(int kind) {
        if (this.kind != kind) {
            this.kind = kind;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Ui.dp(getContext(), 48);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        float s = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;
        switch (kind) {
            case WeatherCodes.ICON_SUN:
                drawSun(canvas, cx, cy, s * 0.20f);
                break;
            case WeatherCodes.ICON_MOON:
                drawMoon(canvas, cx, cy, s * 0.26f);
                break;
            case WeatherCodes.ICON_PARTLY_DAY:
                drawSun(canvas, cx - s * 0.15f, cy - s * 0.15f, s * 0.13f);
                drawCloud(canvas, cx + s * 0.07f, cy + s * 0.10f, s * 0.72f);
                break;
            case WeatherCodes.ICON_PARTLY_NIGHT:
                drawMoon(canvas, cx - s * 0.15f, cy - s * 0.14f, s * 0.17f);
                drawCloud(canvas, cx + s * 0.07f, cy + s * 0.10f, s * 0.72f);
                break;
            case WeatherCodes.ICON_CLOUD:
                drawCloud(canvas, cx, cy, s * 0.90f);
                break;
            case WeatherCodes.ICON_FOG:
                drawCloud(canvas, cx, cy - s * 0.12f, s * 0.80f);
                drawLines(canvas, cx, cy + s * 0.21f, s * 0.52f, s, 0xFFE8EEF2, 170);
                break;
            case WeatherCodes.ICON_RAIN:
                drawCloud(canvas, cx, cy - s * 0.11f, s * 0.82f);
                drawRain(canvas, cx, cy + s * 0.20f, s);
                break;
            case WeatherCodes.ICON_SNOW:
                drawCloud(canvas, cx, cy - s * 0.11f, s * 0.82f);
                drawSnow(canvas, cx, cy + s * 0.25f, s);
                break;
            case WeatherCodes.ICON_STORM:
                drawCloud(canvas, cx, cy - s * 0.12f, s * 0.82f);
                drawBolt(canvas, cx, cy + s * 0.20f, s);
                break;
            default:
                drawCloud(canvas, cx, cy, s * 0.90f);
        }
    }

    private void drawSun(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_SUN);
        canvas.drawCircle(cx, cy, r, paint);
        stroke.setColor(COLOR_SUN);
        stroke.setStrokeWidth(r * 0.22f);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            canvas.drawLine(cx + cos * r * 1.45f, cy + sin * r * 1.45f,
                    cx + cos * r * 1.95f, cy + sin * r * 1.95f, stroke);
        }
    }

    private void drawMoon(Canvas canvas, float cx, float cy, float r) {
        Path moon = path;
        moon.reset();
        moon.addCircle(cx, cy, r, Path.Direction.CW);
        Path cut = cutPath;
        cut.reset();
        cut.addCircle(cx + r * 0.5f, cy - r * 0.18f, r * 0.82f, Path.Direction.CW);
        moon.op(cut, Path.Op.DIFFERENCE);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_MOON);
        canvas.drawPath(moon, paint);
    }

    private void drawCloud(Canvas canvas, float cx, float cy, float scale) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_CLOUD);
        float r = scale * 0.20f;
        canvas.drawCircle(cx - scale * 0.22f, cy + scale * 0.05f, r * 0.95f, paint);
        canvas.drawCircle(cx - scale * 0.01f, cy - scale * 0.07f, r * 1.2f, paint);
        canvas.drawCircle(cx + scale * 0.22f, cy + scale * 0.04f, r * 0.98f, paint);
        oval.set(cx - scale * 0.34f, cy + scale * 0.01f, cx + scale * 0.36f, cy + scale * 0.24f);
        canvas.drawRoundRect(oval, r * 0.6f, r * 0.6f, paint);
    }

    private void drawLines(Canvas canvas, float cx, float y, float halfW, float s, int color, int alpha) {
        stroke.setColor(color);
        stroke.setAlpha(alpha);
        stroke.setStrokeWidth(s * 0.055f);
        canvas.drawLine(cx - halfW, y, cx + halfW, y, stroke);
        canvas.drawLine(cx - halfW * 0.8f, y + s * 0.12f, cx + halfW * 0.9f, y + s * 0.12f, stroke);
        stroke.setAlpha(255);
    }

    private void drawRain(Canvas canvas, float cx, float y, float s) {
        stroke.setColor(COLOR_RAIN);
        stroke.setStrokeWidth(s * 0.06f);
        for (int i = -1; i <= 1; i++) {
            float x = cx + i * s * 0.17f;
            canvas.drawLine(x + s * 0.03f, y, x - s * 0.03f, y + s * 0.15f, stroke);
        }
    }

    private void drawSnow(Canvas canvas, float cx, float y, float s) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_CLOUD);
        for (int i = -1; i <= 1; i++) {
            canvas.drawCircle(cx + i * s * 0.17f, y + (i == 0 ? s * 0.05f : 0), s * 0.045f, paint);
        }
    }

    private void drawBolt(Canvas canvas, float cx, float y, float s) {
        Path bolt = path;
        bolt.reset();
        bolt.moveTo(cx + s * 0.03f, y);
        bolt.lineTo(cx - s * 0.10f, y + s * 0.14f);
        bolt.lineTo(cx - s * 0.01f, y + s * 0.14f);
        bolt.lineTo(cx - s * 0.06f, y + s * 0.28f);
        bolt.lineTo(cx + s * 0.11f, y + s * 0.10f);
        bolt.lineTo(cx + s * 0.02f, y + s * 0.10f);
        bolt.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_BOLT);
        canvas.drawPath(bolt, paint);
    }
}
