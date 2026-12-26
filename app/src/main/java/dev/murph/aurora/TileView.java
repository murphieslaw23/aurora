package dev.murph.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

import java.util.Locale;

/** Lightweight, focusable tile that draws an icon and a two-line label. */
public final class TileView extends View {
    public interface Listener {
        void onOpen(TileView tile);

        void onOptions(TileView tile);
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF fallbackRect = new RectF();
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
    private final float density;
    private final float scaledDensity;
    private final float radius;
    private final float focusedStroke;
    private final float iconSize;
    private final float iconGap;
    private final float markerRadius;
    private final int colorSurface;
    private final int colorSurfaceFocused;
    private final int colorStroke;
    private final int colorAccent;
    private final int colorText;
    private final int colorTextFocused;

    private AppEntry entry;
    private Drawable icon;
    private CharSequence label = "";
    private StaticLayout labelLayout;
    private int layoutWidth = -1;
    private int layoutColor = -1;
    private Listener listener;
    private boolean pinnedMarker;
    private boolean restoreAction;
    private boolean focused;
    private String fallbackLetter = "?";

    public TileView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        radius = dp(16);
        focusedStroke = dp(1.75f);
        iconSize = dp(42);
        iconGap = dp(7);
        markerRadius = dp(3.5f);
        colorSurface = context.getColor(R.color.surface);
        colorSurfaceFocused = context.getColor(R.color.surface_focused);
        colorStroke = context.getColor(R.color.stroke);
        colorAccent = context.getColor(R.color.accent);
        colorText = context.getColor(R.color.text);
        colorTextFocused = context.getColor(R.color.text_focused);
        labelPaint.setTextSize(13f * scaledDensity);
        labelPaint.setTextAlign(Paint.Align.LEFT);
        fallbackPaint.setTextAlign(Paint.Align.CENTER);
        fallbackPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
        setWillNotDraw(false);
        setOnClickListener(v -> {
            if (listener != null) listener.onOpen(this);
        });
        setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onOptions(this);
                return true;
            }
            return false;
        });
    }

    public void bindApp(AppEntry entry, boolean pinnedMarker) {
        bindApp(entry, pinnedMarker, false);
    }

    /**
     * @param restoreAction true in the hidden-apps grid, where activating
     *                      the tile restores the app instead of launching it;
     *                      reflected in the content description.
     */
    public void bindApp(AppEntry entry, boolean pinnedMarker, boolean restoreAction) {
        CharSequence newLabel = entry == null ? "" : entry.label;
        Drawable newIcon = entry == null ? null : entry.icon;
        if (this.entry == entry && this.icon == newIcon && this.pinnedMarker == pinnedMarker
                && this.restoreAction == restoreAction && newLabel.equals(this.label)) {
            return; // unchanged: keep layout, focus, and drawn state as-is
        }
        this.entry = entry;
        this.icon = newIcon;
        this.label = newLabel;
        this.pinnedMarker = pinnedMarker;
        this.restoreAction = restoreAction;
        updateFallbackLetter();
        if (restoreAction) {
            setContentDescription(getContext().getString(R.string.restore_app_description, label));
        } else if (pinnedMarker) {
            setContentDescription(getContext().getString(R.string.pinned_app_description, label));
        } else {
            setContentDescription(label);
        }
        labelLayout = null;
        layoutWidth = -1;
        requestLayout();
        invalidate();
    }

    public void bindAction(CharSequence label, Drawable icon) {
        CharSequence newLabel = label == null ? "" : label;
        if (entry == null && this.icon == icon && !pinnedMarker && !restoreAction
                && newLabel.equals(this.label)) {
            return;
        }
        this.entry = null;
        this.icon = icon;
        this.label = newLabel;
        this.pinnedMarker = false;
        this.restoreAction = false;
        updateFallbackLetter();
        setContentDescription(newLabel);
        labelLayout = null;
        layoutWidth = -1;
        requestLayout();
        invalidate();
    }

    private void updateFallbackLetter() {
        fallbackLetter = label.length() > 0
                ? label.subSequence(0, 1).toString().toUpperCase(Locale.getDefault()) : "?";
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        // Tiles act as buttons (OK opens, MENU/hold opens options).
        info.setClassName(Button.class.getName());
        info.setClickable(true);
        info.setLongClickable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
    }

    public AppEntry getEntry() {
        return entry;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize(Math.round(dp(116)), widthMeasureSpec),
                resolveSize(Math.round(dp(112)), heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        labelLayout = null;
        layoutWidth = -1;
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
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU && listener != null) {
            listener.onOptions(this);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        focused = isFocused();
        float pad = dp(3);
        rect.set(pad, pad, w - pad, h - pad);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(focused ? colorSurfaceFocused : colorSurface);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(focused ? focusedStroke : dp(1));
        strokePaint.setColor(focused ? colorAccent : colorStroke);
        canvas.drawRoundRect(rect, radius, radius, strokePaint);

        int textColor = focused ? colorTextFocused : colorText;
        if (labelLayout == null || layoutWidth != w || layoutColor != textColor) {
            labelPaint.setColor(textColor);
            layoutWidth = w;
            layoutColor = textColor;
            labelLayout = StaticLayout.Builder.obtain(label, 0, label.length(), labelPaint,
                            Math.max(1, Math.round(w - pad * 2 - dp(12))))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(2)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build();
        }

        float innerH = h - pad * 2;
        float topPad = dp(9);
        float bottomPad = dp(7);
        int textH = labelLayout.getHeight();
        float contentH = iconSize + iconGap + textH;
        float startY = pad + topPad + Math.max(0f, (innerH - topPad - bottomPad - contentH) / 2f);
        float cx = w / 2f;
        if (icon != null) {
            int left = Math.round(cx - iconSize / 2f);
            int top = Math.round(startY);
            int size = Math.round(iconSize);
            icon.setBounds(left, top, left + size, top + size);
            icon.draw(canvas);
        } else {
            float r = iconSize / 2f;
            float ccy = startY + r;
            fillPaint.setColor(colorSurfaceFocused);
            fallbackRect.set(cx - r, ccy - r, cx + r, ccy + r);
            canvas.drawRoundRect(fallbackRect, dp(12), dp(12), fillPaint);
            fallbackPaint.setColor(colorAccent);
            fallbackPaint.setTextSize(iconSize * 0.45f);
            fallbackPaint.getFontMetrics(fontMetrics);
            canvas.drawText(fallbackLetter, cx,
                    ccy - (fontMetrics.ascent + fontMetrics.descent) / 2f, fallbackPaint);
        }

        canvas.save();
        canvas.translate(pad + dp(6), startY + iconSize + iconGap);
        labelLayout.draw(canvas);
        canvas.restore();

        if (pinnedMarker) {
            fillPaint.setColor(colorAccent);
            canvas.drawCircle(rect.right - dp(13), rect.top + dp(13), markerRadius, fillPaint);
        }
    }

    private float dp(float value) {
        return value * density;
    }
}
