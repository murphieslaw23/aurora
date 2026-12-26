package dev.murph.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import android.text.format.DateFormat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Aurora's home screen: default HOME. A faded fullscreen Unsplash slideshow
 * from five categories, weather, time and date, and the five most-used apps
 * plus More (all apps and links) and Search. Only INTERNET is requested.
 */
public final class HomeActivity extends Activity implements TileView.Listener, SlideshowController.Listener {
    private static final String STATE_FOCUS = "focus_tag";
    private static final int ACTION_RESTORE = 0;
    private static final int ACTION_DREAM_SETTINGS = 1;
    private static final int ACTION_ABOUT = 2;
    private static final int TILE_HEIGHT_DP = 108;
    private static final int TILE_GAP_DP = 10;
    private static final long WEATHER_CHECK_MS = 5 * 60 * 1000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            // Serves the cache while it is fresh and re-fetches after the 30-minute TTL.
            weatherService.load(HomeActivity.this::onWeather, error -> {
                // Keep showing the last known weather (or the placeholder);
                // the next tick retries after the cache TTL.
            });
            mainHandler.postDelayed(this, WEATHER_CHECK_MS);
        }
    };

    private AppPrefs prefs;
    private AppRepository repository;
    private WeatherService weatherService;
    private SlideshowController slideshow;
    private SlideshowView slideshowView;
    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<String> pinnedKeys = new ArrayList<>();
    private final List<String> hiddenKeys = new ArrayList<>();
    private final List<String> shownRowKeys = new ArrayList<>();
    private Map<String, Integer> launchCounts = new HashMap<>();

    private FrameLayout root;
    private LinearLayout tilesRow;
    private WeatherPanel weatherPanel;
    private TextView creditView;
    private TileView moreTile;
    private TileView searchTile;
    private String focusTag;
    private boolean appsLoaded;
    private boolean restoringFocus;
    private boolean receiverRegistered;
    private AlertDialog dialog;

    private final BroadcastReceiver packageWatcher = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && intent.getData() != null
                    && getPackageName().equals(intent.getData().getSchemeSpecificPart())) {
                return;
            }
            reloadApps();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.hideSystemBars(this);
        prefs = new AppPrefs(this);
        repository = new AppRepository(this);
        weatherService = new WeatherService(this);
        if (savedInstanceState != null) focusTag = savedInstanceState.getString(STATE_FOCUS);
        buildUi();
        slideshow = new SlideshowController(slideshowView, this);
        root.post(this::ensureFocus);
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        // Fallback sky shows until the first Unsplash photo arrives, or offline.
        root.addView(new AuroraBackgroundView(this, false), matchParent());
        slideshowView = new SlideshowView(this);
        root.addView(slideshowView, matchParent());

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 40), Ui.dp(this, 22), Ui.dp(this, 40), Ui.dp(this, 14));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.TOP);

        LinearLayout timeBlock = new LinearLayout(this);
        timeBlock.setOrientation(LinearLayout.VERTICAL);
        TextClock clock = new TextClock(this);
        Locale locale = Locale.getDefault();
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour(DateFormat.getBestDateTimePattern(locale, "jm"));
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 54);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setTextColor(getColor(R.color.text_focused));
        clock.setShadowLayer(Ui.dp(this, 4), 0, Ui.dp(this, 2), 0x99000000);
        timeBlock.addView(clock);

        TextClock date = new TextClock(this);
        String datePattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM");
        date.setFormat24Hour(datePattern);
        date.setFormat12Hour(datePattern);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        date.setTextColor(0xFFE3EAF0);
        date.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0x99000000);
        timeBlock.addView(date);
        header.addView(timeBlock);
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        weatherPanel = new WeatherPanel(this);
        header.addView(weatherPanel);
        content.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        content.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        TextView section = new TextView(this);
        section.setText(R.string.most_used_header);
        section.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        section.setLetterSpacing(0.18f);
        section.setTextColor(getColor(R.color.accent));
        section.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        section.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0xCC000000);
        content.addView(section, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        tilesRow = new LinearLayout(this);
        tilesRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tilesLp.topMargin = Ui.dp(this, 6);
        content.addView(tilesRow, tilesLp);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = new TextView(this);
        hint.setText(R.string.home_hint);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        hint.setTextColor(getColor(R.color.text_dim));
        hint.setShadowLayer(Ui.dp(this, 2), 0, Ui.dp(this, 1), 0x99000000);
        footer.addView(hint);
        footer.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        creditView = new TextView(this);
        creditView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        creditView.setTextColor(getColor(R.color.text_dim));
        creditView.setShadowLayer(Ui.dp(this, 2), 0, Ui.dp(this, 1), 0x99000000);
        creditView.setSingleLine(true);
        creditView.setText(R.string.photo_credit_default);
        footer.addView(creditView);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = Ui.dp(this, 8);
        content.addView(footer, footerLp);

        root.addView(content, matchParent());
        setContentView(root);
    }

    private void loadSnapshot() {
        pinnedKeys.clear();
        pinnedKeys.addAll(prefs.pinned());
        hiddenKeys.clear();
        hiddenKeys.addAll(prefs.hidden());
        launchCounts = prefs.launchCounts();
    }

    private List<AppEntry> visibleApps() {
        Set<String> hidden = new HashSet<>(hiddenKeys);
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry app : allApps) {
            if (!app.matchesAny(hidden)) out.add(app);
        }
        return out;
    }

    private int hiddenAppCount() {
        if (hiddenKeys.isEmpty() || allApps.isEmpty()) return 0;
        Set<String> hidden = new HashSet<>(hiddenKeys);
        int count = 0;
        for (AppEntry app : allApps) {
            if (app.matchesAny(hidden)) count++;
        }
        return count;
    }

    private LinearLayout.LayoutParams tileParams(int width, int height, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        lp.setMarginEnd(gap);
        return lp;
    }

    private void updateRow() {
        // Wait for the first app scan so focus starts on an app, not on More.
        if (!appsLoaded) return;
        List<AppEntry> top = TopApps.rank(visibleApps(), pinnedKeys, launchCounts, 5);
        List<String> rowKeys = new ArrayList<>();
        for (AppEntry app : top) rowKeys.add("app:" + app.key);
        rowKeys.add("action:more");
        rowKeys.add("action:search");
        if (rowKeys.equals(shownRowKeys) && tilesRow.getChildCount() == rowKeys.size()) return;

        View current = getCurrentFocus();
        boolean focusWasInRow = current != null && current.getParent() == tilesRow;
        int avail = getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 80);
        int gap = Ui.dp(this, TILE_GAP_DP);
        int tileW = Math.max(Ui.dp(this, 84), (avail - 7 * gap) / 7);
        int tileH = Ui.dp(this, TILE_HEIGHT_DP);

        restoringFocus = true;
        try {
            tilesRow.removeAllViews();
            for (AppEntry app : top) {
                TileView tile = new TileView(this);
                tile.setListener(this);
                tile.bindApp(app, app.matchesAny(pinnedKeys));
                tile.setTag("app:" + app.key);
                trackFocus(tile);
                tilesRow.addView(tile, tileParams(tileW, tileH, gap));
            }
            moreTile = actionTile(getString(R.string.action_more), R.drawable.ic_grid,
                    "action:more", tileW, tileH, gap);
            searchTile = actionTile(getString(R.string.action_search), R.drawable.ic_search,
                    "action:search", tileW, tileH, gap);
            tilesRow.addView(moreTile);
            tilesRow.addView(searchTile);
            shownRowKeys.clear();
            shownRowKeys.addAll(rowKeys);
        } finally {
            restoringFocus = false;
        }
        if (focusWasInRow || getCurrentFocus() == null) {
            if (!focusByTag(focusTag) && tilesRow.getChildCount() > 0) {
                tilesRow.getChildAt(0).requestFocus();
            }
        }
    }

    private TileView actionTile(CharSequence label, int iconRes, String tag, int width, int height, int gap) {
        TileView tile = new TileView(this);
        tile.setListener(this);
        tile.bindAction(label, getDrawable(iconRes));
        tile.setTag(tag);
        trackFocus(tile);
        tile.setLayoutParams(tileParams(width, height, gap));
        return tile;
    }

    private void trackFocus(TileView tile) {
        tile.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !restoringFocus && v.getTag() instanceof String) {
                focusTag = (String) v.getTag();
            }
        });
    }

    private void refreshFromPrefs() {
        loadSnapshot();
        updateRow();
        ensureFocusSoon();
    }

    private void reloadApps() {
        repository.load(apps -> {
            if (isFinishing() || isDestroyed()) return;
            allApps.clear();
            allApps.addAll(apps);
            appsLoaded = true;
            updateRow();
            ensureFocusSoon();
        }, error -> {
            // Still show More/Search so the home screen stays usable.
            if (isFinishing() || isDestroyed()) return;
            appsLoaded = true;
            updateRow();
            ensureFocusSoon();
        });
    }

    private void ensureFocusSoon() {
        root.post(this::ensureFocus);
    }

    private void ensureFocus() {
        if (isFinishing() || isDestroyed()) return;
        View current = getCurrentFocus();
        if (current != null && current.isAttachedToWindow() && current.getVisibility() == View.VISIBLE) return;
        if (focusByTag(focusTag)) return;
        if (tilesRow.getChildCount() > 0) tilesRow.getChildAt(0).requestFocus();
    }

    private boolean focusByTag(String tag) {
        if (tag == null) return false;
        for (int i = 0; i < tilesRow.getChildCount(); i++) {
            View v = tilesRow.getChildAt(i);
            if (tag.equals(v.getTag()) && v.getVisibility() == View.VISIBLE) {
                v.requestFocus();
                return true;
            }
        }
        return false;
    }

    private void registerWatcher() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        registerReceiver(packageWatcher, filter);
        receiverRegistered = true;
    }

    private void unregisterWatcher() {
        if (!receiverRegistered) return;
        try {
            unregisterReceiver(packageWatcher);
        } catch (Exception ignored) {
        }
        receiverRegistered = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.hideSystemBars(this);
        registerWatcher();
        refreshFromPrefs();
        reloadApps();
        mainHandler.removeCallbacks(weatherTick);
        weatherTick.run();
        slideshow.start();
    }

    @Override
    protected void onPause() {
        unregisterWatcher();
        mainHandler.removeCallbacks(weatherTick);
        slideshow.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterWatcher();
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        repository.close();
        weatherService.close();
        slideshow.close();
        super.onDestroy();
    }

    private void onWeather(WeatherInfo info) {
        if (isFinishing() || isDestroyed()) return;
        weatherPanel.setWeather(info);
    }

    @Override
    public void onCategory(String category) {
        if (creditView != null) creditView.setText(getString(R.string.photo_credit, category));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString(STATE_FOCUS, focusTag);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.hideSystemBars(this);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SEARCH) {
            startActivity(new Intent(this, SearchActivity.class));
            return true;
        }
        int unicode = event.getUnicodeChar(event.getMetaState());
        if (unicode > 0) {
            char c = (char) unicode;
            if (Character.isLetterOrDigit(c)) {
                Intent intent = new Intent(this, SearchActivity.class);
                intent.putExtra(SearchActivity.EXTRA_QUERY, String.valueOf(Character.toLowerCase(c)));
                startActivity(intent);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        // Stay on the home screen; closing it would only restart the home app.
    }

    @Override
    public void onOpen(TileView tile) {
        AppEntry entry = tile.getEntry();
        if (entry != null) {
            Ui.launchApp(this, prefs, entry);
            return;
        }
        if (tile == moreTile) {
            startActivity(new Intent(this, AppGridActivity.class));
        } else if (tile == searchTile) {
            startActivity(new Intent(this, SearchActivity.class));
        }
    }

    @Override
    public void onOptions(TileView tile) {
        AppEntry entry = tile.getEntry();
        if (entry != null) {
            showAppMenu(entry);
        } else {
            showHomeMenu();
        }
    }

    private void showAppMenu(AppEntry entry) {
        showDialog(AppMenu.show(this, entry, prefs, false, this::refreshFromPrefs));
    }

    private void showHomeMenu() {
        final List<String> labels = new ArrayList<>();
        final List<Integer> actions = new ArrayList<>();
        if (hiddenAppCount() > 0) {
            labels.add(getString(R.string.restore_all_hidden));
            actions.add(ACTION_RESTORE);
        }
        labels.add(getString(R.string.screensaver_settings));
        actions.add(ACTION_DREAM_SETTINGS);
        labels.add(getString(R.string.about_aurora));
        actions.add(ACTION_ABOUT);
        showDialog(new AlertDialog.Builder(this)
                .setTitle(R.string.menu_title)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int action = actions.get(which);
                    if (action == ACTION_RESTORE) {
                        prefs.clearHidden();
                        Toast.makeText(this, R.string.hidden_apps_restored, Toast.LENGTH_SHORT).show();
                        refreshFromPrefs();
                    } else if (action == ACTION_DREAM_SETTINGS) {
                        Ui.openScreensaverSettings(this);
                    } else {
                        showAbout();
                    }
                })
                .create());
    }

    private void showAbout() {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(R.string.about_aurora)
                .setMessage(R.string.about_message)
                .setPositiveButton(android.R.string.ok, null)
                .create());
    }

    private void showDialog(AlertDialog newDialog) {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = newDialog;
        if (!dialog.isShowing()) dialog.show();
    }
}
