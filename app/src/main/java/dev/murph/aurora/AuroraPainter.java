package dev.murph.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

import java.util.Random;

/** Draws Aurora's calm night sky: gradient, soft aurora ribbons, and stars. */
final class AuroraPainter {
    private static final int STAR_COUNT = 28;

    private final Paint skyPaint = new Paint();
    private final Paint tealPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint violetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tealPath = new Path();
    private final Path violetPath = new Path();
    private final float density;
    private float[] starX = new float[0];
    private float[] starY = new float[0];
    private float[] starR = new float[0];
    private int[] starA = new int[0];
    private int width;
    private int height;

    AuroraPainter(Context context) {
        density = context.getResources().getDisplayMetrics().density;
    }

    void onSizeChanged(int w, int h) {
        width = w;
        height = h;
        if (w <= 0 || h <= 0) return;
        skyPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF070B11, 0xFF0C131D, 0xFF0A0F17},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));

        float m = w * 0.05f;
        tealPath.reset();
        tealPath.moveTo(-m, h * 0.44f);
        tealPath.cubicTo(w * 0.22f, h * 0.20f, w * 0.52f, h * 0.56f, w + m, h * 0.30f);
        tealPath.lineTo(w + m, h * 0.44f);
        tealPath.cubicTo(w * 0.56f, h * 0.70f, w * 0.24f, h * 0.36f, -m, h * 0.60f);
        tealPath.close();
        tealPaint.setShader(new LinearGradient(0, h * 0.16f, 0, h * 0.72f,
                new int[]{0x007FE3C4, 0x2E7FE3C4, 0x1FA78BFA, 0x00A78BFA},
                new float[]{0f, 0.45f, 0.72f, 1f}, Shader.TileMode.CLAMP));

        violetPath.reset();
        violetPath.moveTo(-m, h * 0.62f);
        violetPath.cubicTo(w * 0.26f, h * 0.46f, w * 0.62f, h * 0.78f, w + m, h * 0.50f);
        violetPath.lineTo(w + m, h * 0.64f);
        violetPath.cubicTo(w * 0.60f, h * 0.92f, w * 0.28f, h * 0.62f, -m, h * 0.80f);
        violetPath.close();
        violetPaint.setShader(new LinearGradient(0, h * 0.40f, 0, h * 0.95f,
                new int[]{0x00A78BFA, 0x22A78BFA, 0x157FE3C4, 0x00A78BFA},
                new float[]{0f, 0.45f, 0.75f, 1f}, Shader.TileMode.CLAMP));

        starPaint.setColor(0xFFFFFFFF);
        starX = new float[STAR_COUNT];
        starY = new float[STAR_COUNT];
        starR = new float[STAR_COUNT];
        starA = new int[STAR_COUNT];
        Random rnd = new Random(20261224L);
        for (int i = 0; i < STAR_COUNT; i++) {
            starX[i] = rnd.nextFloat() * w;
            starY[i] = rnd.nextFloat() * h * 0.70f;
            starR[i] = (0.7f + rnd.nextFloat() * 1.3f) * density;
            starA[i] = 35 + rnd.nextInt(80);
        }
    }

    void drawSky(Canvas canvas, float drift) {
        int w = width;
        int h = height;
        if (w <= 0 || h <= 0) return;
        canvas.drawRect(0, 0, w, h, skyPaint);
        float m = w * 0.05f;
        canvas.save();
        canvas.translate((drift - 0.5f) * m, 0f);
        canvas.drawPath(tealPath, tealPaint);
        canvas.restore();
        canvas.save();
        canvas.translate((0.5f - drift) * m, 0f);
        canvas.drawPath(violetPath, violetPaint);
        canvas.restore();
        for (int i = 0; i < starX.length; i++) {
            starPaint.setAlpha(starA[i]);
            canvas.drawCircle(starX[i], starY[i], starR[i], starPaint);
        }
    }
}
