package magiciancraft.client;

/** Pure GLFW-independent gesture state machine; timestamps are nanoseconds. */
public final class WispGestureTracker {
    public static final long DOUBLE_TAP_WINDOW_NANOS = 350_000_000L;
    public static final long HOLD_NANOS = 1_200_000_000L;

    public enum Gesture {
        TAP,
        DOUBLE_TAP,
        DISMISS
    }

    private boolean down;
    private boolean dismissSent;
    private boolean awaitingSecondTap;
    private long pressNanos;
    private long lastReleaseNanos = Long.MIN_VALUE;

    /** A physical press starts a new tap; repeats must use {@link #repeat(long)}. */
    public void press(long nowNanos) {
        if (down) {
            return;
        }
        down = true;
        dismissSent = false;
        pressNanos = nowNanos;
    }

    /** A repeat without an observed press is treated as an already-held key. */
    public void repeat(long nowNanos) {
        if (down) {
            return;
        }
        down = true;
        dismissSent = false;
        awaitingSecondTap = false;
        lastReleaseNanos = Long.MIN_VALUE;
        pressNanos = nowNanos - HOLD_NANOS;
    }

    public void release(long nowNanos) {
        if (!down) {
            return;
        }
        down = false;
        long held = Math.max(0L, nowNanos - pressNanos);
        if (dismissSent || held >= HOLD_NANOS) {
            resetTap();
            return;
        }
        if (awaitingSecondTap && lastReleaseNanos != Long.MIN_VALUE
                && nowNanos - lastReleaseNanos <= DOUBLE_TAP_WINDOW_NANOS) {
            resetTap();
            // The caller converts this return value through takeGesture().
            pendingGesture = Gesture.DOUBLE_TAP;
            return;
        }
        awaitingSecondTap = true;
        lastReleaseNanos = nowNanos;
    }

    private Gesture pendingGesture;

    /** Returns at most one gesture, then clears it. */
    public Gesture takeGesture() {
        Gesture result = pendingGesture;
        pendingGesture = null;
        return result;
    }

    /** Emits a delayed single tap or the hold-to-dismiss gesture. */
    public Gesture tick(long nowNanos) {
        if (down && !dismissSent && nowNanos - pressNanos >= HOLD_NANOS) {
            dismissSent = true;
            resetTap();
            return Gesture.DISMISS;
        }
        if (!down && awaitingSecondTap && lastReleaseNanos != Long.MIN_VALUE
                && nowNanos - lastReleaseNanos >= DOUBLE_TAP_WINDOW_NANOS) {
            resetTap();
            return Gesture.TAP;
        }
        return takeGesture();
    }

    private void resetTap() {
        awaitingSecondTap = false;
        lastReleaseNanos = Long.MIN_VALUE;
    }

    public void reset() {
        down = false;
        dismissSent = false;
        awaitingSecondTap = false;
        pendingGesture = null;
        pressNanos = 0L;
        lastReleaseNanos = Long.MIN_VALUE;
    }
}
