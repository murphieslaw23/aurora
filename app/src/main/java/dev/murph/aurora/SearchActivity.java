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
    private boolean loaded;
    private boolean keyboardRequested;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.hideSystemBars(this);
        prefs = new AppPrefs(this);
        repository = new AppRepository(this);
        buildUi();

        String query = "";
        Intent intent = getIntent();
        if (intent != null) {
            if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
                String q = intent.getStringExtra(SearchManager.QUERY);
                if (q != null) query = q;
            }
            String extra = intent.getStringExtra(EXTRA_QUERY);
            if (extra != null && !extra.isEmpty()) query = extra;
        }
        if (!query.isEmpty()) {
            input.setText(query);
            input.setSelection(input.length());
        }
        input.post(() -> {
            if (!isFinishing()) input.requestFocus();
        });
        repository.load(apps -> {
            if (isFinishing() || isDestroyed()) return;
            allApps.clear();
            allApps.addAll(apps);
            loaded = true;
            applyFilter();
        }, error -> {
            if (isFinishing() || isDestroyed()) return;
            loaded = true;
            applyFilter();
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
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 56));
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
        emptyView = new TextView(this);
        emptyView.setText(R.string.search_empty);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        emptyView.setTextColor(getColor(R.color.text_dim));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        gridFrame.addView(emptyView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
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

    private void loadPrefs() {
        pinnedKeys.clear();
        pinnedKeys.addAll(prefs.pinned());
        hiddenKeys.clear();
        hiddenKeys.addAll(prefs.hidden());
    }

    private void applyFilter() {
        if (!loaded || input == null) return;
        loadPrefs();
        visibleApps.clear();
        for (AppEntry app : allApps) {
            if (!app.matchesAny(hiddenKeys)) visibleApps.add(app);
        }
        String query = input.getText() == null ? "" : input.getText().toString();
        List<AppEntry> results = AppSearch.filter(visibleApps, query);
        boolean gridFocused = grid.getFocusedChild() != null;
        grid.setApps(results, pinnedKeys);
        boolean empty = results.isEmpty();
        grid.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            input.requestFocus();
        } else if (gridFocused) {
            grid.post(() -> {
                if (!isFinishing() && grid.getCount() > 0) grid.focusIndex(0);
            });
        }
        if (AppSearch.normalize(query).isEmpty()) {
            countView.setText(getString(R.string.app_count, results.size()));
        } else {
            countView.setText(getString(R.string.result_count, results.size()));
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
        if (!keyboardRequested && input != null) {
            keyboardRequested = true;
            input.postDelayed(() -> {
                if (!isFinishing() && input.hasFocus()) showKeyboard();
            }, 200L);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int key = event.getKeyCode();
            boolean inputFocused = input.hasFocus();
            boolean gridFocused = grid.getFocusedChild() != null;
            if (key == KeyEvent.KEYCODE_DPAD_DOWN && inputFocused && grid.getCount() > 0) {
                hideKeyboard();
                grid.focusIndex(0);
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP && gridFocused && grid.isAtTopRow()) {
                input.requestFocus();
                return true;
            }
            if (gridFocused) {
                int unicode = event.getUnicodeChar(event.getMetaState());
                if (unicode > 0) {
                    char c = (char) unicode;
                    if (Character.isLetterOrDigit(c) || c == ' ') {
                        input.requestFocus();
                        input.getText().append(c);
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
        Ui.launchApp(this, prefs, entry);
        finish();
    }

    @Override
    public void onOptions(AppEntry entry, TileView tile) {
        dialog = AppMenu.show(this, entry, prefs, false, this::applyFilter);
    }
}
