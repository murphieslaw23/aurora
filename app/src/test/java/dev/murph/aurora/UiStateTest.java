package dev.murph.aurora;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UiStateTest {
    @Test
    public void loadingEmptyErrorAndReadyAreDistinct() {
        assertEquals(UiState.LOADING, UiState.resolve(false, false, true));
        assertEquals(UiState.LOADING, UiState.resolve(false, false, false));
        assertEquals(UiState.ERROR, UiState.resolve(false, true, true));
        assertEquals(UiState.ERROR, UiState.resolve(true, true, true));
        assertEquals(UiState.EMPTY, UiState.resolve(true, false, true));
        assertEquals(UiState.READY, UiState.resolve(true, false, false));
        // A failed reload with apps still on screen is ready-with-error, not empty.
        assertEquals(UiState.READY, UiState.resolve(true, true, false));
    }

    @Test
    public void fontScaleFactorIsBounded() {
        assertEquals(1f, UiState.clampFontScale(0.85f), 0.001f);
        assertEquals(1f, UiState.clampFontScale(1f), 0.001f);
        assertEquals(1.15f, UiState.clampFontScale(1.15f), 0.001f);
        assertEquals(1.3f, UiState.clampFontScale(2f), 0.001f);
        assertEquals(1f, UiState.clampFontScale(Float.NaN), 0.001f);
    }
}
