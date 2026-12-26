package dev.murph.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * All apps in a 5-column D-pad grid, with link chips (Search, Screensaver,
 * Fire TV Settings, Hidden apps) on the normal screen. Also shows hidden apps
 * when launched with EXTRA_HIDDEN.
 */
public final class AppGridActivity extends Activity implements AppGridView.Host {
    public static final String EXTRA_HIDDEN = "dev.murph.aurora.extra.HIDDEN";

    private AppPrefs prefs;
    private AppRepository repository;
    private final List<AppEntry> allApps = new ArrayList<>();
    private final Set<String> pinnedKeys = new HashSet<>();
    private final Set<String> hiddenKeys = new HashSet<>();

    private AppGridView grid;
    private TextView countView;
    private TextView emptyView;
    private LinearLayout chipsRow;
    private ChipView hiddenChip;
    private String hiddenChipLabel;
    private boolean hiddenMode;
    private boolean loaded;
    private boolean firstRefresh = true;
    private boolean focusGridOnNextResume;
    private String lastFocusedKey;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.hideSystemBars(this);
        hiddenMode = getIntent() != null && getIntent().getBooleanExtra(EXTRA_HIDDEN, false);
        prefs = new AppPrefs(this);
        repository = new AppRepository(this);
        buildUi();
        repository.load(apps -> {
            if (isFinishing() || isDestroyed()) return;
            allApps.clear();
            allApps.addAll(apps);
            loaded = true;
            refresh();
        }, error -> {
            // Show the empty state instead of waiting forever.
            if (isFinishing() || isDestroyed()) return;
            loaded = true;
            refresh();
        });
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new AuroraBackgroundView(this, false),
                new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 44), Ui.dp(this, 22), Ui.dp(this, 44), Ui.dp(this, 16));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(hiddenMode ? R.string.hidden_apps_title : R.string.all_apps_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setLetterSpacing(0.18f);
        title.setTextColor(getColor(R.color.accent));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title);
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        countView = new TextView(this);
        countView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        countView.setTextColor(getColor(R.color.text_dim));
        header.addView(countView);
        content.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        if (!hiddenMode) {
            chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            chipsRow.addView(makeChip(R.string.action_search, R.drawable.ic_search,
                    v -> startActivity(new Intent(this, SearchActivity.class))));
            chipsRow.addView(makeChip(R.string.action_screensaver, R.drawable.ic_dream,
                    v -> startActivity(new Intent(this, ScreensaverActivity.class))));
            chipsRow.addView(makeChip(R.string.action_fire_tv_settings, R.drawable.ic_settings,
                    v -> Ui.openFireTvSettings(this)));
            hiddenChip = makeChip(R.string.action_more, R.drawable.ic_hidden, v -> {
                focusGridOnNextResume = true;
                startActivity(new Intent(this, AppGridActivity.class).putExtra(EXTRA_HIDDEN, true));
            });
            hiddenChip.setVisibility(View.GONE);
            chipsRow.addView(hiddenChip);
            HorizontalScrollView chipScroll = new HorizontalScrollView(this);
            chipScroll.setHorizontalScrollBarEnabled(false);
            chipScroll.setFocusable(false);
            chipScroll.addView(chipsRow, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            chipLp.topMargin = Ui.dp(this, 10);
            content.addView(chipScroll, chipLp);
        }

        FrameLayout gridFrame = new FrameLayout(this);
        grid = new AppGridView(this);
        grid.setHost(this);
        gridFrame.addView(grid, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        emptyView = new TextView(this);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setTextColor(getColor(R.color.text_dim));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        gridFrame.addView(emptyView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        gridLp.topMargin = Ui.dp(this, 10);
        content.addView(gridFrame, gridLp);

        TextView hint = new TextView(this);
        hint.setText(hiddenMode ? R.string.hidden_hint : R.string.grid_hint);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setTextColor(getColor(R.color.text_dim));
        content.addView(hint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private ChipView makeChip(int textRes, int iconRes, View.OnClickListener listener) {
        ChipView chip = new ChipView(this);
        chip.bind(getString(textRes), getDrawable(iconRes));
        chip.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 10));
        chip.setLayoutParams(lp);
        return chip;
    }

    private void loadPrefs() {
        pinnedKeys.clear();
        pinnedKeys.addAll(prefs.pinned());
        hiddenKeys.clear();
        hiddenKeys.addAll(prefs.hidden());
    }

    private static int indexOfKey(List<AppEntry> apps, String key) {
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).key.equals(key)) return i;
        }
        return -1;
    }

    private void refresh() {
        refresh(false);
    }

    private void refresh(boolean focusGrid) {
        if (!loaded) return;
        loadPrefs();

        int hiddenCount = 0;
        for (AppEntry app : allApps) {
            if (app.matchesAny(hiddenKeys)) hiddenCount++;
        }
        if (hiddenChip != null) {
            if (hiddenCount > 0) {
                hiddenChip.setVisibility(View.VISIBLE);
                String label = getString(R.string.action_hidden_apps, hiddenCount);
                if (!label.equals(hiddenChipLabel)) {
                    hiddenChipLabel = label;
                    hiddenChip.setLabel(label);
                }
            } else {
                hiddenChip.setVisibility(View.GONE);
                hiddenChipLabel = null;
            }
        }

        List<AppEntry> visible = new ArrayList<>();
        for (AppEntry app : allApps) {
            boolean hidden = app.matchesAny(hiddenKeys);
            if (hiddenMode ? hidden : !hidden) visible.add(app);
        }

        View focusedBefore = getCurrentFocus();
        boolean keepChipFocus = !focusGrid && !firstRefresh && focusedBefore != null && chipsRow != null
                && focusedBefore.getParent() == chipsRow
                && focusedBefore.getVisibility() == View.VISIBLE
                && focusedBefore.isAttachedToWindow();
        firstRefresh = false;
        int oldIndex = grid.getFocusedIndex();

        grid.setApps(visible, pinnedKeys);
        boolean empty = visible.isEmpty();
        grid.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        emptyView.setText(hiddenMode ? R.string.hidden_empty : R.string.grid_empty);
        countView.setText(hiddenMode
                ? getString(R.string.hidden_count, visible.size())
                : getString(R.string.app_count, visible.size()));

        if (empty) {
            if (hiddenMode) finish();
            return;
        }
        if (keepChipFocus) return;

        int desired = oldIndex < 0 ? 0 : Math.min(oldIndex, visible.size() - 1);
        if (lastFocusedKey != null) {
            int found = indexOfKey(visible, lastFocusedKey);
            if (found >= 0) desired = found;
        }
        final int focusIndex = desired;
        grid.post(() -> {
            if (!isFinishing() && grid.getCount() > 0) grid.focusIndex(focusIndex);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.hideSystemBars(this);
        if (!loaded) return;
        boolean focusGrid = focusGridOnNextResume;
        focusGridOnNextResume = false;
        refresh(focusGrid);
    }

    @Override
    protected void onDestroy() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        repository.close();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.hideSystemBars(this);
    }

    @Override
    public void onOpen(AppEntry entry, TileView tile) {
        lastFocusedKey = entry.key;
        if (hiddenMode) {
            unhide(entry);
        } else {
            Ui.launchApp(this, prefs, entry);
        }
    }

    @Override
    public void onOptions(AppEntry entry, TileView tile) {
        lastFocusedKey = entry.key;
        dialog = AppMenu.show(this, entry, prefs, hiddenMode, this::refresh);
    }

    private void unhide(AppEntry entry) {
        prefs.unhide(entry);
        List<String> stillHidden = prefs.hidden();
        for (AppEntry app : allApps) {
            if (app.matchesAny(stillHidden)) {
                Toast.makeText(this, getString(R.string.app_restored, entry.label), Toast.LENGTH_SHORT).show();
                refresh();
                return;
            }
        }
        Toast.makeText(this, R.string.hidden_apps_restored, Toast.LENGTH_SHORT).show();
        finish();
    }
}
