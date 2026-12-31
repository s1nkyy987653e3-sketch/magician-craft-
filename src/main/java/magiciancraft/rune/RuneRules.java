package magiciancraft.rune;

/** Registry-independent rules for tactical runes and the Plague Bomber cloud. */
public final class RuneRules {
    public static final float BLAST_DAMAGE = 16.0F;
    public static final double BLAST_RADIUS = 3.0D;
    public static final double BINDING_RADIUS = 3.0D;
    public static final int BINDING_DURATION_TICKS = 100;
    public static final int BINDING_ADJACENT_LIMIT = 2;
    public static final double EXHAUSTION_RADIUS = 3.0D;
    public static final int EXHAUSTION_DURATION_TICKS = 160;
    public static final int SECOND_EFFECT_AMPLIFIER = 1;
    public static final float VULNERABILITY_MAGIC_MULTIPLIER = 1.5F;

    public static final int PLAGUE_FUSE_TICKS = 16;
    public static final float PLAGUE_CLOUD_RADIUS = 4.0F;
    public static final int PLAGUE_CLOUD_DURATION_TICKS = 120;
    public static final int PLAGUE_CLOUD_DAMAGE_INTERVAL = 5;
    public static final float PLAGUE_CLOUD_DAMAGE = 1.0F;

    private RuneRules() {
    }

    /** Clamp a vanilla random roll into an inclusive count range. */
    public static int boundedCount(int minimum, int maximum, int randomValue) {
        if (minimum > maximum) {
            throw new IllegalArgumentException("minimum must not exceed maximum");
        }
        int roll = Math.max(0, Math.min(maximum - minimum, randomValue));
        return minimum + roll;
    }

    /** Apply the Exhaustion Rune's magic-damage vulnerability exactly once. */
    public static float magicDamageAfterVulnerability(float amount, boolean magic,
                                                       boolean vulnerable) {
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return 0.0F;
        }
        return magic && vulnerable ? amount * VULNERABILITY_MAGIC_MULTIPLIER : amount;
    }

    /** Progress used by the Bomber renderer and Perfect Parry fuse check. */
    public static float fuseProgress(int remainingTicks, float partialTick) {
        if (remainingTicks <= 0) {
            return 1.0F;
        }
        float elapsed = PLAGUE_FUSE_TICKS - remainingTicks + Math.max(0.0F, partialTick);
        return Math.max(0.0F, Math.min(1.0F, elapsed / PLAGUE_FUSE_TICKS));
    }
}
