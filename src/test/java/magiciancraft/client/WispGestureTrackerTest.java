package magiciancraft.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WispGestureTrackerTest {
    @Test
    void singleTapIsDelayedForDoubleTapWindow() {
        WispGestureTracker tracker = new WispGestureTracker();
        tracker.press(0L);
        tracker.release(50_000_000L);
        assertNull(tracker.tick(399_999_999L));
        assertEquals(WispGestureTracker.Gesture.TAP, tracker.tick(400_000_000L));
        assertNull(tracker.tick(401_000_000L));
    }

    @Test
    void doubleTapWithinWindowDoesNotSummonFirst() {
        WispGestureTracker tracker = new WispGestureTracker();
        tracker.press(0L);
        tracker.release(50_000_000L);
        tracker.press(100_000_000L);
        tracker.release(150_000_000L);
        assertEquals(WispGestureTracker.Gesture.DOUBLE_TAP, tracker.tick(150_000_000L));
        assertNull(tracker.tick(500_000_000L));
    }

    @Test
    void holdDismissesOnceAndReleaseDoesNotTap() {
        WispGestureTracker tracker = new WispGestureTracker();
        tracker.press(0L);
        assertNull(tracker.tick(WispGestureTracker.HOLD_NANOS - 1L));
        assertEquals(WispGestureTracker.Gesture.DISMISS,
                tracker.tick(WispGestureTracker.HOLD_NANOS));
        tracker.release(WispGestureTracker.HOLD_NANOS + 1L);
        assertNull(tracker.tick(WispGestureTracker.HOLD_NANOS + 2L));
    }

    @Test
    void repeatIsSustainedHoldAndDoesNotCreateTap() {
        WispGestureTracker tracker = new WispGestureTracker();
        tracker.repeat(0L);
        assertEquals(WispGestureTracker.Gesture.DISMISS, tracker.tick(0L));
        tracker.release(1L);
        assertNull(tracker.tick(1_000_000_000L));

        tracker.press(2_000_000_000L);
        tracker.repeat(2_100_000_000L);
        tracker.release(2_100_000_000L);
        assertEquals(WispGestureTracker.Gesture.TAP, tracker.tick(2_450_000_000L));
    }
}
