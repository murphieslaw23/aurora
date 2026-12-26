package dev.murph.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.SearchManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** In-launcher app search. Works with typed text, hardware keyboards, and ACTION_SEARCH. */
public final class SearchActivity extends Activity implements AppGridView.Host {
    public static final String EXTRA_QUERY = "dev.murph.aurora.extra.QUERY";

    private static final String STATE_QUERY = "query";
    private static final String STATE_SELECTION = "selection";
    private static final String STATE_FOCUS_GRID = "focus_grid";
    private static final String STATE_FOCUS_KEY = "focus_key";
    private static final String STATE_FOCUS_INDEX = "focus_index";
    private static final String STATE_SCROLL_Y = "scroll_y";

    private AppPrefs prefs;
    private AppRepository repository;
    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<AppEntry> visibleApps = new ArrayList<>();
    private final Set<String> pinnedKeys = new HashSet<>();
    private final Set<String> hiddenKeys = new HashSet<>();

    private EditText input;
    private AppGridView grid;
    private TextView countView;
    private TextView emptyView;
    private ChipView retryChip;
    private boolean loaded;
    private boolean loadError;
    private boolean resumed;
    private boolean reloadOnResume;
    private boolean keyboardRequested;
    private boolean restoreGridFocus;
    private String lastFocusedKey;
    private int lastFocusedIndex = -1;
    private int restoredScrollY;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.hideSystemBars(this);
        prefs = new AppPrefs(this);
        repository = new AppRepository(this);
        buildUi();

