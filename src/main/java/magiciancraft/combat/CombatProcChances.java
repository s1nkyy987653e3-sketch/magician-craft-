package magiciancraft.combat;

/** Independent proc-chance curves for the three magic combat abilities. */
public final class CombatProcChances {
    public static final int MAX_TIER = 4;
    // Original curves were 0, .002, .004, .006, .008, .01 and
    // 0, .06, .12, .18, .24, .30. Four canonical tiers use entries 0, 1, 2,
    // 3, and 5, folding the old ultimate entry into tier four without changing
    // the locked or tier-one-through-three points.
    private static final float[] INCINERATION = {0.0F, 0.002F, 0.004F, 0.006F, 0.01F};
    private static final float[] LEVITATION = {0.0F, 0.06F, 0.12F, 0.18F, 0.30F};
    private static final float[] SLAM = {0.0F, 0.06F, 0.12F, 0.18F, 0.30F};

    private CombatProcChances() {
    }

    /** Returns 0% for a locked branch and the ability maximum at tier four or higher. */
    public static float chance(CombatAbilityCycle.Ability ability, int tier) {
        if (ability == null || tier <= 0) {
            return 0.0F;
        }
        float[] chances = switch (ability) {
            case INCINERATION -> INCINERATION;
            case LEVITATION -> LEVITATION;
            case SLAM -> SLAM;
        };
        return chances[Math.min(tier, MAX_TIER)];
    }
}
