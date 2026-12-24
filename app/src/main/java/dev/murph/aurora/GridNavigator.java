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
}
