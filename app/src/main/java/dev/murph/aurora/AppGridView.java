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
        cellHeight = Math.round(112 * d);
    }

    public void setHost(Host host) {
        this.host = host;
    }

    /**
     * Replaces the tiles. Focus is not changed here; the caller decides which
     * tile to focus after the rebuild (see focusIndex).
     */
    public void setApps(List<AppEntry> apps, Set<String> pinnedKeys) {
        removeAllViews();
        tiles.clear();
        if (apps != null) {
            for (AppEntry app : apps) {
                TileView tv = new TileView(getContext());
                tv.setListener(this);
                tv.bindApp(app, pinnedKeys != null && pinnedKeys.contains(app.key));
                tv.setOnFocusChangeListener((v, hasFocus) -> {
                    if (hasFocus) revealRow(indexOfChild(v));
                });
                addView(tv);
                tiles.add(tv);
            }
        }
        cellWidth = 0;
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

    public void focusIndex(int index) {
        if (index < 0 || index >= tiles.size()) return;
        TileView tv = tiles.get(index);
        tv.requestFocus();
        revealRow(index);
    }

    private void revealRow(int index) {
        if (index < 0 || index >= tiles.size() || cellWidth <= 0 || getHeight() <= 0) return;
        int row = index / columns;
        int top = row * (cellHeight + gap);
        int bottom = top + cellHeight;
        int viewTop = getScrollY();
        int viewBottom = viewTop + getHeight();
        int target = viewTop;
        if (top < viewTop) {
            target = top;
        } else if (bottom > viewBottom) {
            target = bottom - getHeight();
        }
        int maxScroll = Math.max(0, contentHeight() - getHeight());
        target = Math.max(0, Math.min(target, maxScroll));
        if (target != viewTop) scrollTo(0, target);
    }

    private int contentHeight() {
        if (tiles.isEmpty()) return 0;
        int rows = (tiles.size() + columns - 1) / columns;
        return rows * cellHeight + (rows - 1) * gap;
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
                // At a grid edge: let the parent handle leaving the grid.
                return false;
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
