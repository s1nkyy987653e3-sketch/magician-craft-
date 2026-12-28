package magiciancraft.combat;

/** Registry-independent combat damage calculations. */
final class CombatDamageMath {
    static final float CRIT_DAMAGE_MULTIPLIER = 1.5F;

    private CombatDamageMath() {
    }

    static float criticalDamage(float baseDamage) {
        if (!Float.isFinite(baseDamage) || baseDamage <= 0.0F) {
            return 0.0F;
        }
        double boosted = baseDamage * (double) CRIT_DAMAGE_MULTIPLIER;
        return (float) Math.min(Float.MAX_VALUE, boosted);
    }
}
