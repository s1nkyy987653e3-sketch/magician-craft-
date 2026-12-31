package magiciancraft.combat;

/**
 * Small server-side state machine for the Void Herald's phase-two barrier.
 * Kept independent of Minecraft entities so the shatter rules are regression-testable.
 */
public final class VoidHeraldShield {
    public static final int SHATTER_STUN_TICKS = 70;

    private boolean barrierActive;
    private int stunTicks;

    public boolean isBarrierActive() {
        return barrierActive;
    }

    public boolean shouldBlockDamage() {
        return barrierActive;
    }

    public int getStunTicks() {
        return stunTicks;
    }

    public boolean isStunned() {
        return stunTicks > 0;
    }

    public void setBarrierActive(boolean active) {
        barrierActive = active;
        if (!active) {
            stunTicks = 0;
        }
    }

    public void setStunTicks(int ticks) {
        stunTicks = Math.max(0, ticks);
    }

    /**
     * Attempts a shatter. Ordinary damage and unrelated hits never qualify;
     * a successful shatter always starts the same authoritative stun.
     */
    public boolean shatter(boolean ramContact, boolean directMegalithImpact) {
        if (!barrierActive || (!ramContact && !directMegalithImpact)) {
            return false;
        }
        barrierActive = false;
        stunTicks = SHATTER_STUN_TICKS;
        return true;
    }

    /** Advances only the post-shatter stun; the barrier itself has no timer. */
    public void tickStun() {
        if (stunTicks > 0) {
            stunTicks--;
        }
    }
}
