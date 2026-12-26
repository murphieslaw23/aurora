package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class LoadCoordinatorTest {
    @Test
    public void repeatedLoadsJoinInFlightWork() {
        LoadCoordinator<String> c = new LoadCoordinator<>();
        int token = c.beginCurrent("first");
        assertTrue(token > 0);
        assertEquals(0, c.beginCurrent("second"));
        assertEquals(0, c.beginCurrent("third"));
        assertTrue(c.isCurrent(token));
        LoadCoordinator.Result<String> r = c.complete(token);
        assertEquals(Arrays.asList("first", "second", "third"), r.callbacks);
        assertEquals(0, r.rerunToken);
        assertFalse(c.isCurrent(token));
    }

    @Test
    public void nextRunLoadsAreCoalescedIntoOneRerun() {
        LoadCoordinator<String> c = new LoadCoordinator<>();
        int token = c.beginNext("first");
        assertTrue(token > 0);
        assertEquals(0, c.beginNext("second"));
        assertEquals(0, c.beginNext("third"));
        LoadCoordinator.Result<String> r = c.complete(token);
        assertEquals(Arrays.asList("first"), r.callbacks);
        assertTrue(r.rerunToken > 0);
        assertTrue(c.isCurrent(r.rerunToken));
        LoadCoordinator.Result<String> r2 = c.complete(r.rerunToken);
        assertEquals(Arrays.asList("second", "third"), r2.callbacks);
        assertEquals(0, r2.rerunToken);
    }

    @Test
    public void loadAfterCloseIsRejectedNotThrown() {
        LoadCoordinator<String> c = new LoadCoordinator<>();
        int token = c.beginCurrent("first");
        c.close();
        assertTrue(c.isClosed());
        assertEquals(-1, c.beginCurrent("late"));
        assertEquals(-1, c.beginNext("late"));
        // A stale completion after close delivers to nobody.
        assertTrue(c.complete(token).callbacks.isEmpty());
        assertFalse(c.isCurrent(token));
    }

    @Test
    public void staleTokenCompletesNothing() {
        LoadCoordinator<String> c = new LoadCoordinator<>();
        int token = c.beginCurrent("first");
        assertTrue(c.complete(token + 999).callbacks.isEmpty());
        assertTrue(c.isCurrent(token));
        assertEquals(Arrays.asList("first"), c.complete(token).callbacks);
        // Completing twice is a no-op.
        assertTrue(c.complete(token).callbacks.isEmpty());
    }
}
