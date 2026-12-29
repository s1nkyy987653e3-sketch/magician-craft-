package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.ArsenalStateS2CPacket;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative Telekinetic Arsenal extraction, halo, firing and impact. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class TelekineticArsenalManager {
    public static final int ARSENAL_SIZE = 5;
    public static final int EXTRACTION_RADIUS = 5;
    public static final int SUMMON_ANIMATION_TICKS = 40;
    public static final int FRONTAL_RISE_TICKS = 20;
    public static final int COOLDOWN_TICKS = 400;
    public static final float ACTIVATION_MANA_COST = 35.0F;
    public static final double LAUNCH_SPEED = 2.4D;
    public static final float IMPACT_DAMAGE = 15.0F;
    public static final int HOVER_TIMEOUT_TICKS = 20 * 20;

    private static final int FLIGHT_TIMEOUT_TICKS = 100;
    private static final double HALO_RADIUS = 0.8D;
    private static final double SHOULDER_HEIGHT = 1.4D;
    private static final double HALO_ABOVE_SHOULDERS = 0.6D;
    private static final float[] HALO_ANGLES = {-50.0F, -25.0F, 0.0F, 25.0F, 50.0F};

    private static final Map<UUID, ArsenalState> BY_OWNER = new ConcurrentHashMap<>();
    private static final Map<UUID, TrackedBlock> BY_ENTITY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SUMMON = new ConcurrentHashMap<>();

    private TelekineticArsenalManager() {
    }

    /** Activates the complete cast, including validation and mana payment. */
    public static boolean activate(ServerPlayer player, SkillData data) {
        if (!validPlayer(player) || data == null) {
            return false;
        }
        if (BY_OWNER.containsKey(player.getUUID())) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.arsenal_active"), true);
            return false;
        }
        if (isOnCooldown(player)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.arsenal_cooldown", getCooldownRemainingSeconds(player)), true);
            return false;
        }
        if (!MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_ability_locked"), true);
            return false;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            return false;
        }
        if (data.getMagicStance() != MagicStance.COMBAT) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.stance_required"), true);
            return false;
        }
        if (!data.isManaActive() || data.getCurrentMana() <= ACTIVATION_MANA_COST) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }

        List<BlockPos> positions = findExtractionPositions(player);
        if (positions.size() != ARSENAL_SIZE) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_no_target"), true);
            return false;
        }

        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (!ManaManager.tryConsume(player, data, ACTIVATION_MANA_COST, false)) {
            return false;
        }
        boolean success;
        try {
            success = extract(player, positions);
        } catch (RuntimeException exception) {
            restoreMana(player, data, before, wasActive);
            throw exception;
        }
        if (!success) {
            restoreMana(player, data, before, wasActive);
            return false;
        }
        LAST_SUMMON.put(player.getUUID(), player.level().getGameTime());
        syncOwnerState(player);
        ExperienceManager.addXp(player, ExperienceCategory.MANA, ACTIVATION_MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    private static void restoreMana(ServerPlayer player, SkillData data,
                                    float before, boolean wasActive) {
        data.setCurrentMana(before);
        data.setManaActive(wasActive);
        ManaManager.refreshModifiers(player, data);
        SkillNetwork.syncMana(player, data, true);
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return player != null && getCooldownRemainingTicks(player) > 0;
    }

    public static int getCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long summoned = LAST_SUMMON.get(player.getUUID());
        if (summoned == null) {
            return 0;
        }
        long elapsed = player.level().getGameTime() - summoned;
        if (elapsed < 0L) {
            return COOLDOWN_TICKS;
        }
        return (int) Math.max(0L, Math.min((long) COOLDOWN_TICKS, COOLDOWN_TICKS - elapsed));
    }

    public static int getCooldownRemainingSeconds(ServerPlayer player) {
        return (getCooldownRemainingTicks(player) + 19) / 20;
    }

    /** Finds five solid, harvestable terrain blocks in the frontal vision cone. */
    public static List<BlockPos> findExtractionPositions(ServerPlayer player) {
        if (!validPlayer(player) || !player.mayBuild()
                || !(player.level() instanceof ServerLevel level)) {
            return List.of();
        }
        BlockPos center = player.blockPosition();
        Vec3 forward = horizontalLook(player);
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos mutable : BlockPos.betweenClosed(
                center.offset(-EXTRACTION_RADIUS, -4, -EXTRACTION_RADIUS),
                center.offset(EXTRACTION_RADIUS, 1, EXTRACTION_RADIUS))) {
            BlockPos pos = mutable.immutable();
            if (!isInFrontCone(player, pos, forward, right)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (isValidExtractionBlock(level, player, pos, state)) {
                candidates.add(pos);
            }
        }
        candidates.sort(Comparator.comparingDouble((BlockPos pos) -> forwardDistance(player, pos, forward))
                .thenComparingDouble(pos -> Math.abs(horizontalDelta(player, pos).dot(right)))
                .thenComparingDouble(pos -> horizontalDelta(player, pos).lengthSqr()));
        if (candidates.size() > ARSENAL_SIZE) {
            return List.copyOf(candidates.subList(0, ARSENAL_SIZE));
        }
        return List.copyOf(candidates);
    }

    /** Horizontal 90-degree cone, measured from two through five blocks ahead. */
    static boolean isInFrontCone(ServerPlayer player, BlockPos pos, Vec3 forward, Vec3 right) {
        Vec3 delta = horizontalDelta(player, pos);
        double forwardDistance = delta.dot(forward);
        if (forwardDistance < 2.0D || forwardDistance > 5.0D || delta.lengthSqr() < 1.0E-6D) {
            return false;
        }
        double cosine = delta.normalize().dot(forward);
        return cosine >= Math.cos(Math.PI / 4.0D) - 1.0E-6D
                && Math.abs(delta.dot(right)) <= forwardDistance + 1.0E-6D;
    }

    private static Vec3 horizontalDelta(ServerPlayer player, BlockPos pos) {
        return new Vec3(pos.getX() + 0.5D - player.getX(), 0.0D,
                pos.getZ() + 0.5D - player.getZ());
    }

    private static double forwardDistance(ServerPlayer player, BlockPos pos, Vec3 forward) {
        return horizontalDelta(player, pos).dot(forward);
    }

    private static boolean isValidExtractionBlock(ServerLevel level, ServerPlayer player,
                                                   BlockPos pos, BlockState state) {
        BlockPos center = player.blockPosition();
        // Never remove the feet/head of the player, the support below them, or
        // a block entity whose contents cannot be represented by a block visual.
        return !pos.equals(center) && !pos.equals(center.below())
                && !new AABB(pos).intersects(player.getBoundingBox().inflate(0.05D))
                && MiningSkills.isSolidTerrain(level, pos, state)
                && level.getBlockEntity(pos) == null
                && MiningBreak.canAbilityBreak(player, pos, state);
    }

    public static boolean hasValidExtraction(ServerPlayer player) {
        return findExtractionPositions(player).size() == ARSENAL_SIZE;
    }

    /** Transactional extraction used after the generic ability payment path. */
    public static boolean extract(ServerPlayer player) {
        if (!validPlayer(player) || BY_OWNER.containsKey(player.getUUID()) || isOnCooldown(player)) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isManaActive()
                || !MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data)
                || data.getMagicStance() != MagicStance.COMBAT) {
            return false;
        }
        List<BlockPos> positions = findExtractionPositions(player);
        return positions.size() == ARSENAL_SIZE && extract(player, positions);
    }

    private static boolean extract(ServerPlayer player, List<BlockPos> positions) {
        if (!validPlayer(player) || positions.size() != ARSENAL_SIZE
                || BY_OWNER.containsKey(player.getUUID()) || isOnCooldown(player)
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isManaActive()
                || !MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data)
                || data.getMagicStance() != MagicStance.COMBAT) {
            return false;
        }

        Map<BlockPos, BlockState> sources = new LinkedHashMap<>();
        Set<BlockPos> removed = new HashSet<>();
        List<TrackedBlock> created = new ArrayList<>();
        ArsenalState arsenal = null;
        try {
            // Validate the whole cast before changing the world.
            for (BlockPos pos : positions) {
                BlockState state = level.getBlockState(pos);
                if (!isValidExtractionBlock(level, player, pos, state)) {
                    return false;
                }
                sources.put(pos, state);
            }
            for (BlockPos pos : positions) {
                if (!MiningBreak.breakBlock(player, pos, false)) {
                    return abortExtraction(arsenal, created, level, sources, removed);
                }
                removed.add(pos);
            }

            arsenal = new ArsenalState(player, level);
            BY_OWNER.put(player.getUUID(), arsenal);
            for (int i = 0; i < positions.size(); i++) {
                BlockPos sourcePos = positions.get(i);
                BlockState sourceState = sources.get(sourcePos);
                TelekineticBlockEntity entity = TelekineticBlockEntity.createArsenal(level, sourceState);
                if (entity.getBlockState().isAir()) {
                    throw new IllegalStateException("Could not create an arsenal block visual");
                }
                // Falling-block rendering and the entity bounding box both use
                // a bottom-center origin; keep the visual and swept hitbox aligned.
                Vec3 start = new Vec3(sourcePos.getX() + 0.5D, sourcePos.getY(),
                        sourcePos.getZ() + 0.5D);
                entity.setPos(start.x, start.y, start.z);
                configureHolding(entity);
                TrackedBlock tracked = new TrackedBlock(arsenal, entity, sourcePos, sourceState, i);
                created.add(tracked);
                arsenal.blocks.add(tracked);
                if (!level.addFreshEntity(entity)) {
                    return abortExtraction(arsenal, created, level, sources, removed);
                }
                BY_ENTITY.put(entity.getUUID(), tracked);
            }
            for (BlockPos pos : positions) {
                sendExtractionEffects(level, pos, sources.get(pos));
            }
            return true;
        } catch (RuntimeException exception) {
            abortExtraction(arsenal, created, level, sources, removed);
            throw exception;
        }
    }

    private static boolean abortExtraction(ArsenalState arsenal, List<TrackedBlock> created,
                                           ServerLevel level, Map<BlockPos, BlockState> sources,
                                           Set<BlockPos> removed) {
        if (arsenal != null) {
            BY_OWNER.remove(arsenal.ownerId, arsenal);
        }
        for (TrackedBlock tracked : created) {
            BY_ENTITY.remove(tracked.entity.getUUID(), tracked);
            tracked.entity.discard();
        }
        if (arsenal != null) {
            arsenal.blocks.clear();
        }
        for (BlockPos pos : removed) {
            restoreSource(level, pos, sources.get(pos));
        }
        return false;
    }

    private static void configureHolding(TelekineticBlockEntity entity) {
        entity.noPhysics = true;
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.hurtMarked = true;
    }

    /** Fires the next held block toward the server player's crosshair. */
    public static boolean tryFire(ServerPlayer player) {
        if (!validPlayer(player) || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data)
                || data.getMagicStance() != MagicStance.COMBAT || !data.isManaActive()) {
            return false;
        }
        if (!player.getMainHandItem().isEmpty()) {
            if (hasActive(player)) {
                player.displayClientMessage(Component.translatable(
                        "message.magiciancraft.arsenal_empty_hand"), true);
            }
            return false;
        }
        ArsenalState arsenal = BY_OWNER.get(player.getUUID());
        if (arsenal == null || arsenal.level != level) {
            return false;
        }
        TrackedBlock next = null;
        for (TrackedBlock tracked : arsenal.blocks) {
            if (tracked.phase == Phase.HOLDING && !tracked.entity.isRemoved()) {
                next = tracked;
                break;
            }
        }
        if (next == null || arsenal.age < SUMMON_ANIMATION_TICKS
                || arsenal.lastFireTick == level.getGameTime()) {
            return false;
        }

        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        Vec3 origin = next.entity.position().add(0.0D, next.entity.getBbHeight() * 0.5D, 0.0D);
        Vec3 target = crosshairTarget(player, look, origin);
        Vec3 direction = target.subtract(origin);
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = look;
        } else {
            direction = direction.normalize();
        }

        arsenal.lastFireTick = level.getGameTime();
        next.phase = Phase.LAUNCHED;
        next.age = 0;
        next.collisionTargetId = null;
        next.launchVelocity = direction.scale(LAUNCH_SPEED);
        next.entity.noPhysics = false;
        next.entity.setNoGravity(false);
        next.entity.setDeltaMovement(next.launchVelocity);
        next.entity.setOnGround(false);
        next.entity.hurtMarked = true;
        arsenal.shotsFired++;
        syncState(arsenal);
        level.playSound(null, next.entity.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 1.35F);
        sendFlightTrail(next, next.entity.position());
        return true;
    }

    private static Vec3 crosshairTarget(ServerPlayer player, Vec3 look, Vec3 fallbackOrigin) {
        HitResult blockHit = player.pick(64.0D, 0.0F, false);
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(look.scale(64.0D));
        Collision entityHit = findCrosshairEntity(player, from, to);
        if (entityHit != null && (blockHit.getType() != HitResult.Type.BLOCK
                || from.distanceToSqr(entityHit.point) <= from.distanceToSqr(blockHit.getLocation()))) {
            return entityHit.point;
        }
        return blockHit.getType() == HitResult.Type.BLOCK
                ? blockHit.getLocation() : fallbackOrigin.add(look.scale(32.0D));
    }

    private static Collision findCrosshairEntity(ServerPlayer player, Vec3 from, Vec3 to) {
        AABB search = new AABB(
                Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z),
                Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z))
                .inflate(2.0D);
        Collision best = null;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, search,
                entity -> entity.isAlive() && !entity.getUUID().equals(player.getUUID()))) {
            Optional<Vec3> hit = target.getBoundingBox().clip(from, to);
            if (hit.isPresent()) {
                double distance = from.distanceToSqr(hit.get());
                if (best == null || distance < best.distance) {
                    best = new Collision(target, hit.get(), distance);
                }
            }
        }
        return best;
    }

    public static boolean hasActive(ServerPlayer player) {
        return player != null && BY_OWNER.containsKey(player.getUUID());
    }

    /** Whether normal block/entity attacks must yield to an active empty-hand arsenal. */
    public static boolean shouldCancelClick(ServerPlayer player) {
        if (!validPlayer(player) || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        ArsenalState arsenal = BY_OWNER.get(player.getUUID());
        return arsenal != null && hasValidOwnerState(arsenal, player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && shouldCancelClick(player)) {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
                tryFire(player);
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player
                && shouldCancelClick(player)) {
            tryFire(player);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ArsenalState arsenal : List.copyOf(BY_OWNER.values())) {
            if (BY_OWNER.get(arsenal.ownerId) == arsenal) {
                tickArsenal(arsenal);
            }
        }
    }

    private static void tickArsenal(ArsenalState arsenal) {
        ServerPlayer owner = owner(arsenal);
        if (!hasValidOwnerState(arsenal, owner)) {
            // Do not leave a paid cast hovering or firing after its stance,
            // mana, or explicit unlock is no longer valid.
            cancelState(arsenal);
            return;
        }
        arsenal.age++;
        for (TrackedBlock tracked : List.copyOf(arsenal.blocks)) {
            if (BY_ENTITY.get(tracked.entity.getUUID()) != tracked) {
                continue;
            }
            if (tracked.entity.isRemoved() || !tracked.entity.isAlive()) {
                if (tracked.phase == Phase.LAUNCHED) {
                    impact(tracked, tracked.entity.position(), true);
                } else {
                    cancelTracked(tracked);
                }
                continue;
            }
            if (tracked.phase == Phase.HOLDING) {
                tickHolding(arsenal, tracked, owner);
            } else {
                tickLaunched(tracked);
            }
        }
        if (arsenal.age >= HOVER_TIMEOUT_TICKS) {
            for (TrackedBlock tracked : List.copyOf(arsenal.blocks)) {
                if (tracked.phase == Phase.HOLDING) {
                    timeoutTracked(tracked);
                }
            }
        }
    }

    private static void tickHolding(ArsenalState arsenal, TrackedBlock tracked,
                                    ServerPlayer owner) {
        int age = arsenal.age;
        Vec3 desired;
        if (age < FRONTAL_RISE_TICKS) {
            float t = smoothStep(age / (float) FRONTAL_RISE_TICKS);
            desired = tracked.startPosition.add(
                    frontalPosition(owner, tracked.haloIndex).subtract(tracked.startPosition).scale(t));
        } else if (age < SUMMON_ANIMATION_TICKS) {
            float t = smoothStep((age - FRONTAL_RISE_TICKS)
                    / (float) (SUMMON_ANIMATION_TICKS - FRONTAL_RISE_TICKS));
            desired = glidePosition(owner, tracked.haloIndex, age, t);
        } else {
            desired = haloPosition(owner, tracked.haloIndex, age);
        }
        float scale = animationScale(age);
        tracked.entity.setAnimationScale(scale);
        Vec3 current = tracked.entity.position();
        Vec3 next = age <= SUMMON_ANIMATION_TICKS ? desired
                : current.add(desired.subtract(current).scale(0.35D));
        if (current.distanceToSqr(desired) < 1.0E-4D) {
            next = desired;
        }
        tracked.entity.noPhysics = true;
        tracked.entity.setNoGravity(true);
        tracked.entity.setPos(next.x, next.y, next.z);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.setOnGround(false);
        tracked.entity.hurtMarked = true;
        if (arsenal.age % 4 == 0) {
            sendLiftParticles(tracked.level, tracked.state, next, arsenal.age + tracked.haloIndex);
        }
    }

    private static float animationScale(int age) {
        if (age < FRONTAL_RISE_TICKS) {
            return 1.0F;
        }
        if (age < SUMMON_ANIMATION_TICKS) {
            float t = smoothStep((age - FRONTAL_RISE_TICKS)
                    / (float) (SUMMON_ANIMATION_TICKS - FRONTAL_RISE_TICKS));
            return 1.0F + (TelekineticBlockEntity.ARSENAL_SCALE - 1.0F) * t;
        }
        return TelekineticBlockEntity.ARSENAL_SCALE;
    }

    private static float smoothStep(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        return t * t * (3.0F - 2.0F * t);
    }

    private static Vec3 frontalPosition(ServerPlayer owner, int index) {
        Vec3 forward = horizontalLook(owner);
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        int safeIndex = Math.max(0, Math.min(HALO_ANGLES.length - 1, index));
        double lateral = (safeIndex - 2) * 0.42D;
        double distance = 2.4D + (safeIndex % 2) * 0.25D;
        return owner.getEyePosition().add(forward.scale(distance))
                .add(right.scale(lateral)).add(0.0D, -0.5D, 0.0D);
    }

    private static Vec3 glidePosition(ServerPlayer owner, int index, int age, float t) {
        Vec3 from = frontalPosition(owner, index);
        Vec3 to = haloPosition(owner, index, age);
        Vec3 linear = from.add(to.subtract(from).scale(t));
        // The vertical arc carries the blocks over the shoulders instead of
        // dragging them through the player's bounding box.
        return linear.add(0.0D, Math.sin(t * Math.PI) * 1.1D, 0.0D);
    }

    private static Vec3 horizontalLook(ServerPlayer owner) {
        Vec3 look = owner.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-6D) {
            double yaw = Math.toRadians(owner.getYRot());
            horizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return horizontal.normalize();
    }

    /** Arc behind the shoulders, following yaw and adding a small vertical bob. */
    static Vec3 haloPosition(ServerPlayer owner, int index, int age) {
        Vec3 horizontal = horizontalLook(owner);
        Vec3 behind = horizontal.scale(-1.0D);
        Vec3 right = new Vec3(-horizontal.z, 0.0D, horizontal.x);
        int safeIndex = Math.max(0, Math.min(HALO_ANGLES.length - 1, index));
        double angle = Math.toRadians(HALO_ANGLES[safeIndex]);
        Vec3 offset = behind.scale(Math.cos(angle) * HALO_RADIUS)
                .add(right.scale(Math.sin(angle) * HALO_RADIUS));
        double bob = Math.sin((age + safeIndex * 7) * 0.18D) * 0.08D;
        return owner.position().add(offset).add(0.0D,
                SHOULDER_HEIGHT + HALO_ABOVE_SHOULDERS + bob, 0.0D);
    }

    private static void tickLaunched(TrackedBlock tracked) {
        tracked.age++;
        if (tracked.age >= FLIGHT_TIMEOUT_TICKS) {
            timeoutTracked(tracked);
            return;
        }
        Vec3 current = tracked.entity.position();
        Vec3 velocity = tracked.launchVelocity;
        Vec3 next = current.add(velocity);
        double centerOffset = tracked.entity.getBbHeight() * 0.5D;
        Vec3 from = current.add(0.0D, centerOffset, 0.0D);
        Vec3 to = next.add(0.0D, centerOffset, 0.0D);

        Collision entityCollision = findEntityCollision(tracked, current, next, from, to);
        BlockHitResult blockHit = tracked.level.clip(new ClipContext(
                from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, tracked.entity));
        boolean blockCollision = blockHit.getType() == HitResult.Type.BLOCK;
        if (entityCollision != null && (!blockCollision
                || from.distanceToSqr(entityCollision.point) <= from.distanceToSqr(blockHit.getLocation()))) {
            tracked.collisionTargetId = entityCollision.entity.getUUID();
            impact(tracked, entityCollision.point, true);
            return;
        }
        if (blockCollision) {
            impact(tracked, blockHit.getLocation(), true);
            return;
        }

        tracked.entity.noPhysics = false;
        tracked.entity.setNoGravity(false);
        tracked.entity.setDeltaMovement(velocity);
        tracked.entity.move(MoverType.SELF, velocity);
        tracked.entity.hurtMarked = true;
        Vec3 moved = tracked.entity.position();
        if (moved.distanceToSqr(next) > 1.0E-6D || tracked.entity.onGround()) {
            impact(tracked, moved, true);
            return;
        }
        sendFlightTrail(tracked, moved);
    }

    private static Collision findEntityCollision(TrackedBlock tracked, Vec3 current, Vec3 next,
                                                  Vec3 from, Vec3 to) {
        AABB fromBox = boxAt(tracked.entity, current);
        AABB toBox = boxAt(tracked.entity, next);
        AABB swept = new AABB(
                Math.min(fromBox.minX, toBox.minX), Math.min(fromBox.minY, toBox.minY),
                Math.min(fromBox.minZ, toBox.minZ), Math.max(fromBox.maxX, toBox.maxX),
                Math.max(fromBox.maxY, toBox.maxY), Math.max(fromBox.maxZ, toBox.maxZ))
                .inflate(0.12D);
        double halfWidth = tracked.entity.getBbWidth() * 0.5D;
        double halfHeight = tracked.entity.getBbHeight() * 0.5D;
        Collision best = null;
        for (LivingEntity target : tracked.level.getEntitiesOfClass(LivingEntity.class, swept,
                entity -> entity.isAlive() && !entity.getUUID().equals(tracked.arsenal.ownerId))) {
            Optional<Vec3> hit = target.getBoundingBox()
                    .inflate(halfWidth, halfHeight, halfWidth).clip(from, to);
            if (hit.isPresent()) {
                double distance = from.distanceToSqr(hit.get());
                if (best == null || distance < best.distance) {
                    best = new Collision(target, hit.get(), distance);
                }
            }
        }
        return best;
    }

    private static AABB boxAt(Entity entity, Vec3 position) {
        double halfWidth = entity.getBbWidth() * 0.5D;
        return new AABB(position.x - halfWidth, position.y, position.z - halfWidth,
                position.x + halfWidth, position.y + entity.getBbHeight(), position.z + halfWidth);
    }

    private static void impact(TrackedBlock tracked, Vec3 impact, boolean kinetic) {
        if (!detach(tracked)) {
            return;
        }
        ServerPlayer owner = owner(tracked.arsenal);
        Vec3 point = impact == null ? tracked.entity.position() : impact;
        BlockPos pos = BlockPos.containing(point);
        dropLoot(tracked, point, owner);

        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y, point.z, 64, 0.75D, 0.75D, 0.75D, 0.10D);
        tracked.level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
                32, 0.65D, 0.65D, 0.65D, 0.10D);
        tracked.level.sendParticles(ParticleTypes.LARGE_SMOKE, point.x, point.y, point.z,
                16, 0.55D, 0.55D, 0.55D, 0.04D);
        tracked.level.playSound(null, pos, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.3F, 1.65F);
        tracked.level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.1F, 1.65F);

        if (kinetic && owner != null && tracked.collisionTargetId != null) {
            Entity entity = tracked.level.getEntity(tracked.collisionTargetId);
            if (entity instanceof LivingEntity target && target.isAlive()) {
                CombatAbilityEvents.runWithoutProcs(owner,
                        () -> target.hurt(tracked.level.damageSources().playerAttack(owner),
                                IMPACT_DAMAGE));
            }
        }
        tracked.entity.discard();
    }

    private static void timeoutTracked(TrackedBlock tracked) {
        if (!detach(tracked)) {
            return;
        }
        Vec3 point = tracked.entity.position();
        dropLoot(tracked, point, owner(tracked.arsenal));
        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y + 0.2D, point.z, 10, 0.25D, 0.35D, 0.25D, 0.025D);
        tracked.level.playSound(null, BlockPos.containing(point), SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 0.55F, 1.35F);
        tracked.entity.discard();
    }

    private static void dropLoot(TrackedBlock tracked, Vec3 point, ServerPlayer owner) {
        List<ItemStack> drops = Block.getDrops(tracked.state, tracked.level,
                BlockPos.containing(point), null, owner, ItemStack.EMPTY);
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemEntity item = new ItemEntity(tracked.level, point.x, point.y, point.z, stack);
            item.setDefaultPickUpDelay();
            item.setDeltaMovement(Vec3.ZERO);
            item.hurtMarked = true;
            tracked.level.addFreshEntity(item);
        }
    }

    private static void sendExtractionEffects(ServerLevel level, BlockPos pos, BlockState state) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                x, y, z, 14, 0.3D, 0.45D, 0.3D, 0.05D);
        level.sendParticles(ParticleTypes.ENCHANT, x, y + 0.25D, z,
                10, 0.25D, 0.35D, 0.25D, 0.04D);
        level.sendParticles(ParticleTypes.PORTAL, x, y + 0.35D, z,
                5, 0.2D, 0.3D, 0.2D, 0.03D);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.7F, 1.3F);
    }

    private static void sendLiftParticles(ServerLevel level, BlockState state,
                                          Vec3 point, int phase) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                point.x, point.y + 0.15D, point.z, 3, 0.16D, 0.35D, 0.16D, 0.025D);
        level.sendParticles(phase % 8 == 0 ? ParticleTypes.ENCHANT : ParticleTypes.PORTAL,
                point.x, point.y + 0.25D, point.z, 2, 0.15D, 0.25D, 0.15D, 0.025D);
    }

    private static void sendFlightTrail(TrackedBlock tracked, Vec3 point) {
        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y + 0.2D, point.z, 2, 0.08D, 0.08D, 0.08D, 0.01D);
        tracked.level.sendParticles(ParticleTypes.PORTAL,
                point.x, point.y + 0.25D, point.z, 1, 0.12D, 0.12D, 0.12D, 0.02D);
        tracked.level.sendParticles(ParticleTypes.ENCHANT,
                point.x, point.y + 0.25D, point.z, 1, 0.12D, 0.12D, 0.12D, 0.02D);
    }

    private static boolean detach(TrackedBlock tracked) {
        if (!BY_ENTITY.remove(tracked.entity.getUUID(), tracked)) {
            return false;
        }
        ArsenalState arsenal = tracked.arsenal;
        arsenal.blocks.remove(tracked);
        if (arsenal.blocks.isEmpty()) {
            BY_OWNER.remove(arsenal.ownerId, arsenal);
            syncInactive(arsenal);
        } else {
            syncState(arsenal);
        }
        return true;
    }

    private static void syncOwnerState(ServerPlayer player) {
        ArsenalState arsenal = BY_OWNER.get(player.getUUID());
        if (arsenal != null) {
            syncState(arsenal);
        }
    }

    private static int remainingHeldBlocks(ArsenalState arsenal) {
        int remaining = 0;
        for (TrackedBlock tracked : arsenal.blocks) {
            if (tracked.phase == Phase.HOLDING && !tracked.entity.isRemoved()) {
                remaining++;
            }
        }
        return remaining;
    }

    private static void syncState(ArsenalState arsenal) {
        ServerPlayer owner = owner(arsenal);
        if (owner != null) {
            SkillNetwork.sendArsenalState(owner,
                    new ArsenalStateS2CPacket(true, remainingHeldBlocks(arsenal)));
        }
    }

    private static void syncInactive(ArsenalState arsenal) {
        ServerPlayer owner = owner(arsenal);
        if (owner != null) {
            SkillNetwork.sendArsenalState(owner, ArsenalStateS2CPacket.inactive());
        }
    }

    private static void cancelTracked(TrackedBlock tracked) {
        if (!detach(tracked)) {
            return;
        }
        if (tracked.phase == Phase.HOLDING) {
            restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        } else {
            dropLoot(tracked, tracked.entity.position(), owner(tracked.arsenal));
        }
        tracked.entity.discard();
    }

    private static void cancelState(ArsenalState arsenal) {
        BY_OWNER.remove(arsenal.ownerId, arsenal);
        for (TrackedBlock tracked : List.copyOf(arsenal.blocks)) {
            BY_ENTITY.remove(tracked.entity.getUUID(), tracked);
            // Cleanup is not an impact: return every unimpacted source and
            // discard the transient visual without creating loot.
            restoreSource(arsenal.level, tracked.sourcePos, tracked.state);
            tracked.entity.discard();
        }
        arsenal.blocks.clear();
        syncInactive(arsenal);
    }

    public static void clearCooldowns() {
        LAST_SUMMON.clear();
    }

    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ArsenalState arsenal = BY_OWNER.get(player.getUUID());
        if (arsenal != null) {
            cancelState(arsenal);
        }
    }

    /** Restores unimpacted sources and discards transient entities without drops. */
    public static void cancelAll() {
        for (ArsenalState arsenal : List.copyOf(BY_OWNER.values())) {
            cancelState(arsenal);
        }
        BY_ENTITY.clear();
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof TelekineticBlockEntity entity)) {
            return;
        }
        TrackedBlock tracked = BY_ENTITY.get(entity.getUUID());
        if (tracked == null || tracked.entity != entity) {
            return;
        }
        if (tracked.phase == Phase.LAUNCHED && entity.level() == tracked.level && entity.isRemoved()) {
            impact(tracked, entity.position(), true);
        } else {
            cancelTracked(tracked);
        }
    }

    private static ServerPlayer owner(ArsenalState arsenal) {
        return arsenal.level.getPlayerByUUID(arsenal.ownerId) instanceof ServerPlayer player
                ? player : null;
    }

    private static boolean ownerValid(ArsenalState arsenal, ServerPlayer owner) {
        return owner != null && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator()
                && owner.level() == arsenal.level && arsenal.level == owner.level();
    }

    private static boolean hasValidOwnerState(ArsenalState arsenal, ServerPlayer owner) {
        if (!ownerValid(arsenal, owner)) {
            return false;
        }
        SkillData data = SkillCapabilities.get(owner).orElse(null);
        return data != null && data.isManaActive() && data.getMagicStance() == MagicStance.COMBAT
                && MiningSkills.Ability.TELEKINETIC_ARSENAL.isUnlocked(data);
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

    private enum Phase {
        HOLDING,
        LAUNCHED
    }

    private static final class Collision {
        private final Entity entity;
        private final Vec3 point;
        private final double distance;

        private Collision(Entity entity, Vec3 point, double distance) {
            this.entity = entity;
            this.point = point;
            this.distance = distance;
        }
    }

    private static final class ArsenalState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final List<TrackedBlock> blocks = new ArrayList<>();
        private int age;
        private int shotsFired;
        private long lastFireTick = Long.MIN_VALUE;

        private ArsenalState(ServerPlayer owner, ServerLevel level) {
            this.ownerId = owner.getUUID();
            this.level = level;
        }
    }

    private static final class TrackedBlock {
        private final ArsenalState arsenal;
        private final TelekineticBlockEntity entity;
        private final ServerLevel level;
        private final BlockPos sourcePos;
        private final BlockState state;
        private final int haloIndex;
        private final Vec3 startPosition;
        private Phase phase = Phase.HOLDING;
        private int age;
        private Vec3 launchVelocity = Vec3.ZERO;
        private UUID collisionTargetId;

        private TrackedBlock(ArsenalState arsenal, TelekineticBlockEntity entity,
                             BlockPos sourcePos, BlockState state, int haloIndex) {
            this.arsenal = arsenal;
            this.entity = entity;
            this.level = arsenal.level;
            this.sourcePos = sourcePos;
            this.state = state;
            this.haloIndex = haloIndex;
            this.startPosition = entity.position();
        }
    }
}
