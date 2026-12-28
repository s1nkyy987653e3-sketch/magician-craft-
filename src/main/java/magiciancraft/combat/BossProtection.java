package magiciancraft.combat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;

/** Shared boss detection and non-lethal replacement for instant-kill procs. */
public final class BossProtection {
    public static final float CRIT_DAMAGE_MULTIPLIER = 1.5F;
    private static final TagKey<EntityType<?>> FORGE_BOSSES = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "bosses"));

    private BossProtection() {
    }

    public static boolean isBoss(LivingEntity target) {
        if (target == null) {
            return false;
        }
        return target instanceof EnderDragon || target instanceof WitherBoss || target instanceof Warden
                || target.getType().is(FORGE_BOSSES) || target.getTags().contains("forge:bosses");
    }

    /** Applies the triggering hit's damage with a 50% critical bonus. */
    public static float criticalDamage(float baseDamage) {
        return Math.max(0.0F, baseDamage) * CRIT_DAMAGE_MULTIPLIER;
    }

    /**
     * Handles a boss proc without the normal instant-kill path.
     * Returns true when the target was a boss and the critical was applied.
     */
    public static boolean applyCritical(ServerPlayer owner, LivingEntity target,
                                        DamageSource source, float triggeringDamage) {
        if (owner == null || target == null || !target.isAlive() || source == null || !isBoss(target)) {
            return false;
        }
        CombatVisuals.bossCritical(owner, target);
        // A zero-damage event should not turn a successful proc into no hit.
        float damage = criticalDamage(Math.max(1.0F, triggeringDamage));
        CombatAbilityEvents.runWithoutProcs(owner, () -> target.hurt(source, damage));
        return true;
    }
}
