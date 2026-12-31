package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.entity.VoidHeraldEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.MegalithTargetS2CPacket;
import magiciancraft.network.MiningVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative two-form Megalith extraction, growth, meteor and impact. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class TelekineticMegalithManager {
    // Balanced ultimate-cast values, distinct from Arsenal's 35 mana/400 ticks.
    public static final int COOLDOWN_TICKS = 300;
    public static final float MANA_COST = 40.0F;
    public static final double TARGET_RANGE = 18.0D;
    public static final double LANDING_RANGE = 18.0D;
    public static final double HOVER_ABOVE_ZONE = 6.0D;
    /** Four seconds, shared by both footprint tiers. */
    public static final int STUN_DURATION_TICKS = 80;
    public static final int SCALE_TICKS = 8; // approximately 0.4 seconds
    public static final double PLAYER_HOVER_HEIGHT = 2.8D;
    public static final int AUTO_EXTRACT_RANGE = 6;
    @Deprecated
    public static final float VISUAL_SCALE = TelekineticBlockEntity.MEGALITH_SCALE;

    private static final int LIFT_TICKS = 40;
    private static final int PAUSE_TICKS = 10;
    private static final int HOLD_TIMEOUT_TICKS = 60 * 20;
    private static final int FALL_TIMEOUT_TICKS = 160;
    private static final int STUN_PARTICLE_INTERVAL_TICKS = 2;
    /** Six seconds of post-impact combo memory (20 ticks per second). */
    public static final int IMPACT_MEMORY_TICKS = 120;

    private static final Map<UUID, MegalithState> BY_OWNER = new ConcurrentHashMap<>();
    private static final Map<UUID, MegalithState> BY_ENTITY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CAST = new ConcurrentHashMap<>();
    private static final Map<UUID, ImpactRecord> LAST_IMPACT = new ConcurrentHashMap<>();
    private static final Map<UUID, StunState> STUNNED = new ConcurrentHashMap<>();

    private TelekineticMegalithManager() {
    }

    public static int getTier(SkillData data) {
        return data == null ? 0 : Math.max(0, Math.min(2, data.getSkillLevel("mining_megalith")));
    }

    public static MegalithShape getShape(SkillData data) {
        return MegalithShape.forTier(Math.max(1, getTier(data)));
    }

    /** Validates and pays for one independent Megalith cast. */
    public static boolean activate(ServerPlayer player, SkillData data) {
        if (!validPlayer(player) || data == null || BY_OWNER.containsKey(player.getUUID())
                || isOnCooldown(player)) {
            return false;
        }
        if (!MiningSkills.Ability.MEGALITH.isUnlocked(data)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_ability_locked"), true);
            return false;
        }
        if (data.getMagicStance() != MagicStance.COMBAT) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.stance_required"), true);
            return false;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            return false;
        }
        if (!data.isManaActive() || data.getCurrentMana() <= MANA_COST) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        int tier = getTier(data);
        BlockPos source = findExtractionSource(player, tier);
        if (source == null) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_no_target"), true);
            return false;
        }

        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (!ManaManager.tryConsume(player, data, MANA_COST, false)) {
            return false;
        }
        MegalithState state = null;
        try {
            state = extractBlock(player, source, tier);
        } catch (RuntimeException exception) {
            restoreMana(player, data, before, wasActive);
            throw exception;
        }
        if (state == null) {
            restoreMana(player, data, before, wasActive);
            return false;
        }
        ExperienceManager.addXp(player, ExperienceCategory.MANA, MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    /**
     * Transactional extraction used after the generic mining payment path.
     * Unlike {@link #activate(ServerPlayer, SkillData)}, this method does not
     * spend mana or award experience a second time.
     */
    public static boolean extract(ServerPlayer player) {
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (!validPlayer(player) || data == null || BY_OWNER.containsKey(player.getUUID())
                || isOnCooldown(player) || !data.isManaActive()
                || !MiningSkills.Ability.MEGALITH.isUnlocked(data)
                || data.getMagicStance() != MagicStance.COMBAT
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        int tier = getTier(data);
        BlockPos source = findExtractionSource(player, tier);
        return source != null && extractBlock(player, source, tier) != null;
    }

    private static void restoreMana(ServerPlayer player, SkillData data,
                                   float before, boolean wasActive) {
        data.setCurrentMana(before);
        data.setManaActive(wasActive);
        ManaManager.refreshModifiers(player, data);
        SkillNetwork.syncMana(player, data, true);
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return getCooldownRemainingTicks(player) > 0;
    }

    public static int getCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long cast = LAST_CAST.get(player.getUUID());
        if (cast == null) {
            return 0;
        }
        long elapsed = player.level().getGameTime() - cast;
        if (elapsed < 0L) {
            return COOLDOWN_TICKS;
        }
        return (int) Math.max(0L, Math.min((long) COOLDOWN_TICKS, COOLDOWN_TICKS - elapsed));
    }

    public static int getCooldownRemainingSeconds(ServerPlayer player) {
        return (getCooldownRemainingTicks(player) + 19) / 20;
    }

    /** Returns the owner's recent crater only in the same dimension and six-second window. */
    public static BlockPos getRecentImpactCenter(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        ImpactRecord record = LAST_IMPACT.get(player.getUUID());
        if (record == null || record.level != player.level()) {
            return null;
        }
        long elapsed = player.level().getGameTime() - record.tick;
        return elapsed >= 0L && elapsed <= IMPACT_MEMORY_TICKS ? record.center : null;
    }

    /**
     * Returns the combo anchor while the owned Megalith is falling, or the most
     * recent crater after impact. The active fall takes precedence over an
     * older crater so the star is centered on the zone the player is aiming at.
     */
    public static BlockPos getSeismicCenter(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        MegalithState active = BY_OWNER.get(player.getUUID());
        if (active != null && active.level == player.level()
                && active.phase == MegalithTargetS2CPacket.Phase.FALLING
                && active.landingPos != null && !active.entity.isRemoved()) {
            return active.landingPos.immutable();
        }
        return getRecentImpactCenter(player);
    }

    /** Crosshair target using the same solid-terrain and tier authorization as Quarry. */
    public static BlockPos findTarget(ServerPlayer player) {
        if (!validPlayer(player) || !player.mayBuild()
                || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        HitResult hit = player.pick(TARGET_RANGE, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        BlockPos feet = player.blockPosition();
        if (pos.equals(feet) || pos.equals(feet.below())
                || new AABB(pos).intersects(player.getBoundingBox().inflate(0.05D))
                || level.getBlockEntity(pos) != null) {
            return null;
        }
        return MiningSkills.isSolidTerrain(level, pos, state)
                && MiningBreak.canAbilityBreak(player, pos, state) ? pos : null;
    }

    /** Tier 2 may use a nearby/beneath block when the crosshair has no target. */
    public static BlockPos findExtractionSource(ServerPlayer player, int tier) {
        BlockPos direct = findTarget(player);
        if (direct != null || tier < 2) {
            return direct;
        }
        return findNearbyGround(player);
    }

    private static BlockPos findNearbyGround(ServerPlayer player) {
        if (!validPlayer(player) || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        BlockPos feet = player.blockPosition();
        BlockPos beneath = feet.below();
        if (isValidNearbySource(player, level, beneath, true)) {
            return beneath;
        }
        // Search outward from the player, preferring the block below and then
        // nearby terrain. The direct-target path remains Tier 1's behavior.
        for (int radius = 1; radius <= AUTO_EXTRACT_RANGE; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    for (int dy = -3; dy <= 2; dy++) {
                        BlockPos candidate = feet.offset(dx, dy, dz);
                        if (isValidNearbySource(player, level, candidate, false)) {
                            return candidate;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean isValidNearbySource(ServerPlayer player, ServerLevel level,
                                                BlockPos pos, boolean beneathPlayer) {
        BlockPos feet = player.blockPosition();
        if (pos.equals(feet) || !level.isLoaded(pos) || level.getBlockEntity(pos) != null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!MiningSkills.isSolidTerrain(level, pos, state)
                || !MiningBreak.canAbilityBreak(player, pos, state)) {
            return false;
        }
        // The block supporting the player is explicitly eligible for Tier 2;
        // other blocks may not be ripped out through the player's hitbox.
        return beneathPlayer || pos.equals(feet.below())
                || !new AABB(pos).intersects(player.getBoundingBox());
    }

    /** Ground block under the crosshair, limited to the marked 18-block range. */
    public static BlockPos findLandingZone(ServerPlayer player) {
        if (!validPlayer(player) || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        HitResult hit = player.pick(LANDING_RANGE, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = blockHit.getBlockPos();
        return MiningSkills.isSolidTerrain(level, pos, level.getBlockState(pos)) ? pos : null;
    }

    public static BlockPos findLandingZone(ServerPlayer player, int tier) {
        BlockPos direct = findLandingZone(player);
        return direct != null || tier < 2 ? direct : findNearbyGround(player);
    }

    public static boolean hasValidTarget(ServerPlayer player) {
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        return findExtractionSource(player, getTier(data)) != null;
    }

    private static MegalithState extractBlock(ServerPlayer player, BlockPos sourcePos, int tier) {
        if (!(player.level() instanceof ServerLevel level)) {
            return null;
        }
        BlockState sourceState = level.getBlockState(sourcePos);
        if (!MiningBreak.breakBlock(player, sourcePos, false)) {
            return null;
        }

        TelekineticBlockEntity entity = null;
        MegalithState state = null;
        try {
            entity = TelekineticBlockEntity.createMegalith(level, sourceState, tier);
            Vec3 start = new Vec3(sourcePos.getX() + 0.5D, sourcePos.getY(), sourcePos.getZ() + 0.5D);
            entity.setPos(start.x, start.y, start.z);
            configureHolding(entity);
            state = new MegalithState(player, level, entity, sourcePos, sourceState, tier);
            if (!level.addFreshEntity(entity)) {
                cleanupFailedExtraction(state, level, sourcePos, sourceState);
                return null;
            }
            BY_OWNER.put(player.getUUID(), state);
            BY_ENTITY.put(entity.getUUID(), state);
            LAST_CAST.put(player.getUUID(), level.getGameTime());
            sendExtractionEffects(level, sourcePos, sourceState);
            syncTarget(state);
            return state;
        } catch (RuntimeException exception) {
            if (state != null) {
                cleanupFailedExtraction(state, level, sourcePos, sourceState);
            } else if (entity != null) {
                entity.discard();
                restoreSource(level, sourcePos, sourceState);
            }
            throw exception;
        }
    }

    private static void cleanupFailedExtraction(MegalithState state, ServerLevel level,
                                                BlockPos sourcePos, BlockState sourceState) {
        BY_OWNER.remove(state.ownerId, state);
        BY_ENTITY.remove(state.entity.getUUID(), state);
        state.entity.discard();
        restoreSource(level, sourcePos, sourceState);
    }

    private static void configureHolding(TelekineticBlockEntity entity) {
        entity.noPhysics = true;
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.hurtMarked = true;
    }

    public static boolean hasActive(ServerPlayer player) {
        return player != null && BY_OWNER.containsKey(player.getUUID());
    }

    /** Whether a normal empty-hand attack must yield to a valid holding cast. */
    public static boolean shouldCancelClick(ServerPlayer player) {
        if (!validPlayer(player) || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        MegalithState state = BY_OWNER.get(player.getUUID());
        return state != null && state.phase == MegalithTargetS2CPacket.Phase.HOLDING
                && hasValidOwnerState(state, player);
    }

    /** Left-click intent while holding: capture the current marked ground zone. */
    public static boolean glideHeld(ServerPlayer player) {
        if (!validPlayer(player) || !(player.level() instanceof ServerLevel level)
                || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        MegalithState state = BY_OWNER.get(player.getUUID());
        if (state == null || state.level != level || state.phase != MegalithTargetS2CPacket.Phase.HOLDING
                || state.entity.isRemoved()) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || data.getMagicStance() != MagicStance.COMBAT
                || !data.isManaActive() || !MiningSkills.Ability.MEGALITH.isUnlocked(data)) {
            cancelState(state);
            return false;
        }
        BlockPos zone = findLandingZone(player, state.tier);
        if (zone == null) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_no_target"), true);
            return false;
        }
        state.landingPos = zone;
        state.entity.setMegalithGrowth(1.0F);
        state.glideStart = state.entity.position();
        state.glideTarget = new Vec3(zone.getX() + 0.5D,
                zone.getY() + 1.0D + HOVER_ABOVE_ZONE, zone.getZ() + 0.5D);
        double distance = state.glideStart.distanceTo(state.glideTarget);
        state.glideDuration = Math.max(12, Math.min(60, (int) Math.ceil(distance * 2.0D)));
        setPhase(state, MegalithTargetS2CPacket.Phase.GLIDING);
        state.level.playSound(null, zone, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 1.35F);
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (MegalithState state : List.copyOf(BY_OWNER.values())) {
            if (BY_OWNER.get(state.ownerId) == state) {
                tickState(state);
            }
        }
        for (StunState stun : List.copyOf(STUNNED.values())) {
            tickStun(stun);
        }
    }

    private static void tickState(MegalithState state) {
        ServerPlayer owner = owner(state);
        if (!ownerValid(state, owner)) {
            cancelState(state);
            return;
        }
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        if (data == null || data.getMagicStance() != MagicStance.COMBAT
                || !data.isManaActive() || !MiningSkills.Ability.MEGALITH.isUnlocked(data)) {
            cancelState(state);
            return;
        }
        state.age++;
        switch (state.phase) {
            case LIFTING -> tickLifting(state, owner);
            case SCALING -> tickScaling(state);
            case HOLDING -> tickHolding(state, owner);
            case GLIDING -> tickGliding(state);
            case PAUSING -> tickPausing(state);
            case FALLING -> tickFalling(state);
        }
    }

    private static void tickLifting(MegalithState state, ServerPlayer owner) {
        float t = Math.min(1.0F, state.age / (float) LIFT_TICKS);
        float smooth = smoothStep(t);
        Vec3 desired = state.startPosition.add(
                holdPosition(owner).subtract(state.startPosition).scale(smooth));
        // The extracted block remains at normal size for the entire trip.
        state.entity.setMegalithGrowth(0.0F);
        moveHolding(state.entity, desired);
        if (t >= 1.0F) {
            state.scalePosition = holdPosition(owner);
            moveHolding(state.entity, state.scalePosition);
            state.entity.setDeltaMovement(Vec3.ZERO);
            setPhase(state, MegalithTargetS2CPacket.Phase.SCALING);
        }
    }

    /** Grows only after the block has stopped at the player hover position. */
    private static void tickScaling(MegalithState state) {
        moveHolding(state.entity, state.scalePosition);
        float t = Math.min(1.0F, state.age / (float) SCALE_TICKS);
        state.entity.setMegalithGrowth(smoothStep(t));
        if (t >= 1.0F) {
            state.entity.setMegalithGrowth(1.0F);
            state.entity.setDeltaMovement(Vec3.ZERO);
            setPhase(state, MegalithTargetS2CPacket.Phase.HOLDING);
        }
    }

    private static void tickHolding(MegalithState state, ServerPlayer owner) {
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        if (data == null || data.getMagicStance() != MagicStance.COMBAT
                || !data.isManaActive() || !MiningSkills.Ability.MEGALITH.isUnlocked(data)
                || state.age >= HOLD_TIMEOUT_TICKS) {
            cancelState(state);
            return;
        }
        // HOLDING is also the aiming phase: no separate AIMING packet exists.
        // Track the owner every server tick until LMB enters GLIDING, using a
        // short interpolation so fast movement does not teleport the block.
        Vec3 target = holdPosition(owner);
        state.scalePosition = target;
        Vec3 current = state.entity.position();
        Vec3 next = current.add(target.subtract(current).scale(0.35D));
        if (current.distanceToSqr(target) < 1.0E-4D) {
            next = target;
        }
        moveHolding(state.entity, next);
        state.entity.setMegalithGrowth(1.0F);
        BlockPos zone = findLandingZone(owner, state.tier);
        if (!zoneEquals(state.landingPos, zone)) {
            state.landingPos = zone;
            syncTarget(state);
        }
        if (state.landingPos != null && state.age % 2 == 0) {
            sendLandingMarker(state.level, state.landingPos, state.shape);
        }
    }

    private static Vec3 holdPosition(ServerPlayer owner) {
        return owner.position().add(0.0D, PLAYER_HOVER_HEIGHT, 0.0D);
    }

    private static void moveHolding(TelekineticBlockEntity entity, Vec3 desired) {
        entity.noPhysics = true;
        entity.setNoGravity(true);
        entity.setPos(desired.x, desired.y, desired.z);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.hurtMarked = true;
    }

    private static float smoothStep(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        return t * t * (3.0F - 2.0F * t);
    }

    private static void tickGliding(MegalithState state) {
        float t = Math.min(1.0F, state.age / (float) state.glideDuration);
        float smooth = smoothStep(t);
        Vec3 linear = state.glideStart.add(state.glideTarget.subtract(state.glideStart).scale(smooth));
        // The arc stays above the marked ground; it never dives into the floor.
        Vec3 next = linear.add(0.0D, (float) Math.sin(t * Math.PI) * 1.2F, 0.0D);
        moveHolding(state.entity, next);
        // Landing travel preserves the already-grown form; it never scales.
        state.entity.setMegalithGrowth(1.0F);
        if (t >= 1.0F) {
            moveHolding(state.entity, state.glideTarget);
            setPhase(state, MegalithTargetS2CPacket.Phase.PAUSING);
        }
    }

    private static void tickPausing(MegalithState state) {
        moveHolding(state.entity, state.glideTarget);
        if (state.age >= PAUSE_TICKS) {
            state.fallVelocity = 0.0D;
            setPhase(state, MegalithTargetS2CPacket.Phase.FALLING);
        }
    }

    private static void tickFalling(MegalithState state) {
        if (state.landingPos == null) {
            cancelState(state);
            return;
        }
        if (state.age >= FALL_TIMEOUT_TICKS) {
            impact(state);
            return;
        }
        state.fallVelocity = Math.min(1.25D, state.fallVelocity + 0.09D);
        Vec3 current = state.entity.position();
        double impactY = state.landingPos.getY() + 1.0D;
        double nextY = Math.max(impactY, current.y - state.fallVelocity);
        moveHolding(state.entity, new Vec3(current.x, nextY, current.z));
        if (nextY <= impactY) {
            impact(state);
        }
    }

    private static void impact(MegalithState state) {
        if (state.impacted) {
            return;
        }
        ServerPlayer owner = owner(state);
        if (owner == null) {
            // Without an owner there is no authorized player to break the
            // impact area. Restore the source instead of silently losing it.
            cancelState(state);
            return;
        }
        state.impacted = true;
        BY_OWNER.remove(state.ownerId, state);
        BY_ENTITY.remove(state.entity.getUUID(), state);
        BlockPos center = state.landingPos == null
                ? BlockPos.containing(state.entity.position()) : state.landingPos;
        LAST_IMPACT.put(state.ownerId, new ImpactRecord(state.level, center.immutable(),
                state.level.getGameTime()));
        state.entity.discard();
        syncInactive(owner);

        // Only the carried block is consumed. The requested impact and mob stun
        // must not destroy the surrounding terrain.
        dropHeldBlock(state, owner, center);
        shockwave(state.level, center, state.sourceState, state.shape);
        stunMobs(state.level, center, owner, state.shape);
        SkillNetwork.sendMiningVisual(owner, new MiningVisualS2CPacket(
                MiningVisualS2CPacket.Kind.MEGALITH_IMPACT, 0.65F));
    }

    private static void dropHeldBlock(MegalithState state, ServerPlayer owner, BlockPos center) {
        List<ItemStack> drops = Block.getDrops(state.sourceState, state.level, state.sourcePos,
                null, owner, ItemStack.EMPTY);
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemEntity item = new ItemEntity(state.level, center.getX() + 0.5D,
                    center.getY() + 1.2D, center.getZ() + 0.5D, stack);
            item.setDefaultPickUpDelay();
            item.setDeltaMovement(Vec3.ZERO);
            item.hurtMarked = true;
            state.level.addFreshEntity(item);
        }
    }

    private static void shockwave(ServerLevel level, BlockPos center, BlockState sourceState,
                                  MegalithShape shape) {
        double x = center.getX() + 0.5D;
        double y = center.getY() + 1.1D;
        double z = center.getZ() + 0.5D;
        double radiusX = shape.getHalfWidth() + 0.5D;
        double radiusZ = shape.getHalfDepth() + 0.5D;
        BlockState heldBlockState = sourceState == null || sourceState.isAir()
                ? Blocks.DIRT.defaultBlockState() : sourceState;
        BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.STONE.defaultBlockState());
        // A crisp stone ring replaces the screen-covering explosion and smoke
        // burst while preserving the impact footprint in the ring dimensions.
        for (int i = 0; i < 32; i++) {
            double angle = i * Math.PI / 16.0D;
            level.sendParticles(stone,
                    x + Math.cos(angle) * radiusX, y, z + Math.sin(angle) * radiusZ,
                    1, 0.02D, 0.01D, 0.02D, 0.0D);
        }
        // Keep a small amount of debris from the carried block, but do not let it
        // obscure the ring or the fangs cast immediately after impact.
        for (int dx = shape.getMinX(); dx <= shape.getMaxX(); dx++) {
            for (int dz = shape.getMinZ(); dz <= shape.getMaxZ(); dz++) {
                double particleX = center.getX() + dx + 0.5D;
                double particleZ = center.getZ() + dz + 0.5D;
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, heldBlockState),
                        particleX, y, particleZ, 4, 0.18D, 0.10D, 0.18D, 0.035D);
            }
        }
        level.playSound(null, center, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.3F, 0.65F);
    }

    private static void stunMobs(ServerLevel level, BlockPos center, ServerPlayer owner,
                                 MegalithShape shape) {
        double x = center.getX() + 0.5D;
        double y = center.getY() + 1.0D;
        double z = center.getZ() + 0.5D;
        double halfWidth = shape.getStunWidth() / 2.0D;
        double halfDepth = shape.getStunDepth() / 2.0D;
        double halfHeight = shape.getStunHeight() / 2.0D;
        AABB area = new AABB(x - halfWidth, y - halfHeight, z - halfDepth,
                x + halfWidth, y + halfHeight, z + halfDepth);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area,
                entity -> entity.isAlive() && !entity.getUUID().equals(owner.getUUID()))) {
            if (mob instanceof VoidHeraldEntity herald && herald.shatterBarrierFromMegalith()) {
                // The boss owns the requested 70-tick post-shatter stun; do
                // not replace it with the ordinary Megalith stun duration.
                continue;
            }
            StunState stun = STUNNED.get(mob.getUUID());
            if (stun == null) {
                stun = new StunState(mob);
                STUNNED.put(mob.getUUID(), stun);
                mob.setNoAi(true);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.hurtMarked = true;
            }
            stun.remainingTicks = STUN_DURATION_TICKS;
            emitStunParticles(stun);
        }
    }

    private static void tickStun(StunState stun) {
        Mob mob = stun.mob;
        stun.age++;
        stun.remainingTicks--;
        if (stun.remainingTicks > 0 && mob.isAlive() && !mob.isRemoved()) {
            if (stun.age % STUN_PARTICLE_INTERVAL_TICKS == 0) {
                emitStunParticles(stun);
            }
            return;
        }
        if (mob.isAlive() && !mob.isRemoved()) {
            mob.setNoAi(stun.previousNoAi);
            mob.hurtMarked = true;
        }
        STUNNED.remove(mob.getUUID(), stun);
    }

    /** Emits a dense, rotating stone/dirt cloud around the body and head. */
    private static void emitStunParticles(StunState stun) {
        Mob mob = stun.mob;
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive() || mob.isRemoved()) {
            return;
        }
        double angle = stun.age * 0.55D;
        double radius = Math.max(0.42D, mob.getBbWidth() * 0.78D);
        double bodyY = mob.getY() + mob.getBbHeight() * 0.48D;
        double headY = mob.getY() + mob.getBbHeight() * 0.92D;
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        // Sixteen orbiting debris motes replace the former two-mote emission.
        // Alternating the two block states keeps the cloud readable on any skin.
        for (int i = 0; i < 16; i++) {
            double orbit = angle + i * (Math.PI * 2.0D / 16.0D);
            boolean head = i % 4 == 0;
            double y = (head ? headY : bodyY) + Math.sin(orbit * 1.7D) * 0.16D;
            BlockState debris = i % 3 == 0 ? dirt : stone;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, debris),
                    mob.getX() + Math.cos(orbit) * radius,
                    y,
                    mob.getZ() + Math.sin(orbit) * radius,
                    1, 0.035D, 0.035D, 0.035D, 0.012D);
        }
        // Falling dust fills the silhouette without adding the former stun-only
        // cosy-smoke cloud around both the body and the head.
        level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, stone),
                mob.getX(), bodyY, mob.getZ(), 10, radius, mob.getBbHeight() * 0.35D, radius, 0.018D);
        level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, dirt),
                mob.getX(), headY, mob.getZ(), 6, radius * 0.65D, 0.16D, radius * 0.65D, 0.014D);
        level.sendParticles(ParticleTypes.CRIT, mob.getX(), bodyY, mob.getZ(),
                4, 0.30D, 0.38D, 0.30D, 0.012D);
    }

    private static void sendExtractionEffects(ServerLevel level, BlockPos pos, BlockState state) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                24, 0.4D, 0.5D, 0.4D, 0.06D);
        level.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5D, pos.getY() + 0.8D,
                pos.getZ() + 0.5D, 12, 0.3D, 0.4D, 0.3D, 0.04D);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.9F, 0.75F);
    }

    /** Draws the perimeter of the selected tier's landing contour. */
    private static void sendLandingMarker(ServerLevel level, BlockPos center,
                                          MegalithShape shape) {
        double y = center.getY() + 1.05D;
        for (int x = shape.getMinX(); x <= shape.getMaxX(); x++) {
            for (int z = shape.getMinZ(); z <= shape.getMaxZ(); z++) {
                if (!shape.isBorder(x, z)) {
                    continue;
                }
                level.sendParticles(ParticleTypes.END_ROD,
                        center.getX() + x + 0.5D, y, center.getZ() + z + 0.5D,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static void setPhase(MegalithState state, MegalithTargetS2CPacket.Phase phase) {
        state.phase = phase;
        state.age = 0;
        syncTarget(state);
    }

    private static void syncTarget(MegalithState state) {
        ServerPlayer owner = owner(state);
        if (owner == null) {
            return;
        }
        SkillNetwork.sendMegalithTarget(owner, new MegalithTargetS2CPacket(
                true, state.landingPos, state.phase, state.tier));
    }

    private static void syncInactive(ServerPlayer owner) {
        if (owner != null) {
            SkillNetwork.sendMegalithTarget(owner, MegalithTargetS2CPacket.inactive());
        }
    }

    private static boolean zoneEquals(BlockPos first, BlockPos second) {
        return first == null ? second == null : first.equals(second);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && shouldCancelClick(player)) {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
                glideHeld(player);
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player
                && shouldCancelClick(player)) {
            glideHeld(player);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof TelekineticBlockEntity entity)) {
            return;
        }
        MegalithState state = BY_ENTITY.get(entity.getUUID());
        if (state == null || state.entity != entity) {
            return;
        }
        if (state.phase == MegalithTargetS2CPacket.Phase.FALLING && entity.isRemoved()) {
            impact(state);
        } else {
            cancelState(state);
        }
    }

    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        MegalithState state = BY_OWNER.get(player.getUUID());
        if (state != null) {
            cancelState(state);
        }
    }

    private static void cancelState(MegalithState state) {
        if (!BY_OWNER.remove(state.ownerId, state)) {
            return;
        }
        BY_ENTITY.remove(state.entity.getUUID(), state);
        restoreSource(state.level, state.sourcePos, state.sourceState);
        state.entity.discard();
        syncInactive(owner(state));
    }

    public static void cancelAll() {
        for (MegalithState state : List.copyOf(BY_OWNER.values())) {
            cancelState(state);
        }
        BY_OWNER.clear();
        BY_ENTITY.clear();
        for (StunState stun : List.copyOf(STUNNED.values())) {
            Mob mob = stun.mob;
            if (mob.isAlive() && !mob.isRemoved()) {
                mob.setNoAi(stun.previousNoAi);
            }
        }
        STUNNED.clear();
    }

    public static void clearCooldowns() {
        LAST_CAST.clear();
        LAST_IMPACT.clear();
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        cancelAll();
        clearCooldowns();
    }

    private static ServerPlayer owner(MegalithState state) {
        return state.level.getPlayerByUUID(state.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static boolean ownerValid(MegalithState state, ServerPlayer owner) {
        return owner != null && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator()
                && owner.level() == state.level && state.entity.level() == state.level;
    }

    private static boolean hasValidOwnerState(MegalithState state, ServerPlayer owner) {
        if (!ownerValid(state, owner)) {
            return false;
        }
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        return data != null && data.getMagicStance() == MagicStance.COMBAT
                && data.isManaActive() && MiningSkills.Ability.MEGALITH.isUnlocked(data);
    }

    private static boolean validPlayer(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel
                && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    private static void restoreSource(ServerLevel level, BlockPos pos, BlockState state) {
        if (state != null && level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, 3);
        }
    }

    private static final class ImpactRecord {
        private final ServerLevel level;
        private final BlockPos center;
        private final long tick;

        private ImpactRecord(ServerLevel level, BlockPos center, long tick) {
            this.level = level;
            this.center = center;
            this.tick = tick;
        }
    }

    private static final class MegalithState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final TelekineticBlockEntity entity;
        private final BlockPos sourcePos;
        private final BlockState sourceState;
        private final Vec3 startPosition;
        private final int tier;
        private final MegalithShape shape;
        private MegalithTargetS2CPacket.Phase phase = MegalithTargetS2CPacket.Phase.LIFTING;
        private BlockPos landingPos;
        private int age;
        private Vec3 glideStart = Vec3.ZERO;
        private Vec3 glideTarget = Vec3.ZERO;
        private Vec3 scalePosition = Vec3.ZERO;
        private int glideDuration = 20;
        private double fallVelocity;

        private MegalithState(ServerPlayer owner, ServerLevel level,
                              TelekineticBlockEntity entity, BlockPos sourcePos, BlockState sourceState,
                              int tier) {
            this.ownerId = owner.getUUID();
            this.level = level;
            this.entity = entity;
            this.sourcePos = sourcePos;
            this.sourceState = sourceState;
            this.startPosition = entity.position();
            this.tier = Math.max(1, Math.min(2, tier));
            this.shape = MegalithShape.forTier(this.tier);
            this.scalePosition = this.startPosition;
        }

        private boolean impacted;
    }

    private static final class StunState {
        private final Mob mob;
        private final boolean previousNoAi;
        private int remainingTicks = STUN_DURATION_TICKS;
        private int age;

        private StunState(Mob mob) {
            this.mob = mob;
            this.previousNoAi = mob.isNoAi();
        }
    }
}
