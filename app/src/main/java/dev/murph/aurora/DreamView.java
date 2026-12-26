package dev.murph.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Screensaver content: big clock, date, and a calm aurora sky. */
public final class DreamView extends View {
    private final AuroraPainter painter;
    private final Paint clockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean showHint;
    private final String hintText;
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final java.text.DateFormat timeFormat;
    private final SimpleDateFormat dateFormat;
    private String timeText = "";
    private String dateText = "";
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateText();
            invalidate();
            long now = System.currentTimeMillis();
            handler.postDelayed(this, 60000L - (now % 60000L) + 50L);
        }
    };

    public DreamView(Context context, boolean showHint) {
        super(context);
        this.showHint = showHint;
        hintText = context.getString(R.string.screensaver_hint);
        density = getResources().getDisplayMetrics().density;
        painter = new AuroraPainter(context);
        Locale locale = Locale.getDefault();
        timeFormat = DateFormat.getTimeFormat(context);
        dateFormat = new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale);
        clockPaint.setColor(0xFFF2F6F8);
        clockPaint.setTextAlign(Paint.Align.CENTER);
        clockPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        datePaint.setColor(0xFFB9C6D2);
        datePaint.setTextAlign(Paint.Align.CENTER);
        datePaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        brandPaint.setColor(0xFF7FE3C4);
        brandPaint.setTextAlign(Paint.Align.CENTER);
        brandPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hintPaint.setColor(0x88B9C6D2);
        hintPaint.setTextAlign(Paint.Align.CENTER);
        hintPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        if (showHint) {
            // In-app preview: meaningful for TalkBack (what it is, current
            // time/date, how to leave). The real dream stays non-accessible:
            // it is not interactive and any key wakes it.
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
        } else {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateText();
        handler.post(ticker);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    private void updateText() {
        Date now = new Date();
        timeText = timeFormat.format(now);
        dateText = dateFormat.format(now);
        if (showHint) {
            setContentDescription(getContext().getString(
                    R.string.screensaver_preview_description, timeText, dateText));
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        painter.onSizeChanged(w, h);
        clockPaint.setTextSize(h * 0.215f);
        datePaint.setTextSize(h * 0.050f);
        brandPaint.setTextSize(h * 0.028f);
        hintPaint.setTextSize(h * 0.030f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        painter.drawSky(canvas, 0.42f);
        // Burn-in protection: shift the text block a little every minute.
        long minute = System.currentTimeMillis() / 60000L;
        float dx = ((minute % 5) - 2) * 6f * density;
        float dy = ((minute % 3) - 1) * 4f * density;
        float cx = w / 2f + dx;
        float clockY = h * 0.47f + dy;
        canvas.drawText(timeText, cx, clockY, clockPaint);
        float dateY = clockY + h * 0.105f;
        canvas.drawText(dateText, cx, dateY, datePaint);
        canvas.drawText("A U R O R A", cx, dateY + h * 0.085f, brandPaint);
        if (showHint) {
            canvas.drawText(hintText, w / 2f, h - h * 0.06f, hintPaint);
        }
    }
}
