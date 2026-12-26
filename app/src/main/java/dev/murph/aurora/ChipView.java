package dev.murph.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

/** Compact pill-shaped link chip with an icon and one line of text. */
public final class ChipView extends View {
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final float height;
    private final float padH;
    private final float iconSize;
    private final float iconGap;
    private final float stroke;
    private final int colorSurface;
    private final int colorSurfaceFocused;
    private final int colorStroke;
    private final int colorAccent;
    private final int colorText;
    private final int colorTextFocused;
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
    private Drawable icon;
    private CharSequence label = "";
    private CharSequence shownLabel = "";
    private int shownWidth = -1;
    private boolean focused;

    public ChipView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        // Grow (bounded) with large font scale so the label is not clipped.
        height = dp(44) * UiState.clampFontScale(
                getResources().getConfiguration().fontScale);
        padH = dp(16);
        iconSize = dp(18);
        iconGap = dp(8);
        stroke = dp(1.5f);
        colorSurface = context.getColor(R.color.surface);
        colorSurfaceFocused = context.getColor(R.color.surface_focused);
        colorStroke = context.getColor(R.color.stroke);
        colorAccent = context.getColor(R.color.accent);
        colorText = context.getColor(R.color.text);
        colorTextFocused = context.getColor(R.color.text_focused);
        textPaint.setTextSize(13f * getResources().getDisplayMetrics().scaledDensity);
        setFocusable(true);
        setClickable(true);
        setWillNotDraw(false);
    }

    public void bind(CharSequence label, Drawable icon) {
        CharSequence newLabel = label == null ? "" : label;
        if (this.icon == icon && newLabel.equals(this.label)) return;
        this.label = newLabel;
        this.icon = icon;
        this.shownWidth = -1;
        setContentDescription(this.label);
        requestLayout();
        invalidate();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(Button.class.getName());
        info.setClickable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
    }

    public void setLabel(CharSequence label) {
        bind(label, icon);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float textW = textPaint.measureText(label, 0, label.length());
        int desiredW = Math.round(padH * 2 + iconSize + iconGap + textW + stroke * 2 + dp(4));
        int desiredH = Math.round(height);
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        focused = gainFocus;
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        boolean now = isFocused();
        if (now != focused) {
            focused = now;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        focused = isFocused();
        rect.set(stroke, stroke, w - stroke, h - stroke);
        float radius = rect.height() / 2f;
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(focused ? colorSurfaceFocused : colorSurface);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(focused ? stroke : dp(1));
        strokePaint.setColor(focused ? colorAccent : colorStroke);
        canvas.drawRoundRect(rect, radius, radius, strokePaint);

        float cx = stroke + padH;
        float cy = h / 2f;
        if (icon != null) {
            int size = Math.round(iconSize);
            int left = Math.round(cx);
            int top = Math.round(cy - iconSize / 2f);
            icon.setBounds(left, top, left + size, top + size);
            icon.draw(canvas);
        }
        textPaint.setColor(focused ? colorTextFocused : colorText);
        float textLeft = cx + iconSize + iconGap;
        int avail = Math.max(0, Math.round(w - stroke - padH - textLeft));
        if (shownWidth != avail) {
            shownWidth = avail;
            shownLabel = TextUtils.ellipsize(label, textPaint, avail, TextUtils.TruncateAt.END);
        }
        textPaint.getFontMetrics(fontMetrics);
        float baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(shownLabel, 0, shownLabel.length(), textLeft, baseline, textPaint);
    }

    private float dp(float value) {
        return value * density;
    }
}
