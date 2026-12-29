package magiciancraft.combat;

import org.joml.Vector3f;
import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.ManaShieldAuraEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.SyncManaShieldS2CPacket;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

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

    private static final Map<UUID, ShieldState> ACTIVE = new ConcurrentHashMap<>();
    /* LivingAttackEvent and LivingHurtEvent can both describe one hit. */
    private static final Map<UUID, BlockedHit> BLOCKED_HITS = new ConcurrentHashMap<>();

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

    private static boolean tryBlock(ServerPlayer player, DamageSource source, float amount) {
        if (source == null || !Float.isFinite(amount) || amount <= 0.0F
                || !(source.getEntity() instanceof Mob)) {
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

        state.charges--;
        BLOCKED_HITS.put(player.getUUID(), new BlockedHit(tick, source));
        knockbackAttacker(player, source.getEntity());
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
            return true;
        }

        if (player.level() instanceof ServerLevel level) {
            emitBlock(level, player);
            level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                    SoundSource.PLAYERS, 0.8F, 1.15F);
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_HIT,
                    SoundSource.PLAYERS, 0.65F, 1.3F);
        }
        syncState(player);
        return true;
    }

    /** Gives the attacker a short recoil instead of holding it against the barrier. */
    private static void knockbackAttacker(ServerPlayer player,
                                          net.minecraft.world.entity.Entity attacker) {
        if (!(attacker instanceof Mob mob) || !mob.isAlive() || mob.isRemoved()) {
            return;
        }
        Vec3 offset = new Vec3(mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ())
                .subtract(center(player));
        if (offset.lengthSqr() < 1.0E-5D) {
            double yaw = Math.toRadians(player.getYRot());
            offset = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        Vec3 outward = offset.normalize();
        Vec3 movement = mob.getDeltaMovement();
        mob.setDeltaMovement(movement.x + outward.x * ATTACKER_KNOCKBACK,
                movement.y + 0.12D, movement.z + outward.z * ATTACKER_KNOCKBACK);
        mob.hurtMarked = true;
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
        ACTIVE.clear();
        BLOCKED_HITS.clear();
    }

    private static final class ShieldState {
        private final ServerLevel level;
        private final int maxCharges;
        private int charges;
        private ManaShieldAuraEntity aura;

        private ShieldState(ServerPlayer player, int tier) {
            this.level = (ServerLevel) player.level();
            this.maxCharges = getHitCharges(tier);
            this.charges = this.maxCharges;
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
