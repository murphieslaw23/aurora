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

    private static final String STATE_FOCUS_KEY = "focus_key";
    private static final String STATE_FOCUS_INDEX = "focus_index";
    private static final String STATE_FOCUS_CHIP = "focus_chip";
    private static final String STATE_SCROLL_Y = "scroll_y";

    private AppPrefs prefs;
    private AppRepository repository;
    private final List<AppEntry> allApps = new ArrayList<>();
    private final Set<String> pinnedKeys = new HashSet<>();
    private final Set<String> hiddenKeys = new HashSet<>();

    private AppGridView grid;
    private TextView countView;
    private TextView emptyView;
    private ChipView retryChip;
    private LinearLayout chipsRow;
    private ChipView hiddenChip;
    private String hiddenChipLabel;
    private boolean hiddenMode;
    private boolean loaded;
    private boolean loadError;
    private boolean resumed;
    private boolean reloadOnResume;
    private boolean firstRefresh = true;
    private boolean focusGridOnNextResume;
    private String lastFocusedKey;
    private int lastFocusedIndex = -1;
    private int restoredScrollY;
    private boolean restoreChipFocus;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.hideSystemBars(this);
        hiddenMode = getIntent() != null && getIntent().getBooleanExtra(EXTRA_HIDDEN, false);
        prefs = new AppPrefs(this);
        repository = new AppRepository(this);
        if (savedInstanceState != null) {
            lastFocusedKey = savedInstanceState.getString(STATE_FOCUS_KEY);
            lastFocusedIndex = savedInstanceState.getInt(STATE_FOCUS_INDEX, -1);
            restoredScrollY = savedInstanceState.getInt(STATE_SCROLL_Y, 0);
            restoreChipFocus = savedInstanceState.getBoolean(STATE_FOCUS_CHIP, false);
        }
        buildUi();
        updateStateViews(UiState.LOADING, 0);
        loadApps();
    }

    private void loadApps() {
        // NOTE: uses the minimal local onError path added to AppRepository
        // in this PR; if PR1's loader error callback lands first, rewire
        // this to that API and drop the local one.
        repository.load(new AppRepository.Callback() {
            @Override
            public void onApps(List<AppEntry> apps) {
                if (isFinishing() || isDestroyed()) return;
                allApps.clear();
                allApps.addAll(apps);
                loaded = true;
                loadError = false;
                refresh();
            }

            @Override
            public void onError() {
                if (isFinishing() || isDestroyed()) return;
                loadError = true;
                refresh();
            }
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
        countView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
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
        LinearLayout stateBox = new LinearLayout(this);
        stateBox.setOrientation(LinearLayout.VERTICAL);
        stateBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyView = new TextView(this);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setTextColor(getColor(R.color.text_dim));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        stateBox.addView(emptyView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        retryChip = makeChip(R.string.action_retry, R.drawable.ic_grid, v -> {
            loadError = false;
            refresh(); // loading state with defined focus (first chip)
            loadApps();
        });
        retryChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        retryLp.topMargin = Ui.dp(this, 12);
        stateBox.addView(retryChip, retryLp);
        gridFrame.addView(stateBox, new FrameLayout.LayoutParams(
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
        if (key == null) return -1;
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).key.equals(key)) return i;
        }
        return -1;
    }

    /** Loading/empty/error are distinct texts; error offers a focused Retry. */
    private void updateStateViews(int state, int visibleCount) {
        boolean showState = state != UiState.READY;
        grid.setVisibility(showState ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(showState ? View.VISIBLE : View.GONE);
        retryChip.setVisibility(state == UiState.ERROR ? View.VISIBLE : View.GONE);
        switch (state) {
            case UiState.LOADING:
                emptyView.setText(R.string.apps_loading);
                countView.setText(R.string.apps_loading);
                break;
            case UiState.ERROR:
                emptyView.setText(R.string.apps_load_error_hint);
                countView.setText(R.string.apps_load_error);
                break;
            case UiState.EMPTY:
                emptyView.setText(hiddenMode ? R.string.hidden_empty : R.string.grid_empty);
                countView.setText(hiddenMode
                        ? getString(R.string.hidden_count, 0)
                        : getString(R.string.app_count, 0));
                break;
            default:
                countView.setText(loadError
                        ? getString(R.string.apps_load_error)
                        : hiddenMode
                                ? getString(R.string.hidden_count, visibleCount)
                                : getString(R.string.app_count, visibleCount));
                break;
        }
    }

    private void refresh() {
        refresh(false);
    }

    private void refresh(boolean focusGrid) {
        loadPrefs();

        int hiddenCount = 0;
        for (AppEntry app : allApps) {
            if (hiddenKeys.contains(app.key)) hiddenCount++;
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
            boolean hidden = hiddenKeys.contains(app.key);
            if (hiddenMode ? hidden : !hidden) visible.add(app);
        }

        // Remember where focus is before the update so menu return,
        // recreation, and reloads restore the same app (or nearest index).
        String focusedKey = grid.getFocusedKey();
        if (focusedKey != null) {
            lastFocusedKey = focusedKey;
            lastFocusedIndex = grid.getFocusedIndex();
        }
        View focusedBefore = getCurrentFocus();
        boolean chipFocused = focusedBefore != null && chipsRow != null
                && focusedBefore.getParent() == chipsRow
                && focusedBefore.getVisibility() == View.VISIBLE
                && focusedBefore.isAttachedToWindow();
        boolean keepChipFocus = !focusGrid && !firstRefresh && chipFocused;
        // Only a refresh with data (or an error) counts as the first one;
        // the loading refresh on first resume must not consume it, or focus
        // would stay on a chip when the apps arrive.
        boolean wasFirstRefresh = firstRefresh && (loaded || loadError);
        if (loaded || loadError) firstRefresh = false;

        grid.setApps(visible, pinnedKeys, hiddenMode);
        int state = UiState.resolve(loaded, loadError, visible.isEmpty());
        updateStateViews(state, visible.size());

        if (state == UiState.EMPTY && hiddenMode) {
            // Nothing hidden any more: return to the normal grid. (Error and
            // loading stay, with Retry / loading text, instead of finishing.)
            finish();
            return;
        }
        // Async callbacks must not move focus while backgrounded; onResume
        // refreshes again and restores focus then.
        if (!resumed) return;
        if (state == UiState.ERROR) {
            // Defined focus on Retry, unless the user is on the chips row.
            if (!chipFocused) retryChip.requestFocus();
            return;
        }
        if (state != UiState.READY) {
            // Defined focus in loading/empty: first chip, if there is one.
            if (!keepChipFocus) focusFirstChip();
            return;
        }
        if (keepChipFocus) return;
        if (!focusGrid && !wasFirstRefresh && grid.getFocusedChild() != null
                && getCurrentFocus() != null && getCurrentFocus().isAttachedToWindow()) {
            return; // focus already valid in the (reused) grid; keep scroll too
        }
        if (restoreChipFocus && wasFirstRefresh && !focusGrid) {
            restoreChipFocus = false;
            if (focusFirstChip()) return;
        }
        int desired = GridNavigator.clampIndex(lastFocusedIndex, visible.size());
        int found = indexOfKey(visible, lastFocusedKey);
        if (found >= 0) desired = found;
        if (desired < 0) desired = 0;
        final int focusIndex = desired;
        final int scrollY = restoredScrollY;
        restoredScrollY = 0;
        grid.post(() -> {
            if (!isFinishing() && !isDestroyed() && resumed && grid.getCount() > 0) {
                grid.focusIndex(focusIndex);
                if (scrollY > 0) grid.setScrollYClamped(scrollY);
            }
        });
    }

    private boolean focusFirstChip() {
        if (chipsRow == null) return false;
        for (int i = 0; i < chipsRow.getChildCount(); i++) {
            View chip = chipsRow.getChildAt(i);
            if (chip.getVisibility() == View.VISIBLE) {
                chip.requestFocus();
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Ui.hideSystemBars(this);
        boolean focusGrid = focusGridOnNextResume;
        focusGridOnNextResume = false;
        if (reloadOnResume) {
            // Returning from another app/settings/menu target: apps may have
            // been installed, removed, pinned, or hidden meanwhile.
            reloadOnResume = false;
            refresh(focusGrid);
            loadApps();
        } else {
            refresh(focusGrid);
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        reloadOnResume = true;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        String focusedKey = grid == null ? null : grid.getFocusedKey();
        outState.putString(STATE_FOCUS_KEY, focusedKey != null ? focusedKey : lastFocusedKey);
        outState.putInt(STATE_FOCUS_INDEX,
                grid != null && grid.getFocusedIndex() >= 0
                        ? grid.getFocusedIndex() : lastFocusedIndex);
        View current = getCurrentFocus();
        outState.putBoolean(STATE_FOCUS_CHIP,
                current != null && chipsRow != null && current.getParent() == chipsRow);
        outState.putInt(STATE_SCROLL_Y, grid == null ? 0 : grid.getScrollY());
        super.onSaveInstanceState(outState);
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
        lastFocusedIndex = grid.getFocusedIndex();
        if (hiddenMode) {
            unhide(entry);
        } else {
            Ui.launchApp(this, prefs, entry);
        }
    }

    @Override
    public void onOptions(AppEntry entry, TileView tile) {
        lastFocusedKey = entry.key;
        lastFocusedIndex = grid.getFocusedIndex();
        dialog = AppMenu.show(this, entry, prefs, hiddenMode, this::refresh);
    }

    private void unhide(AppEntry entry) {
        prefs.unhide(entry.key);
        List<String> stillHidden = prefs.hidden();
        for (AppEntry app : allApps) {
            if (stillHidden.contains(app.key)) {
                Toast.makeText(this, getString(R.string.app_restored, entry.label), Toast.LENGTH_SHORT).show();
                refresh();
                return;
            }
        }
        Toast.makeText(this, R.string.hidden_apps_restored, Toast.LENGTH_SHORT).show();
        finish();
    }
}
