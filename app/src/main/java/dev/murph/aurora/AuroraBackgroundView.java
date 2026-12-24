package dev.murph.aurora;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Calm, slowly drifting aurora background. */
public final class AuroraBackgroundView extends View {
    private final AuroraPainter painter;
    private final boolean animated;
    private float drift = 0.5f;
    private ValueAnimator animator;

    public AuroraBackgroundView(Context context, boolean animated) {
        super(context);
        this.animated = animated;
        painter = new AuroraPainter(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        painter.onSizeChanged(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        painter.drawSky(canvas, drift);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animated && animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(30000L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.REVERSE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                drift = (float) a.getAnimatedValue();
                postInvalidateOnAnimation();
            });
            animator.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }
}