        String query = "";
        int selection = -1;
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_QUERY)) {
            // Recreation: the user's query/focus/scroll win over the intent.
            query = savedInstanceState.getString(STATE_QUERY, "");
            selection = savedInstanceState.getInt(STATE_SELECTION, -1);
            restoreGridFocus = savedInstanceState.getBoolean(STATE_FOCUS_GRID, false);
            lastFocusedKey = savedInstanceState.getString(STATE_FOCUS_KEY);
            lastFocusedIndex = savedInstanceState.getInt(STATE_FOCUS_INDEX, -1);
            restoredScrollY = savedInstanceState.getInt(STATE_SCROLL_Y, 0);
        } else {
            Intent intent = getIntent();
            if (intent != null) {
                if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
                    String q = intent.getStringExtra(SearchManager.QUERY);
                    if (q != null) query = q;
                }
                String extra = intent.getStringExtra(EXTRA_QUERY);
                if (extra != null && !extra.isEmpty()) query = extra;
            }
        }
        if (!query.isEmpty()) {
            input.setText(query);
            input.setSelection(selection >= 0
                    ? Math.min(selection, input.length()) : input.length());
        }
        if (!restoreGridFocus) {
            input.post(() -> {
                if (!isFinishing() && !isDestroyed() && resumed) input.requestFocus();
            });
        }
        updateStateViews(UiState.LOADING, 0, query);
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
                applyFilter();
            }

            @Override
            public void onError() {
                if (isFinishing() || isDestroyed()) return;
                loadError = true;
                applyFilter();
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
        title.setText(R.string.search_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setLetterSpacing(0.18f);
        title.setTextColor(getColor(R.color.accent));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title);
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        countView = new TextView(this);
        countView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        countView.setTextColor(getColor(R.color.text_dim));
        // Announce result-count changes to TalkBack as the query changes.
        countView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(countView);
        content.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(R.string.search_field_hint);
        input.setHintTextColor(getColor(R.color.text_dim));
        input.setTextColor(getColor(R.color.text));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        input.setBackgroundResource(R.drawable.bg_search_field);
        input.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        int inputHeight = Math.round(Ui.dp(this, 56)
                * UiState.clampFontScale(getResources().getConfiguration().fontScale));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, inputHeight);
        inputLp.topMargin = Ui.dp(this, 12);
        content.addView(input, inputLp);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter();
            }
        });
        input.setOnClickListener(v -> showKeyboard());
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                hideKeyboard();
                if (grid.getCount() > 0) grid.focusIndex(0);
                return true;
            }
            return false;
        });

        FrameLayout gridFrame = new FrameLayout(this);
        grid = new AppGridView(this);
        grid.setHost(this);
        gridFrame.addView(grid, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout stateBox = new LinearLayout(this);
        stateBox.setOrientation(LinearLayout.VERTICAL);
        stateBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyView = new TextView(this);
        emptyView.setText(R.string.search_empty);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setTextColor(getColor(R.color.text_dim));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        stateBox.addView(emptyView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        retryChip = new ChipView(this);
        retryChip.bind(getString(R.string.action_retry), getDrawable(R.drawable.ic_grid));
        retryChip.setOnClickListener(v -> {
            loadError = false;
            updateStateViews(UiState.LOADING, 0, currentQuery());
            loadApps();
            input.requestFocus();
        });
        retryChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        retryLp.topMargin = Ui.dp(this, 12);
        stateBox.addView(retryChip, retryLp);
        gridFrame.addView(stateBox, new FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        gridLp.topMargin = Ui.dp(this, 12);
        content.addView(gridFrame, gridLp);

        TextView hint = new TextView(this);
        hint.setText(R.string.search_hint_footer);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setTextColor(getColor(R.color.text_dim));
        content.addView(hint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        root.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private String currentQuery() {
        return input == null || input.getText() == null ? "" : input.getText().toString();
    }

    private void loadPrefs() {
        pinnedKeys.clear();
        pinnedKeys.addAll(prefs.pinned());
        hiddenKeys.clear();
        hiddenKeys.addAll(prefs.hidden());
    }

    /** Loading/empty/error are distinct; error offers Retry. */
    private void updateStateViews(int state, int resultCount, String query) {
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
                emptyView.setText(AppSearch.normalize(query).isEmpty()
                        ? R.string.grid_empty : R.string.search_empty);
                countView.setText(getString(R.string.result_count, 0));
                break;
            default:
                countView.setText(loadError
                        ? getString(R.string.apps_load_error)
                        : AppSearch.normalize(query).isEmpty()
                                ? getString(R.string.app_count, resultCount)
                                : getString(R.string.result_count, resultCount));
                break;
        }
    }

    private void applyFilter() {
        if (input == null || grid == null) return;
        loadPrefs();
        visibleApps.clear();
        for (AppEntry app : allApps) {
            if (!hiddenKeys.contains(app.key)) visibleApps.add(app);
        }
        String query = currentQuery();
        List<AppEntry> results = loaded ? AppSearch.filter(visibleApps, query) : new ArrayList<>();

        boolean gridFocused = grid.getFocusedChild() != null;
        if (gridFocused) {
            String key = grid.getFocusedKey();
            if (key != null) lastFocusedKey = key;
            lastFocusedIndex = grid.getFocusedIndex();
        }
        // setApps reuses tiles and clamps scroll, so filtering from a
        // scrolled position cannot leave an empty viewport.
        grid.setApps(results, pinnedKeys);
        int state = UiState.resolve(loaded, loadError, results.isEmpty());
        updateStateViews(state, results.size(), query);

        // Async callbacks / background updates must not move focus; the
        // next onResume re-applies the filter and restores focus then.
        if (!resumed) return;
        if (state == UiState.ERROR) {
            restoreGridFocus = false;
            // Defined focus, but do not yank it from the search field while
            // the user is typing; Retry is reachable with D-pad down.
            if (!input.hasFocus()) retryChip.requestFocus();
            return;
        }
        if (state != UiState.READY) {
            restoreGridFocus = false;
            input.requestFocus();
            return;
        }
        if (gridFocused || restoreGridFocus) {
            restoreGridFocus = false;
            int desired = GridNavigator.clampIndex(lastFocusedIndex, results.size());
            int found = grid.indexOfKey(lastFocusedKey);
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
    }

    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Ui.hideSystemBars(this);
        if (reloadOnResume) {
            // Returning from an app/menu target: reload so installs,
            // removals, pins, and hides are reflected; query is preserved.
            reloadOnResume = false;
            applyFilter();
            loadApps();
        } else if (loaded || loadError) {
            applyFilter();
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
        outState.putString(STATE_QUERY, currentQuery());
        outState.putInt(STATE_SELECTION, input == null ? -1 : input.getSelectionStart());
        boolean gridFocused = grid != null && grid.getFocusedChild() != null;
        outState.putBoolean(STATE_FOCUS_GRID, gridFocused || restoreGridFocus);
        String key = grid == null ? null : grid.getFocusedKey();
        outState.putString(STATE_FOCUS_KEY, key != null ? key : lastFocusedKey);
        outState.putInt(STATE_FOCUS_INDEX,
                grid != null && grid.getFocusedIndex() >= 0
                        ? grid.getFocusedIndex() : lastFocusedIndex);
        outState.putInt(STATE_SCROLL_Y, grid == null ? 0 : grid.getScrollY());
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null) return;
        String query = null;
        if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
            query = intent.getStringExtra(SearchManager.QUERY);
        }
        String extra = intent.getStringExtra(EXTRA_QUERY);
        if (extra != null) query = extra;
        if (query != null) {
            restoreGridFocus = false;
            input.setText(query);
            input.setSelection(input.length());
            input.requestFocus();
        }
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
        if (!hasFocus) return;
        Ui.hideSystemBars(this);
        // NOTE (device check): whether the soft keyboard should auto-open on
        // Fire TV is a product/device question, left as-is here.
        if (!keyboardRequested && input != null && !restoreGridFocus) {
            keyboardRequested = true;
            input.postDelayed(() -> {
                if (!isFinishing() && resumed && input.hasFocus()) showKeyboard();
            }, 200L);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int key = event.getKeyCode();
            boolean inputFocused = input.hasFocus();
            boolean gridFocused = grid.getFocusedChild() != null;
            if (key == KeyEvent.KEYCODE_DPAD_DOWN && inputFocused) {
                if (grid.getCount() > 0 && grid.getVisibility() == View.VISIBLE) {
                    hideKeyboard();
                    int desired = GridNavigator.clampIndex(lastFocusedIndex, grid.getCount());
                    int found = grid.indexOfKey(lastFocusedKey);
                    grid.focusIndex(found >= 0 ? found : Math.max(0, desired));
                    return true;
                }
                if (retryChip.getVisibility() == View.VISIBLE) {
                    retryChip.requestFocus();
                    return true;
                }
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP && gridFocused && grid.isAtTopRow()) {
                input.requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP && retryChip.hasFocus()) {
                input.requestFocus();
                return true;
            }
            if (gridFocused) {
                int unicode = event.getUnicodeChar(event.getMetaState());
                if (unicode > 0) {
                    char c = (char) unicode;
                    if (Character.isLetterOrDigit(c) || c == ' ') {
                        input.requestFocus();
                        if (input.getText() != null) input.getText().append(c);
                        input.setSelection(input.length());
                        return true;
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onOpen(AppEntry entry, TileView tile) {
        lastFocusedKey = entry.key;
        lastFocusedIndex = grid.getFocusedIndex();
        // Only leave search when the app actually started.
        if (Ui.launchApp(this, prefs, entry)) finish();
    }

    @Override
    public void onOptions(AppEntry entry, TileView tile) {
        lastFocusedKey = entry.key;
        lastFocusedIndex = grid.getFocusedIndex();
        dialog = AppMenu.show(this, entry, prefs, false, this::applyFilter);
    }
}
