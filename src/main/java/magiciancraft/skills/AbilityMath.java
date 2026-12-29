package magiciancraft.skills;

/** Pure ability balance and cooldown rules shared by server managers and tests. */
public final class AbilityMath {
    private AbilityMath() {
    }

    public static int clampTier(int tier, int maxTier) {
        return Math.max(0, Math.min(maxTier, tier));
    }

    /** Returns zero when elapsed, or the remaining whole ticks when active. */
    public static int remainingCooldown(long activatedTick, long nowTick, int durationTicks) {
        if (durationTicks <= 0) {
            return 0;
        }
        long elapsed = nowTick - activatedTick;
        if (elapsed < 0L) {
            return durationTicks;
        }
        return (int) Math.max(0L, Math.min((long) durationTicks, durationTicks - elapsed));
    }

    public static int remainingCooldownSeconds(long activatedTick, long nowTick, int durationTicks) {
        return (remainingCooldown(activatedTick, nowTick, durationTicks) + 19) / 20;
    }

    /** Light Orb tiers summon one, three, and five wisps respectively. */
    public static int lightOrbCount(int tier) {
        return switch (clampTier(tier, 3)) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 5;
            default -> 0;
        };
    }

    /** Meditation restores 50, 100, or 250 mana over its three-second channel. */
    public static float meditationAmount(int tier) {
        return switch (clampTier(tier, 3)) {
            case 1 -> 50.0F;
            case 2 -> 100.0F;
            case 3 -> 250.0F;
            default -> 0.0F;
        };
    }

    public static boolean horizontalMovementExceeded(double firstX, double firstZ,
                                                      double secondX, double secondZ,
                                                      double threshold) {
        double dx = secondX - firstX;
        double dz = secondZ - firstZ;
        return dx * dx + dz * dz > threshold * threshold;
    }
}
