package dev.murph.aurora;

/** Pure loading/empty/error state resolution shared by Home, grid, and search. */
public final class UiState {
    public static final int LOADING = 0;
    public static final int READY = 1;
    public static final int EMPTY = 2;
    public static final int ERROR = 3;

    private UiState() {}

    /**
     * @param loaded a load has completed successfully at least once
     * @param error  the most recent load failed
     * @param empty  there is currently nothing to show
     *               A failed reload that still has apps on screen stays READY
     *               (callers surface the error alongside the content); only an
     *               error with nothing to show is the ERROR state.
     */
    public static int resolve(boolean loaded, boolean error, boolean empty) {
        if (error && empty) return ERROR;
        if (!loaded) return LOADING;
        return empty ? EMPTY : READY;
    }

    /** Bounded font-scale factor for fixed-height tiles/chips: 1.0–1.3. */
    public static float clampFontScale(float fontScale) {
        if (Float.isNaN(fontScale) || fontScale < 1f) return 1f;
        return Math.min(fontScale, 1.3f);
    }
}
