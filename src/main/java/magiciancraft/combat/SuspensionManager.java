package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.mana.ManaManager;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side levitation/suffocation effects and their cleanup lifecycle. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class SuspensionManager {
    private static final int TICKS_PER_SECOND = 20;
    private static final float TICK_MANA_COST = 2.0F;
    private static final Map<UUID, Suspension> ACTIVE = new ConcurrentHashMap<>();

    private SuspensionManager() {
    }

    public static boolean isBlacklisted(LivingEntity entity) {
        // Levitation has its own pre-existing boss exclusions. Instant-kill
        // protection is handled separately by BossProtection.
        return entity instanceof EnderDragon || entity instanceof WitherBoss;
    }

    /** Starts or refreshes a levitation effect on the server. */
    public static boolean apply(ServerPlayer owner, LivingEntity target,
                                int durationSeconds, float damagePerSecond) {
        if (owner == null || target == null || !target.isAlive() || target.isRemoved()
                || isBlacklisted(target) || !(target.level() instanceof ServerLevel level)) {
            return false;
        }

        UUID targetId = target.getUUID();
        Suspension previous = ACTIVE.remove(targetId);
        if (previous != null) {
            // The new ability owns the engagement state; only restore the old effect here.
            releaseEffect(previous, currentTarget(previous));
        }
        MobEffectInstance current = target.getEffect(MobEffects.LEVITATION);
        MobEffectInstance original = current == null ? null : new MobEffectInstance(current);
        int durationTicks = Math.max(1, durationSeconds) * TICKS_PER_SECOND;
        Suspension suspension = new Suspension(owner.getUUID(), targetId, level, durationTicks,
                Math.max(0.0F, damagePerSecond), original);
        ACTIVE.put(targetId, suspension);

        target.removeEffect(MobEffects.LEVITATION);
        target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, durationTicks, 0,
                false, false, true));
        target.fallDistance = 0.0F;
        CombatVisuals.levitationStart(owner, target);
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        // A snapshot lets death handlers remove entries during nested hurt events.
        for (Suspension suspension : List.copyOf(ACTIVE.values())) {
            UUID id = suspension.targetId;
            if (ACTIVE.get(id) != suspension) {
                continue;
            }
            LivingEntity target = currentTarget(suspension);
            ServerPlayer owner = currentOwner(suspension);
            if (!isValid(suspension, target, owner)) {
                finish(suspension, target, owner);
                ACTIVE.remove(id, suspension);
                continue;
            }

            suspension.remainingTicks--;
            suspension.ticksUntilDamage--;
            target.fallDistance = 0.0F;
            if (suspension.level.getGameTime() % 2L == 0L) {
                CombatVisuals.levitationTick(target);
            }
            if (!target.onGround()) {
                suspension.leftGround = true;
            } else if (suspension.leftGround && !suspension.impactEmitted) {
                suspension.impactEmitted = true;
                CombatVisuals.levitationImpact(owner, target);
            }

            if (suspension.ticksUntilDamage <= 0) {
                suspension.ticksUntilDamage = TICKS_PER_SECOND;
                SkillData ownerData = SkillCapabilities.get(owner).orElse(null);
                if (ownerData == null || !ManaManager.tryConsume(owner, ownerData, TICK_MANA_COST)) {
                    finish(suspension, target, owner);
                    ACTIVE.remove(id, suspension);
                    continue;
                }
                DamageSource source = suspension.level.damageSources().playerAttack(owner);
                CombatAbilityEvents.runWithoutProcs(owner,
                        () -> target.hurt(source, suspension.damagePerSecond));
                if (!target.isAlive()) {
                    cancel(target);
                    continue;
                }
            }
            if (suspension.remainingTicks <= 0) {
                if (suspension.leftGround && !suspension.impactEmitted) {
                    suspension.impactEmitted = true;
                    CombatVisuals.levitationImpact(owner, target);
                }
                finish(suspension, target, owner);
                ACTIVE.remove(id, suspension);
            }
        }
    }

    private static ServerPlayer currentOwner(Suspension suspension) {
        return suspension.level.getPlayerByUUID(suspension.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static LivingEntity currentTarget(Suspension suspension) {
        Entity entity = suspension.level.getEntity(suspension.targetId);
        return entity instanceof LivingEntity living ? living : null;
    }

    @SubscribeEvent
    public static void entityDied(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
        Suspension suspension = ACTIVE.get(target.getUUID());
        if (suspension != null && !target.onGround()) {
            CombatVisuals.levitationDeath(currentOwner(suspension), target);
        }
        cancel(target);
        CombatEngagementManager.clear(target);
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity target) {
            cancel(target);
            CombatEngagementManager.clear(target);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
    }

    @SubscribeEvent
    public static void playerCloned(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer oldOwner) {
            cancelOwned(oldOwner);
            cancel(oldOwner);
        }
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
            cancel(owner);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer owner) {
            cancelOwned(owner);
        }
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        for (Suspension suspension : ACTIVE.values()) {
            releaseEffect(suspension, currentTarget(suspension));
        }
        ACTIVE.clear();
    }

    /** Cancels an effect immediately and ends its engagement window. */
    public static void cancel(LivingEntity target) {
        if (target == null) {
            return;
        }
        Suspension suspension = ACTIVE.remove(target.getUUID());
        if (suspension != null) {
            finish(suspension, target, currentOwner(suspension));
        }
    }

    private static boolean isValid(Suspension suspension, LivingEntity target, ServerPlayer owner) {
        if (target == null || !target.isAlive() || target.isRemoved() || isBlacklisted(target)
                || target.level() != suspension.level || owner == null || !owner.isAlive()
                || owner.isRemoved() || owner.level() != suspension.level) {
            return false;
        }
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        return data != null && data.isManaActive() && data.getCurrentMana() > 0.0F;
    }

    /** Cancels every effect still owned by the supplied player UUID. */
    public static void cancelOwned(ServerPlayer owner) {
        if (owner == null) {
            return;
        }
        for (Suspension suspension : List.copyOf(ACTIVE.values())) {
            if (suspension.ownerId.equals(owner.getUUID())
                    && ACTIVE.remove(suspension.targetId, suspension)) {
                finish(suspension, currentTarget(suspension), owner);
            }
        }
    }

    private static void finish(Suspension suspension) {
        finish(suspension, currentTarget(suspension), currentOwner(suspension));
    }

    private static void finish(Suspension suspension, LivingEntity target, ServerPlayer owner) {
        releaseEffect(suspension, target);
        if (target != null) {
            if (target.isAlive() && !target.isRemoved()) {
                CombatEngagementManager.endAbility(target, suspension.ownerId);
            } else {
                CombatEngagementManager.clear(target);
            }
        }
    }

    private static void releaseEffect(Suspension suspension, LivingEntity target) {
        if (target == null || !target.isAlive() || target.isRemoved()) {
            return;
        }
        target.removeEffect(MobEffects.LEVITATION);
        if (suspension.originalLevitation != null) {
            target.addEffect(new MobEffectInstance(suspension.originalLevitation));
        }
        target.fallDistance = 0.0F;
    }

    private static final class Suspension {
        private final UUID ownerId;
        private final UUID targetId;
        private final ServerLevel level;
        private final float damagePerSecond;
        private final MobEffectInstance originalLevitation;
        private int remainingTicks;
        private int ticksUntilDamage = TICKS_PER_SECOND;
        private boolean leftGround;
        private boolean impactEmitted;

        private Suspension(UUID ownerId, UUID targetId, ServerLevel level, int remainingTicks,
                           float damagePerSecond, MobEffectInstance originalLevitation) {
            this.ownerId = ownerId;
            this.targetId = targetId;
            this.level = level;
            this.remainingTicks = remainingTicks;
            this.damagePerSecond = damagePerSecond;
            this.originalLevitation = originalLevitation;
        }
    }
}
