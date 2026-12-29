package magiciancraft.combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;

/** Damage filtering and XP bounds shared by the combat XP listener and tests. */
public final class CombatXpPolicy {
    public static final float MAX_XP_PER_DAMAGE_EVENT = 20.0F;

    private CombatXpPolicy() {
    }

    /** Void, /kill, and unbounded command-style damage never grant Combat XP. */
    public static boolean isExploitDamage(DamageSource source, float amount) {
        // Resolve lazily: plain-JVM policy tests must not initialize Minecraft registries.
        ResourceKey<DamageType> outOfWorld = ResourceKey.create(
                Registries.DAMAGE_TYPE, new ResourceLocation("minecraft", "out_of_world"));
        return source.is(outOfWorld)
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
