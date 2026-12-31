package magiciancraft.combat;

import org.joml.Vector3f;
import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.combo.ApexComboEvents;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.ManaShieldAuraEntity;
import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.entity.PlagueCloudEntity;
import magiciancraft.entity.VoidSkullProjectile;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.invasion.AntiPillarGoal;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.SyncManaShieldS2CPacket;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative Mana Shield charges, repulsion, and damage interception. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ManaShieldManager {
    /** Visual/melee boundary kept just inside normal mob attack reach. */
    public static final double SHIELD_RADIUS = 1.9D;
    public static final int MAX_TIER = 3;

    private static final int[] HIT_CHARGES = {0, 5, 10, 15};
    private static final float[] ACTIVATION_COSTS = {0.0F, 50.0F, 40.0F, 30.0F};
    private static final double ATTACKER_KNOCKBACK = 0.42D;
    private static final double PARRY_KNOCKBACK = 0.65D;
    static final double CREEPER_PARRY_RANGE = 3.0D;
    static final float CREEPER_MAX_FUSE_THRESHOLD = 0.95F;
    private static final int PERFECT_PARRY_WINDOW_TICKS = 8;
    private static final int PARRY_STUN_TICKS = 30;

    private static final Map<UUID, ShieldState> ACTIVE = new ConcurrentHashMap<>();
    /* LivingAttackEvent and LivingHurtEvent can both describe one hit. */
    private static final Map<UUID, BlockedHit> BLOCKED_HITS = new ConcurrentHashMap<>();
    private static final Map<UUID, ParryStun> PARRY_STUNS = new ConcurrentHashMap<>();
    /* Current-tick guard makes repeated damage hooks idempotent. */
    private static final Map<UUID, Long> DEFLECTED_CREEPERS = new ConcurrentHashMap<>();

    private ManaShieldManager() {
    }

    public static int getTier(SkillData data) {
        return data == null ? 0 : data.getSkillLevel("mana_shield");
    }

    public static int getHitCharges(int tier) {
        return HIT_CHARGES[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    public static float getActivationCost(int tier) {
        return ACTIVATION_COSTS[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    public static boolean isActive(ServerPlayer player) {
        return player != null && ACTIVE.containsKey(player.getUUID());
    }

    public static int getCharges(ServerPlayer player) {
        ShieldState state = player == null ? null : ACTIVE.get(player.getUUID());
        return state == null ? 0 : state.charges;
    }

    public static int getMaxCharges(ServerPlayer player) {
        ShieldState state = player == null ? null : ACTIVE.get(player.getUUID());
        return state == null ? 0 : state.maxCharges;
    }

    /**
     * Activates the highest owned shield tier. Pressing the activation control
     * while it is active safely turns it off instead of spending mana twice.
     * The paid shield lasts until its charges are spent or its owner leaves;
     * it does not require a second mana drain on every tick.
     */
    public static boolean activate(ServerPlayer player, SkillData data) {
        if (!validPlayer(player) || data == null) {
            return false;
        }
        if (ACTIVE.containsKey(player.getUUID())) {
            return deactivate(player, true);
        }
        if (data.getMagicStance() != MagicStance.COMBAT) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.magiciancraft.stance_required"), true);
            return false;
        }
        if (!data.isManaActive()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            return false;
        }
        int tier = getTier(data);
        if (tier <= 0) {
            return false;
        }
        float cost = getActivationCost(tier);
        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (data.getCurrentMana() < cost || !ManaManager.tryConsume(player, data, cost, false)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }

        ShieldState state = new ShieldState(player, tier);
        ACTIVE.put(player.getUUID(), state);
        if (!spawnAura(player, state)) {
            ACTIVE.remove(player.getUUID(), state);
            data.setCurrentMana(before);
            data.setManaActive(wasActive);
            ManaManager.refreshModifiers(player, data);
            SkillNetwork.syncMana(player, data, true);
            return false;
        }
        ExperienceManager.addXp(player, ExperienceCategory.MANA, cost);
        SkillNetwork.syncMana(player, data, true);
        syncState(player);
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.75F, 1.35F);
            emitActivationParticles(level, player);
        }
        parryNearbyCreepers(player, state);
        return true;
    }

    /** Turns off an active shield without charging the player. */
    public static boolean deactivate(ServerPlayer player, boolean playSound) {
        if (player == null) {
            return false;
        }
        ShieldState removed = ACTIVE.remove(player.getUUID());
        BLOCKED_HITS.remove(player.getUUID());
        if (removed == null) {
            return false;
        }
        discardAura(removed);
        syncState(player);
        if (playSound && player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.PLAYERS, 0.55F, 1.1F);
        }
        return true;
    }

    /** Revalidates a shield after a skill unlock/reset or lifecycle refresh. */
    public static void refresh(ServerPlayer player, SkillData data) {
        if (player == null) {
            return;
        }
        ShieldState state = ACTIVE.get(player.getUUID());
        if (state == null) {
            syncState(player);
            return;
        }
        if (data == null || getTier(data) <= 0 || !validPlayer(player)
                || state.level != player.level()) {
            deactivate(player, false);
            return;
        }
        syncState(player);
    }

    public static void syncState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ShieldState state = ACTIVE.get(player.getUUID());
        if (state == null || state.charges <= 0) {
            SkillNetwork.sendManaShield(player, SyncManaShieldS2CPacket.inactive());
        } else {
            SkillNetwork.sendManaShield(player, new SyncManaShieldS2CPacket(
                    true, state.charges, state.maxCharges));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void livingAttack(LivingAttackEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (tryBlock(player, event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void livingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (tryBlock(player, event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    /** Remove only parrying players from the blast, leaving other entities affected. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void explosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Creeper creeper = creeperFromExplosion(event.getExplosion());
        List<Entity> affected = event.getAffectedEntities();
        if (creeper == null || affected == null) {
            return;
        }
        long tick = level.getGameTime();
        affected.removeIf(entity -> {
            if (!(entity instanceof ServerPlayer player) || player.level() != level) {
                return false;
            }
            ShieldState state = ACTIVE.get(player.getUUID());
            if (state == null || state.charges <= 0 || !isPerfectParryWindow(state, tick)) {
                return false;
            }
            // A detonation is itself a valid parry. The source is deflected
            // once, while every parrying player is exempted from this blast.
            deflectCreeper(player, creeper, tick);
            if (event.getExplosion().getDamageSource() != null) {
                BLOCKED_HITS.put(player.getUUID(),
                        new BlockedHit(tick, event.getExplosion().getDamageSource()));
            }
            return true;
        });
    }

    private static boolean tryBlock(ServerPlayer player, DamageSource source, float amount) {
        if (source == null || !Float.isFinite(amount) || amount <= 0.0F) {
            return false;
        }
        ShieldState state = ACTIVE.get(player.getUUID());
        if (state == null || state.charges <= 0 || state.level != player.level()) {
            return false;
        }
        long tick = player.level().getGameTime();
        BlockedHit previous = BLOCKED_HITS.get(player.getUUID());
        if (previous != null && previous.matches(tick, source)) {
            // The attack event normally cancels before hurt is fired. This
            // guard also covers mods which invoke both hooks for one hit.
            return true;
        }

        boolean perfect = isPerfectParryWindow(state, tick);
        if (perfect && source.getDirectEntity() instanceof PlagueCloudEntity cloud) {
            // A perfect parry erases the caustic cloud before its next damage tick.
            cloud.discard();
            BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
            AntiPillarGoal.cancelForPlayer(player);
            if (player.level() instanceof ServerLevel level) {
                emitBlock(level, player);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.PLAYERS, 0.9F, 1.2F);
            }
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.perfect_parry"), true);
            ApexComboEvents.awardPerfectParry(player);
            syncState(player);
            return true;
        }
        if (perfect && source.getDirectEntity() instanceof VoidSkullProjectile skull
                && skull.reflect(player)) {
            BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
            AntiPillarGoal.cancelForPlayer(player);
            if (player.level() instanceof ServerLevel level) {
                emitBlock(level, player);
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                        SoundSource.PLAYERS, 0.9F, 1.2F);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.PLAYERS, 0.85F, 1.1F);
            }
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.perfect_parry"), true);
            ApexComboEvents.awardPerfectParry(player);
            // A perfect parry is free and does not consume a shield charge.
            syncState(player);
            return true;
        }
        if (perfect && source.getEntity() instanceof Mob attacker && isMobMelee(source, attacker)) {
            return perfectParry(player, state, attacker, source, amount, tick);
        }
        if (perfect && isExplosion(source)) {
            Creeper creeper = findCreeper(source);
            if (creeper != null) {
                deflectCreeper(player, creeper, tick);
                BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
                return true;
            }
        }
        if (!(source.getEntity() instanceof Mob)) {
            return false;
        }

        BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
        knockbackAttacker(player, source.getEntity());
        boolean remains = consumeCharge(player, state);
        if (!remains) {
            return true;
        }

        if (player.level() instanceof ServerLevel level) {
            emitBlock(level, player);
            level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                    SoundSource.PLAYERS, 0.8F, 1.15F);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_HIT,
                    SoundSource.PLAYERS, 0.65F, 1.3F);
        }
        return true;
    }

    private static boolean isMobMelee(DamageSource source, Mob attacker) {
        return source.getDirectEntity() == attacker && source.is(DamageTypes.MOB_ATTACK);
    }

    private static boolean isPerfectParryWindow(ShieldState state, long tick) {
        return state != null && tick >= state.activatedTick
                && tick - state.activatedTick <= PERFECT_PARRY_WINDOW_TICKS;
    }

    private static boolean isExplosion(DamageSource source) {
        return source.is(DamageTypes.EXPLOSION) || source.is(DamageTypes.PLAYER_EXPLOSION);
    }

    private static Creeper creeperFromExplosion(Explosion explosion) {
        if (explosion == null) {
            return null;
        }
        Entity direct = explosion.getDirectSourceEntity();
        if (direct instanceof Creeper creeper) {
            return creeper;
        }
        Entity indirect = explosion.getIndirectSourceEntity();
        return indirect instanceof Creeper creeper ? creeper : null;
    }

    private static Creeper findCreeper(DamageSource source) {
        if (source.getDirectEntity() instanceof Creeper creeper) {
            return creeper;
        }
        return source.getEntity() instanceof Creeper creeper ? creeper : null;
    }

    private static Creeper findNearestMaxFuseCreeper(ServerPlayer player, double range) {
        if (!(player.level() instanceof ServerLevel level)) {
            return null;
        }
        double rangeSqr = range * range;
        Creeper nearest = null;
        double nearestDistance = rangeSqr;
        for (Creeper creeper : level.getEntitiesOfClass(Creeper.class,
                player.getBoundingBox().inflate(range), ManaShieldManager::isMaxFuse)) {
            double distance = player.distanceToSqr(creeper);
            if (distance <= rangeSqr && distance <= nearestDistance) {
                nearest = creeper;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private static boolean isMaxFuse(Creeper creeper) {
        if (!creeper.isAlive() || creeper.isRemoved()) {
            return false;
        }
        if (creeper instanceof PlagueBomberEntity bomber) {
            return bomber.isFuseActive()
                    && bomber.getFuseProgress(1.0F) >= CREEPER_MAX_FUSE_THRESHOLD;
        }
        return creeper.isIgnited() && creeper.getSwellDir() > 0
                && creeper.getSwelling(1.0F) >= CREEPER_MAX_FUSE_THRESHOLD;
    }

    private static void parryNearbyCreepers(ServerPlayer player, ShieldState state) {
        if (!(player.level() instanceof ServerLevel level)
                || !isPerfectParryWindow(state, level.getGameTime())) {
            return;
        }
        Creeper creeper = findNearestMaxFuseCreeper(player, CREEPER_PARRY_RANGE);
        if (creeper != null) {
            deflectCreeper(player, creeper, level.getGameTime());
        }
    }

    /** Stops the fuse, applies authoritative recoil, and kills the source Creeper. */
    private static boolean deflectCreeper(ServerPlayer player, Creeper creeper, long tick) {
        if (player == null || creeper == null || !(player.level() instanceof ServerLevel level)
                || creeper.level() != player.level() || !creeper.isAlive() || creeper.isRemoved()) {
            return false;
        }
        ShieldState state = ACTIVE.get(player.getUUID());
        if (!isPerfectParryWindow(state, tick)) {
            return false;
        }
        Long previous = DEFLECTED_CREEPERS.get(creeper.getUUID());
        if (previous != null && previous.longValue() == tick) {
            return false;
        }
        DEFLECTED_CREEPERS.put(creeper.getUUID(), tick);
        AntiPillarGoal.cancelForPlayer(player);

        Vec3 outward = outwardDirection(player, creeper);
        Vec3 recoil = new Vec3(outward.x * 0.8D, 0.25D, outward.z * 0.8D);
        creeper.setSwellDir(0);
        creeper.setDeltaMovement(recoil);
        creeper.hurtMarked = true;
        emitBlock(level, player);
        level.playSound(null, creeper.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.HOSTILE, 0.9F, 1.1F);
        // Indirect magic attributes the reflected hit to the player while
        // runWithoutProcs prevents the normal melee-proc pipeline recursing.
        CombatAbilityEvents.runWithoutProcs(player, () -> creeper.hurt(
                level.damageSources().indirectMagic(creeper, player), Float.MAX_VALUE));
        if (creeper.isAlive() && !creeper.isRemoved()) {
            // Creeper has no public ignited=false setter. Normally the lethal
            // hit above discards it; this failsafe prevents a later explosion
            // if another mod made the Creeper damage-immune.
            creeper.setSwellDir(0);
            // Vanilla damage can apply its own knockback. Reassert the server
            // recoil afterward so the backward deflection is authoritative.
            creeper.setDeltaMovement(recoil);
            creeper.discard();
        }
        creeper.hurtMarked = true;
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "message.magiciancraft.perfect_parry"), true);
        ApexComboEvents.awardPerfectParry(player);
        syncState(player);
        return true;
    }

    /** A parry is a zero-charge block with a stun and full incoming-damage reflection. */
    private static boolean perfectParry(ServerPlayer player, ShieldState state, Mob attacker,
                                        DamageSource source, float amount, long tick) {
        BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
        AntiPillarGoal.cancelForPlayer(player);
        stunAttacker(attacker);
        if (player.level() instanceof ServerLevel level) {
            emitBlock(level, player);
            level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                    SoundSource.PLAYERS, 0.9F, 1.2F);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.PLAYERS, 0.85F, 1.1F);
            // Attribute the reflection to the player for vanilla hurt feedback,
            // while suppressing the recursive melee-proc pipeline for this mod.
            CombatAbilityEvents.runWithoutProcs(player, () -> attacker.hurt(
                    level.damageSources().indirectMagic(attacker, player), amount));
        }
        if (attacker.isAlive() && !attacker.isRemoved()) {
            applyParryKnockback(player, attacker);
        }
        // Reassert both velocity and hurt state after the vanilla damage hooks.
        attacker.hurtMarked = true;
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "message.magiciancraft.perfect_parry"), true);
        ApexComboEvents.awardPerfectParry(player);
        // In particular, do not call consumeCharge here: a perfect parry is free.
        syncState(player);
        return true;
    }

    private static void stunAttacker(Mob attacker) {
        ParryStun stun = PARRY_STUNS.get(attacker.getUUID());
        if (stun == null) {
            stun = new ParryStun(attacker);
            PARRY_STUNS.put(attacker.getUUID(), stun);
            attacker.setNoAi(true);
        }
        attacker.setDeltaMovement(Vec3.ZERO);
        attacker.hurtMarked = true;
        stun.remainingTicks = PARRY_STUN_TICKS;
    }

    /** Consumes one charge for a Battering Ram collision, including final shatter. */
    public static boolean consumeShieldCharge(ServerPlayer player) {
        ShieldState state = player == null ? null : ACTIVE.get(player.getUUID());
        if (state == null || state.charges <= 0 || state.level != player.level()) {
            return false;
        }
        consumeCharge(player, state);
        return true;
    }

    private static boolean consumeCharge(ServerPlayer player, ShieldState state) {
        state.charges--;
        if (state.charges <= 0) {
            ACTIVE.remove(player.getUUID(), state);
            discardAura(state);
            if (player.level() instanceof ServerLevel level) {
                emitShatter(level, player);
                level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK,
                        SoundSource.PLAYERS, 1.0F, 0.8F);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK,
                        SoundSource.PLAYERS, 0.9F, 0.75F);
            }
            syncState(player);
            return false;
        }
        syncState(player);
        return true;
    }

    /** Gives the attacker a short recoil instead of holding it against the barrier. */
    private static void knockbackAttacker(ServerPlayer player, Entity attacker) {
        if (!(attacker instanceof Mob mob) || !mob.isAlive() || mob.isRemoved()) {
            return;
        }
        Vec3 outward = outwardDirection(player, mob);
        Vec3 movement = mob.getDeltaMovement();
        mob.setDeltaMovement(movement.x + outward.x * ATTACKER_KNOCKBACK,
                movement.y + 0.12D, movement.z + outward.z * ATTACKER_KNOCKBACK);
        mob.hurtMarked = true;
    }

    /** Sets, rather than increments, parry velocity to avoid delayed client correction. */
    private static void applyParryKnockback(ServerPlayer player, Mob mob) {
        Vec3 outward = outwardDirection(player, mob);
        mob.setDeltaMovement(outward.x * PARRY_KNOCKBACK, 0.22D,
                outward.z * PARRY_KNOCKBACK);
        mob.hurtMarked = true;
    }

    private static Vec3 outwardDirection(ServerPlayer player, Entity target) {
        Vec3 offset = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                target.getZ()).subtract(center(player)).multiply(1.0D, 0.0D, 1.0D);
        if (offset.lengthSqr() < 1.0E-5D) {
            double yaw = Math.toRadians(player.getYRot());
            return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return offset.normalize();
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            // Check before entity ticks so a max-fuse Creeper can be defused
            // before its own tick reaches the explosion threshold.
            for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
                ShieldState state = ACTIVE.get(player.getUUID());
                if (state != null) {
                    parryNearbyCreepers(player, state);
                }
            }
            return;
        }
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        long tick = event.getServer().overworld().getGameTime();
        DEFLECTED_CREEPERS.entrySet().removeIf(entry -> entry.getValue() != tick);
        for (ParryStun stun : List.copyOf(PARRY_STUNS.values())) {
            Mob mob = stun.mob;
            if (mob.isRemoved() || !mob.isAlive()) {
                PARRY_STUNS.remove(mob.getUUID(), stun);
                continue;
            }
            stun.remainingTicks--;
            if (stun.remainingTicks <= 0) {
                mob.setNoAi(stun.previousNoAi);
                mob.hurtMarked = true;
                PARRY_STUNS.remove(mob.getUUID(), stun);
            }
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ShieldState state = ACTIVE.get(player.getUUID());
        if (state == null) {
            BLOCKED_HITS.remove(player.getUUID());
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (!validPlayer(player) || data == null || getTier(data) <= 0
                || state.level != player.level() || state.charges <= 0
                || state.aura == null || state.aura.isRemoved()) {
            deactivate(player, false);
            return;
        }
        updateAura(player, state);
        // A blocked attack and its hurt hook share one game tick. Expire the
        // marker on the next tick so a later legitimate hit is never suppressed.
        long tick = player.level().getGameTime();
        BLOCKED_HITS.entrySet().removeIf(entry -> entry.getValue().tick != tick);
        repelMobs(player);
    }

    /**
     * Only corrects deep intrusions. Mobs at the 1.9-block melee boundary are
     * left alone so their attack goals and swing animations can run normally.
     */
    private static void repelMobs(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 center = center(player);
        double searchRadius = SHIELD_RADIUS + 1.0D;
        AABB area = new AABB(
                center.x - searchRadius, center.y - searchRadius, center.z - searchRadius,
                center.x + searchRadius, center.y + searchRadius, center.z + searchRadius);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area,
                entity -> entity.isAlive() && !entity.isRemoved())) {
            Vec3 mobCenter = new Vec3(mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ());
            Vec3 offset = mobCenter.subtract(center);
            double distance = offset.length();
            // Do not continuously push mobs away from the melee boundary.
            // This small inner correction prevents clipping through the player
            // without cancelling the mob's approach or attack animation.
            if (distance > SHIELD_RADIUS * 0.55D) {
                continue;
            }
            if (distance < 1.0E-5D) {
                offset = new Vec3(1.0D, 0.0D, 0.0D);
                distance = 1.0D;
            }
            Vec3 outward = offset.normalize();
            Vec3 movement = mob.getDeltaMovement();
            double push = 0.12D;
            mob.setDeltaMovement(new Vec3(
                    movement.x + outward.x * push,
                    movement.y,
                    movement.z + outward.z * push));
            mob.hurtMarked = true;
        }
    }

    private static Vec3 center(ServerPlayer player) {
        return player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
    }

    private static void emitActivationParticles(ServerLevel level, ServerPlayer player) {
        Vec3 center = center(player);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
                24, SHIELD_RADIUS * 0.65D, SHIELD_RADIUS * 0.65D, SHIELD_RADIUS * 0.65D, 0.025D);
    }

    private static void emitBlock(ServerLevel level, ServerPlayer player) {
        Vec3 center = center(player);
        level.sendParticles(dust(true), center.x, center.y, center.z,
                18, 0.65D, 0.65D, 0.65D, 0.025D);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
                10, 0.45D, 0.45D, 0.45D, 0.02D);
    }

    /** Cyan shockwave used by Battering Ram impacts. */
    public static void emitShieldShockwave(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 center = center(player);
        for (int i = 0; i < 32; i++) {
            double angle = i * Math.PI / 16.0D;
            double radius = SHIELD_RADIUS * (0.65D + (i % 4) * 0.12D);
            level.sendParticles(dust(i % 2 == 0),
                    center.x + Math.cos(angle) * radius,
                    center.y + Math.sin(angle * 2.0D) * 0.25D,
                    center.z + Math.sin(angle) * radius,
                    2, 0.12D, 0.12D, 0.12D, 0.04D);
        }
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
                24, 1.0D, 0.8D, 1.0D, 0.05D);
    }

    private static void emitShatter(ServerLevel level, ServerPlayer player) {
        Vec3 center = center(player);
        for (int i = 0; i < 72; i++) {
            double angle = i * 2.399963229728653D;
            double y = -1.0D + 2.0D * (i + 0.5D) / 72.0D;
            double ring = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
            double radius = SHIELD_RADIUS * (0.35D + (i % 7) * 0.09D);
            level.sendParticles(dust(i % 2 == 0),
                    center.x + Math.cos(angle) * ring * radius,
                    center.y + y * radius,
                    center.z + Math.sin(angle) * ring * radius,
                    1, 0.04D, 0.04D, 0.04D, 0.035D);
        }
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
                32, 1.1D, 1.1D, 1.1D, 0.05D);
        level.sendParticles(ParticleTypes.PORTAL, center.x, center.y, center.z,
                24, 1.0D, 1.0D, 1.0D, 0.04D);
    }

    private static DustParticleOptions dust(boolean cyan) {
        return cyan
                ? new DustParticleOptions(new Vector3f(0.05F, 0.85F, 1.0F), 1.0F)
                : new DustParticleOptions(new Vector3f(0.10F, 0.35F, 1.0F), 1.0F);
    }

    private static boolean spawnAura(ServerPlayer player, ShieldState state) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        ManaShieldAuraEntity aura = new ManaShieldAuraEntity(MagicianEffectEntities.SHIELD.get(), level);
        state.aura = aura;
        updateAura(player, state);
        return level.addFreshEntity(aura);
    }

    private static void updateAura(ServerPlayer player, ShieldState state) {
        if (state.aura == null) {
            return;
        }
        Vec3 center = center(player);
        state.aura.setPos(center.x, center.y, center.z);
        state.aura.setDeltaMovement(Vec3.ZERO);
        state.aura.hurtMarked = true;
    }

    private static void discardAura(ShieldState state) {
        if (state.aura != null) {
            state.aura.discard();
            state.aura = null;
        }
    }

    private static boolean validPlayer(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel
                && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncState(player);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deactivate(player, false);
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deactivate(player, false);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deactivate(player, false);
        }
    }

    @SubscribeEvent
    public static void cloned(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) {
            deactivate(player, false);
        }
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deactivate(player, false);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (ShieldState state : ACTIVE.values()) {
            discardAura(state);
        }
        for (ParryStun stun : PARRY_STUNS.values()) {
            if (stun.mob.isAlive() && !stun.mob.isRemoved()) {
                stun.mob.setNoAi(stun.previousNoAi);
            }
        }
        ACTIVE.clear();
        BLOCKED_HITS.clear();
        PARRY_STUNS.clear();
        DEFLECTED_CREEPERS.clear();
    }

    private static final class ParryStun {
        private final Mob mob;
        private final boolean previousNoAi;
        private int remainingTicks;

        private ParryStun(Mob mob) {
            this.mob = mob;
            this.previousNoAi = mob.isNoAi();
            this.remainingTicks = PARRY_STUN_TICKS;
        }
    }

    private static final class ShieldState {
        private final ServerLevel level;
        private final int maxCharges;
        private final long activatedTick;
        private int charges;
        private ManaShieldAuraEntity aura;

        private ShieldState(ServerPlayer player, int tier) {
            this.level = (ServerLevel) player.level();
            this.maxCharges = getHitCharges(tier);
            this.charges = this.maxCharges;
            this.activatedTick = this.level.getGameTime();
        }
    }

    private static final class BlockedHit {
        private final long tick;
        private final UUID sourceId;
        private final UUID directId;

        private BlockedHit(long tick, DamageSource source) {
            this.tick = tick;
            this.sourceId = source.getEntity() == null ? null : source.getEntity().getUUID();
            this.directId = source.getDirectEntity() == null ? null : source.getDirectEntity().getUUID();
        }

        private boolean matches(long otherTick, DamageSource source) {
            return tick == otherTick
                    && java.util.Objects.equals(sourceId,
                    source.getEntity() == null ? null : source.getEntity().getUUID())
                    && java.util.Objects.equals(directId,
                    source.getDirectEntity() == null ? null : source.getDirectEntity().getUUID());
        }
    }
}
