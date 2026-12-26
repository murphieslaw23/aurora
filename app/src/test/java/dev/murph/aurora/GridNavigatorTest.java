package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GridNavigatorTest {
    private static final int COLS = 5;

    @Test
    public void leftAndRightMoveWithinARow() {
        assertEquals(1, GridNavigator.move(0, COLS, 12, GridNavigator.DIR_RIGHT));
        assertEquals(0, GridNavigator.move(1, COLS, 12, GridNavigator.DIR_LEFT));
        assertEquals(9, GridNavigator.move(8, COLS, 12, GridNavigator.DIR_RIGHT));
    }

    @Test
    public void edgesDoNotWrap() {
        assertEquals(0, GridNavigator.move(0, COLS, 12, GridNavigator.DIR_LEFT));
        assertEquals(4, GridNavigator.move(4, COLS, 12, GridNavigator.DIR_RIGHT));
        assertEquals(5, GridNavigator.move(5, COLS, 12, GridNavigator.DIR_LEFT));
        assertEquals(9, GridNavigator.move(9, COLS, 12, GridNavigator.DIR_RIGHT));
    }

    @Test
    public void upAndDownMoveByOneRowWithClamping() {
        assertEquals(7, GridNavigator.move(2, COLS, 12, GridNavigator.DIR_DOWN));
        assertEquals(11, GridNavigator.move(11, COLS, 12, GridNavigator.DIR_DOWN));
        assertEquals(2, GridNavigator.move(7, COLS, 12, GridNavigator.DIR_UP));
        assertEquals(1, GridNavigator.move(1, COLS, 12, GridNavigator.DIR_UP));
        assertEquals(10, GridNavigator.move(10, COLS, 12, GridNavigator.DIR_DOWN));
    }

    @Test
    public void partialLastRowClampsCorrectly() {
        assertEquals(6, GridNavigator.move(6, COLS, 7, GridNavigator.DIR_RIGHT));
        assertEquals(6, GridNavigator.move(6, COLS, 7, GridNavigator.DIR_DOWN));
        assertEquals(1, GridNavigator.move(6, COLS, 7, GridNavigator.DIR_UP));
        assertEquals(5, GridNavigator.move(5, COLS, 7, GridNavigator.DIR_LEFT));
        assertEquals(6, GridNavigator.move(5, COLS, 7, GridNavigator.DIR_RIGHT));
    }

    @Test
    public void singleItemNeverMoves() {
        for (int dir = 0; dir <= 3; dir++) {
            assertEquals(0, GridNavigator.move(0, COLS, 1, dir));
        }
        assertEquals(-1, GridNavigator.move(-1, COLS, 1, GridNavigator.DIR_RIGHT));
        assertEquals(3, GridNavigator.move(3, COLS, 0, GridNavigator.DIR_LEFT));
    }

    @Test
    public void scrollClampsWhenListShrinksBelowViewport() {
        // 3 rows of 112 + 2 gaps of 12 = 360 content in a 300 viewport.
        assertEquals(360, GridNavigator.contentHeight(13, COLS, 112, 12));
        assertEquals(0, GridNavigator.contentHeight(0, COLS, 112, 12));
        // Scrolled far down, then filtered to one row: back to the top so
        // the matching results are visible instead of an empty viewport.
        assertEquals(0, GridNavigator.clampScroll(900, 112, 300));
        assertEquals(60, GridNavigator.clampScroll(900, 360, 300));
        assertEquals(120, GridNavigator.clampScroll(120, 900, 300));
        assertEquals(0, GridNavigator.clampScroll(-50, 900, 300));
        assertEquals(0, GridNavigator.clampScroll(120, 900, 0));
    }

    @Test
    public void revealScrollKeepsRowVisibleAndClamped() {
        // Row 4 (index 20): top 4*124=496, bottom 608, viewport 300.
        assertEquals(308, GridNavigator.revealScroll(20, COLS, 25, 112, 12, 300, 0));
        // Already visible: unchanged.
        assertEquals(308, GridNavigator.revealScroll(20, COLS, 25, 112, 12, 300, 308));
        // Row above the viewport: scroll up to its top.
        assertEquals(0, GridNavigator.revealScroll(0, COLS, 25, 112, 12, 300, 308));
        // Last partial row never scrolls past the content end.
        int content = GridNavigator.contentHeight(22, COLS, 112, 12);
        assertEquals(content - 300,
                GridNavigator.revealScroll(21, COLS, 22, 112, 12, 300, 0));
        // Invalid inputs keep a clamped current scroll.
        assertEquals(0, GridNavigator.revealScroll(-1, COLS, 0, 112, 12, 300, 500));
    }

    @Test
    public void onlyUpLeavesTheGridAtAnEdge() {
        assertTrue(GridNavigator.edgeLeavesGrid(GridNavigator.DIR_UP));
        assertFalse(GridNavigator.edgeLeavesGrid(GridNavigator.DIR_LEFT));
        assertFalse(GridNavigator.edgeLeavesGrid(GridNavigator.DIR_RIGHT));
        assertFalse(GridNavigator.edgeLeavesGrid(GridNavigator.DIR_DOWN));
        assertFalse(GridNavigator.edgeLeavesGrid(-1));
    }

    @Test
    public void focusIndexClampsIntoShrunkList() {
        assertEquals(2, GridNavigator.clampIndex(9, 3));
        assertEquals(0, GridNavigator.clampIndex(-4, 3));
        assertEquals(1, GridNavigator.clampIndex(1, 3));
        assertEquals(-1, GridNavigator.clampIndex(0, 0));
    }
}
