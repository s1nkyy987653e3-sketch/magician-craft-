package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.mana.ManaManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-side suspended-entity effects and their cleanup lifecycle. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class SuspensionManager {
    private static final int TICKS_PER_SECOND = 20;
    private static final float TICK_MANA_COST = 2.0F;
    private static final Map<UUID, Suspension> ACTIVE = new HashMap<>();

    private SuspensionManager() {
    }

    public static boolean isBlacklisted(LivingEntity entity) {
        return entity instanceof EnderDragon || entity instanceof WitherBoss;
    }

    /** Starts or refreshes a suspension effect on the server. */
    public static boolean apply(ServerPlayer owner, LivingEntity target,
                                int durationSeconds, float damagePerSecond) {
        if (owner == null || target == null || !target.isAlive() || isBlacklisted(target)
                || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        UUID id = target.getUUID();
        Suspension previous = ACTIVE.get(id);
        boolean originalNoGravity = previous != null ? previous.originalNoGravity : target.isNoGravity();
        double hoverY = previous != null ? previous.hoverY : target.getY() + 2.0D;
        Suspension suspension = new Suspension(owner, target, level, hoverY,
                Math.max(1, durationSeconds) * TICKS_PER_SECOND,
                Math.max(0.0F, damagePerSecond), originalNoGravity);
        ACTIVE.put(id, suspension);
        target.setNoGravity(true);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
        target.teleportTo(target.getX(), hoverY, target.getZ());
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // A snapshot lets death handlers remove entries during nested hurt events.
        for (Suspension suspension : List.copyOf(ACTIVE.values())) {
            UUID id = suspension.target.getUUID();
            if (ACTIVE.get(id) != suspension) {
                continue;
            }
            if (!isValid(suspension)) {
                release(suspension);
                ACTIVE.remove(id);
                continue;
            }

            suspension.remainingTicks--;
            suspension.ticksUntilDamage--;
            LivingEntity target = suspension.target;
            target.setNoGravity(true);
            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0.0F;
            target.teleportTo(target.getX(), suspension.hoverY, target.getZ());

            if (suspension.ticksUntilDamage <= 0) {
                suspension.ticksUntilDamage = TICKS_PER_SECOND;
                SkillData ownerData = SkillCapabilities.get(suspension.owner).orElse(null);
                if (ownerData == null || !ManaManager.tryConsume(suspension.owner, ownerData, TICK_MANA_COST)) {
                    release(suspension);
                    ACTIVE.remove(id);
                    continue;
                }
                DamageSource source = suspension.level.damageSources().playerAttack(suspension.owner);
                CombatAbilityEvents.runWithoutProcs(suspension.owner,
                        () -> target.hurt(source, suspension.damagePerSecond));
                if (!target.isAlive()) {
                    cancel(target);
                    continue;
                }
            }
            if (suspension.remainingTicks <= 0) {
                release(suspension);
                ACTIVE.remove(id);
            }
        }
    }

    @SubscribeEvent
    public static void entityDied(LivingDeathEvent event) {
        cancel(event.getEntity());
    }

    /** Cancels an effect immediately and restores normal physics. */
    public static void cancel(LivingEntity target) {
        if (target == null) {
            return;
        }
        Suspension suspension = ACTIVE.remove(target.getUUID());
        if (suspension != null) {
            release(suspension);
        }
    }

    private static boolean isValid(Suspension suspension) {
        LivingEntity target = suspension.target;
        ServerPlayer owner = suspension.owner;
        if (target == null || !target.isAlive() || target.isRemoved() || isBlacklisted(target)
                || target.level() != suspension.level || owner == null || !owner.isAlive()
                || owner.level() != suspension.level) {
            return false;
        }
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        return data != null && data.isManaActive() && data.getCurrentMana() > 0.0F;
    }

    private static void release(Suspension suspension) {
        suspension.target.setNoGravity(suspension.originalNoGravity);
        suspension.target.setDeltaMovement(Vec3.ZERO);
        suspension.target.fallDistance = 0.0F;
    }

    private static final class Suspension {
        private final ServerPlayer owner;
        private final LivingEntity target;
        private final ServerLevel level;
        private final double hoverY;
        private final float damagePerSecond;
        private final boolean originalNoGravity;
        private int remainingTicks;
        private int ticksUntilDamage = TICKS_PER_SECOND;

        private Suspension(ServerPlayer owner, LivingEntity target, ServerLevel level, double hoverY,
                           int remainingTicks, float damagePerSecond, boolean originalNoGravity) {
            this.owner = owner;
            this.target = target;
            this.level = level;
            this.hoverY = hoverY;
            this.remainingTicks = remainingTicks;
            this.damagePerSecond = damagePerSecond;
            this.originalNoGravity = originalNoGravity;
        }
    }
}
