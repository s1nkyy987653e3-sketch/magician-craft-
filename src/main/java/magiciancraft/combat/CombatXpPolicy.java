package magiciancraft.combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;

/** Damage filtering and XP bounds shared by the combat XP listener and tests. */
public final class CombatXpPolicy {
    public static final float MAX_XP_PER_DAMAGE_EVENT = 20.0F;

    private CombatXpPolicy() {
    }

    /** Void, /kill, and unbounded command-style damage never grant Combat XP. */
    public static boolean isExploitDamage(DamageSource source, float amount) {
        return source.is(DamageTypes.OUT_OF_WORLD)
                || source.is(DamageTypes.GENERIC_KILL)
                || amount >= Float.MAX_VALUE;
    }

    /** Caps one event by both the global limit and the victim's maximum health. */
    public static float capXp(float damage, float victimMaxHealth) {
        if (!Float.isFinite(damage) || damage <= 0.0F) {
            return 0.0F;
        }
        float healthLimit = Float.isFinite(victimMaxHealth) ? Math.max(0.0F, victimMaxHealth) : 20.0F;
        return Math.min(MAX_XP_PER_DAMAGE_EVENT, Math.min(damage, healthLimit));
    }
}
