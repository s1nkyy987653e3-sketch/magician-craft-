package magiciancraft.combat;

/** Independent proc-chance curves for the three magic combat abilities. */
public final class CombatProcChances {
    public static final int MAX_TIER = 5;
    private static final float[] INCINERATION = {0.0F, 0.002F, 0.004F, 0.006F, 0.008F, 0.01F};
    private static final float[] LEVITATION = {0.0F, 0.06F, 0.12F, 0.18F, 0.24F, 0.30F};
    private static final float[] SLAM = {0.0F, 0.06F, 0.12F, 0.18F, 0.24F, 0.30F};

    private CombatProcChances() {
    }

    /** Returns 0% for a locked branch and the ability maximum at tier five or higher. */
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
