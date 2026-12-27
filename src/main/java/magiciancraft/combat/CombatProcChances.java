package magiciancraft.combat;

/** Shared proc-chance curve for the three magic combat abilities. */
public final class CombatProcChances {
    public static final int MAX_TIER = 5;
    private static final float[] CHANCES = {0.0F, 0.03F, 0.06F, 0.09F, 0.12F, 0.15F};

    private CombatProcChances() {
    }

    /** Returns 0% for a locked branch and 15% for tier five or higher. */
    public static float chance(int tier) {
        if (tier <= 0) {
            return 0.0F;
        }
        return CHANCES[Math.min(tier, MAX_TIER)];
    }
}
