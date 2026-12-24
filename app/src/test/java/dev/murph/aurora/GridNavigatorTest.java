package dev.murph.aurora;

import static org.junit.Assert.assertEquals;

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
}
