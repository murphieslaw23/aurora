package dev.murph.aurora;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Compact weather block: icon, temperature, condition, and city. */
public final class WeatherPanel extends LinearLayout {
    private final WeatherIconView icon;
    private final TextView tempView;
    private final TextView descView;
    private final TextView cityView;

    public WeatherPanel(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setVisibility(GONE);

        icon = new WeatherIconView(context);
        addView(icon, new LayoutParams(Ui.dp(context, 54), Ui.dp(context, 54)));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(VERTICAL);
        LayoutParams textsLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        textsLp.setMarginStart(Ui.dp(context, 8));

        tempView = new TextView(context);
        tempView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        tempView.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        tempView.setTextColor(context.getColor(R.color.text_focused));
        tempView.setShadowLayer(Ui.dp(context, 4), 0, Ui.dp(context, 2), 0x99000000);
        tempView.setSingleLine(true);
        texts.addView(tempView);

        descView = new TextView(context);
        descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        descView.setTextColor(0xFFE8EEF2);
        descView.setShadowLayer(Ui.dp(context, 3), 0, Ui.dp(context, 1), 0x99000000);
        descView.setSingleLine(true);
        descView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(descView);

        cityView = new TextView(context);
        cityView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        cityView.setTextColor(0xFFC3CFD9);
        cityView.setShadowLayer(Ui.dp(context, 3), 0, Ui.dp(context, 1), 0x99000000);
        cityView.setSingleLine(true);
        cityView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(cityView);

        addView(texts, textsLp);
    }

    public void setWeather(WeatherInfo info) {
        if (info == null) {
            setVisibility(GONE);
            return;
        }
        icon.setIcon(info.icon());
        tempView.setText(info.temperatureText());
        descView.setText(info.description());
        cityView.setText(info.city);
        cityView.setVisibility(info.city.isEmpty() ? GONE : VISIBLE);
        setVisibility(VISIBLE);
    }
}
