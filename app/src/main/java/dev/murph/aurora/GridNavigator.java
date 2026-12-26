package dev.murph.aurora;

/** Pure D-pad movement math for a fixed-column grid. */
public final class GridNavigator {
    public static final int DIR_LEFT = 0;
    public static final int DIR_UP = 1;
    public static final int DIR_RIGHT = 2;
    public static final int DIR_DOWN = 3;

    private GridNavigator() {}

    /**
     * Returns the new index for a move. Returns the same index when the move
     * would leave the grid.
     */
    public static int move(int index, int columns, int count, int direction) {
        if (index < 0 || index >= count || columns <= 0) return index;
        switch (direction) {
            case DIR_LEFT:
                return (index % columns == 0) ? index : index - 1;
            case DIR_RIGHT: {
                int next = index + 1;
                return (index % columns == columns - 1 || next >= count) ? index : next;
            }
            case DIR_UP:
                return index < columns ? index : index - columns;
            case DIR_DOWN: {
                int next = index + columns;
                return next < count ? next : index;
            }
            default:
                return index;
        }
    }

    /** Total content height for {@code count} tiles; 0 when empty. */
    public static int contentHeight(int count, int columns, int cellHeight, int gap) {
        if (count <= 0 || columns <= 0) return 0;
        int rows = (count + columns - 1) / columns;
        return rows * cellHeight + (rows - 1) * gap;
    }

    /**
     * Clamps a scroll offset into the valid range for the current content.
     * This is what keeps a shrunk (filtered) list visible: a scroll offset
     * from the longer list must not leave an empty viewport.
     */
    public static int clampScroll(int scrollY, int contentHeight, int viewportHeight) {
        if (viewportHeight <= 0) return 0;
        int maxScroll = Math.max(0, contentHeight - viewportHeight);
        return Math.max(0, Math.min(scrollY, maxScroll));
    }

    /** Scroll offset that makes {@code index}'s row visible, clamped to content. */
    public static int revealScroll(int index, int columns, int count, int cellHeight,
                                   int gap, int viewportHeight, int currentScroll) {
        int content = contentHeight(count, columns, cellHeight, gap);
        int clamped = clampScroll(currentScroll, content, viewportHeight);
        if (index < 0 || index >= count || columns <= 0 || viewportHeight <= 0) return clamped;
        int top = (index / columns) * (cellHeight + gap);
        int bottom = top + cellHeight;
        int target = clamped;
        if (top < clamped) {
            target = top;
        } else if (bottom > clamped + viewportHeight) {
            target = bottom - viewportHeight;
        }
        return clampScroll(target, content, viewportHeight);
    }

    /**
     * At a grid edge only UP leaves the grid (to the chips row / search field
     * above it). Left/right/down edges are consumed so focus cannot escape
     * sideways or downwards to an unpredictable view. Movement itself still
     * clamps; it never wraps.
     */
    public static boolean edgeLeavesGrid(int direction) {
        return direction == DIR_UP;
    }

    /** Clamps a remembered focus index into a possibly shrunk list; -1 if empty. */
    public static int clampIndex(int index, int count) {
        if (count <= 0) return -1;
        return Math.max(0, Math.min(index, count - 1));
    }
}
