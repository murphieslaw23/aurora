package dev.murph.aurora;

import android.content.Context;
import android.view.KeyEvent;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** A D-pad friendly, fixed-column grid of app tiles with vertical scrolling. */
public final class AppGridView extends ViewGroup implements TileView.Listener {
    public interface Host {
        void onOpen(AppEntry entry, TileView tile);

        void onOptions(AppEntry entry, TileView tile);
    }

    public static final int COLUMNS = 5;

    private final List<TileView> tiles = new ArrayList<>();
    private final int gap;
    private final int cellHeight;
    private final int columns = COLUMNS;
    private Host host;
    private int cellWidth;

    public AppGridView(Context context) {
        super(context);
        setFocusable(false);
        float d = getResources().getDisplayMetrics().density;
        gap = Math.round(12 * d);
        // Grow (bounded) with large font scale so two-line labels fit.
        float fontFactor = UiState.clampFontScale(getResources().getConfiguration().fontScale);
        cellHeight = Math.round(112 * fontFactor * d);
    }

    public void setHost(Host host) {
        this.host = host;
    }

    public void setApps(List<AppEntry> apps, Set<String> pinnedKeys) {
        setApps(apps, pinnedKeys, false);
    }

    /**
     * Replaces the tiles, reusing existing TileViews by position instead of
     * rebuilding the whole grid on every filter/resume update. Focus is not
     * moved here (a reused focused tile keeps focus); the caller decides
     * which tile to focus afterwards (see focusIndex/focusKey). Scroll is
     * clamped immediately so a shrunk list cannot leave an empty viewport.
     *
     * @param restoreMode tiles restore hidden apps instead of launching
     */
    public void setApps(List<AppEntry> apps, Set<String> pinnedKeys, boolean restoreMode) {
        int count = apps == null ? 0 : apps.size();
        // Remove surplus tiles from the end.
        while (tiles.size() > count) {
            TileView surplus = tiles.remove(tiles.size() - 1);
            removeView(surplus);
        }
        for (int i = 0; i < count; i++) {
            AppEntry app = apps.get(i);
            TileView tv;
            if (i < tiles.size()) {
                tv = tiles.get(i);
            } else {
                tv = new TileView(getContext());
                tv.setListener(this);
                tv.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) revealRow(indexOfChild(v));
                });
                addView(tv);
                tiles.add(tv);
            }
            tv.bindApp(app, pinnedKeys != null && pinnedKeys.contains(app.key), restoreMode);
        }
        clampScrollToContent();
        requestLayout();
    }

    public int getCount() {
        return tiles.size();
    }

    public boolean isAtTopRow() {
        int i = getFocusedIndex();
        return i >= 0 && i < columns;
    }

    public int getFocusedIndex() {
        return indexOfChild(getFocusedChild());
    }

    /** Key of the focused app, or null when no tile is focused. */
    public String getFocusedKey() {
        int i = getFocusedIndex();
        if (i < 0 || i >= tiles.size()) return null;
        AppEntry entry = tiles.get(i).getEntry();
        return entry == null ? null : entry.key;
    }

    public int indexOfKey(String key) {
        if (key == null) return -1;
        for (int i = 0; i < tiles.size(); i++) {
            AppEntry entry = tiles.get(i).getEntry();
            if (entry != null && key.equals(entry.key)) return i;
        }
        return -1;
    }

    public boolean focusKey(String key) {
        int i = indexOfKey(key);
        if (i < 0) return false;
        focusIndex(i);
        return true;
    }

    public void focusIndex(int index) {
        if (index < 0 || index >= tiles.size()) return;
        TileView tv = tiles.get(index);
        tv.requestFocus();
        revealRow(index);
    }

    /** Restores a saved scroll offset, clamped to the current content. */
    public void setScrollYClamped(int scrollY) {
        int target = GridNavigator.clampScroll(scrollY, contentHeight(), getHeight());
        if (target != getScrollY()) scrollTo(0, target);
    }

    private void clampScrollToContent() {
        if (getHeight() <= 0) return; // onLayout clamps once height is known
        setScrollYClamped(getScrollY());
    }

    private void revealRow(int index) {
        if (index < 0 || index >= tiles.size() || getHeight() <= 0) return;
        int target = GridNavigator.revealScroll(index, columns, tiles.size(),
                cellHeight, gap, getHeight(), getScrollY());
        if (target != getScrollY()) scrollTo(0, target);
    }

    private int contentHeight() {
        return GridNavigator.contentHeight(tiles.size(), columns, cellHeight, gap);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int avail = width - getPaddingLeft() - getPaddingRight();
        cellWidth = Math.max(1, (avail - (columns - 1) * gap) / columns);
        int total = contentHeight() + getPaddingTop() + getPaddingBottom();
        int measuredHeight = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED ? total : height;
        setMeasuredDimension(width, measuredHeight);
        int childW = MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY);
        int childH = MeasureSpec.makeMeasureSpec(cellHeight, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(childW, childH);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int paddingLeft = getPaddingLeft();
        int paddingTop = getPaddingTop();
        for (int i = 0; i < getChildCount(); i++) {
            int row = i / columns;
            int col = i % columns;
            int x = paddingLeft + col * (cellWidth + gap);
            int y = paddingTop + row * (cellHeight + gap);
            getChildAt(i).layout(x, y, x + cellWidth, y + cellHeight);
        }
        // Height may have changed (or first layout after a shrink): never
        // leave the viewport scrolled past the end of the content.
        clampScrollToContent();
        int focused = getFocusedIndex();
        if (focused >= 0) revealRow(focused);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int dir = direction(event.getKeyCode());
            int current = getFocusedIndex();
            if (dir >= 0 && current >= 0) {
                int next = GridNavigator.move(current, columns, tiles.size(), dir);
                if (next != current) {
                    focusIndex(next);
                    return true;
                }
                // At a grid edge (movement clamps, never wraps): only UP
                // leaves the grid, to the chips/search field above. Other
                // edges are consumed consistently so focus cannot escape
                // sideways/downwards to an unpredictable view.
                return !GridNavigator.edgeLeavesGrid(dir);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private static int direction(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return GridNavigator.DIR_LEFT;
            case KeyEvent.KEYCODE_DPAD_UP:
                return GridNavigator.DIR_UP;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return GridNavigator.DIR_RIGHT;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return GridNavigator.DIR_DOWN;
            default:
                return -1;
        }
    }

    @Override
    public void onOpen(TileView tile) {
        AppEntry entry = tile.getEntry();
        if (host != null && entry != null) host.onOpen(entry, tile);
    }

    @Override
    public void onOptions(TileView tile) {
        AppEntry entry = tile.getEntry();
        if (host != null && entry != null) host.onOptions(entry, tile);
    }
}
