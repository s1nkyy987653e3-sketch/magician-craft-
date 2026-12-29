package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.network.MiningVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Two-stage, server-authoritative Telekinetic Quarry hover/launch mechanics. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class TelekineticQuarryManager {
    private static final double TARGET_RANGE = 7.0D;
    private static final double HOVER_DISTANCE = 2.2D;
    private static final double LAUNCH_SPEED = 1.75D;
    private static final int LAUNCH_TIMEOUT_TICKS = 100;
    private static final float IMPACT_DAMAGE = 12.0F;

    /* Entity id -> tracked block, and owner id -> the currently hovered entity. */
    private static final Map<UUID, TelekineticBlock> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> HOVER_BY_OWNER = new ConcurrentHashMap<>();

    private TelekineticQuarryManager() {
    }

    /** Finds a block which both the ray trace and the hardness tier allow. */
    public static BlockPos findTarget(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        HitResult hit = player.pick(TARGET_RANGE, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        return MiningSkills.isSolidTerrain(level, pos, state)
                && MiningBreak.canAbilityBreak(player, pos, state) ? pos : null;
    }

    /** Extracts the aimed block without drops and starts its collision-free hover. */
    public static boolean extract(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || HOVER_BY_OWNER.containsKey(player.getUUID())) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isManaActive() || data.getMagicStance() != MagicStance.MINING
                || !MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data)) {
            return false;
        }
        BlockPos sourcePos = findTarget(player);
        if (sourcePos == null) {
            return false;
        }
        BlockState state = level.getBlockState(sourcePos);
        // This is the only source-removal pass. Protection events still run,
        // but no loot is emitted until the launched block actually impacts.
        if (!MiningBreak.breakBlock(player, sourcePos, false)) {
            return false;
        }

        TelekineticBlockEntity entity = null;
        TelekineticBlock tracked = null;
        try {
            entity = createEntity(level, state);
            Vec3 holdPos = hoverPosition(player);
            entity.setPos(holdPos.x, holdPos.y, holdPos.z);
            configureHolding(entity);
            tracked = new TelekineticBlock(player, entity, level, state, sourcePos);
            if (!level.addFreshEntity(entity)) {
                entity.discard();
                restoreSource(level, sourcePos, state);
                return false;
            }
            ACTIVE.put(entity.getUUID(), tracked);
            HOVER_BY_OWNER.put(player.getUUID(), entity.getUUID());
            level.sendParticles(ParticleTypes.SOUL, holdPos.x, holdPos.y, holdPos.z,
                    16, 0.3D, 0.3D, 0.3D, 0.04D);
            level.playSound(null, sourcePos, SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 0.8F, 1.25F);
            sendLiftingEffects(level, state, sourcePos);
            return true;
        } catch (RuntimeException exception) {
            if (tracked != null) {
                ACTIVE.remove(tracked.entity.getUUID(), tracked);
                HOVER_BY_OWNER.remove(tracked.ownerId, tracked.entity.getUUID());
            }
            if (entity != null) {
                entity.discard();
            }
            restoreSource(level, sourcePos, state);
            throw exception;
        }
    }

    private static TelekineticBlockEntity createEntity(ServerLevel level, BlockState state) {
        TelekineticBlockEntity entity = new TelekineticBlockEntity(TelekineticBlockEntity.TYPE.get(), level);
        CompoundTag tag = new CompoundTag();
        tag.putString("id", TelekineticBlockEntity.TYPE.getId().toString());
        tag.putUUID("UUID", UUID.randomUUID());
        tag.put("Pos", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Motion", doubleList(0.0D, 0.0D, 0.0D));
        tag.put("Rotation", floatList(0.0F, 0.0F));
        tag.put("BlockState", NbtUtils.writeBlockState(state));
        // These flags are defense in depth. The custom entity never runs
        // vanilla falling-block ticking; the manager owns drops and impacts.
        tag.putBoolean("CancelDrop", true);
        tag.putBoolean("DropItem", false);
        tag.putBoolean("HurtEntities", false);
        tag.putBoolean("NoGravity", true);
        entity.load(tag);
        if (entity.getBlockState().isAir()) {
            throw new IllegalStateException("Could not create the Quarry block visual");
        }
        return entity;
    }

    private static ListTag doubleList(double... values) {
        ListTag list = new ListTag();
        for (double value : values) {
            list.add(DoubleTag.valueOf(value));
        }
        return list;
    }

    private static ListTag floatList(float... values) {
        ListTag list = new ListTag();
        for (float value : values) {
            list.add(FloatTag.valueOf(value));
        }
        return list;
    }

    private static void configureHolding(TelekineticBlockEntity entity) {
        entity.noPhysics = true;
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setOnGround(false);
        entity.hurtMarked = true;
    }

    /** Launches the block held by this player, if a hover is active. */
    public static boolean launchHeld(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || !player.getMainHandItem().isEmpty()
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || !data.isManaActive() || data.getMagicStance() != MagicStance.MINING
                || !MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data)) {
            return false;
        }
        UUID entityId = HOVER_BY_OWNER.get(player.getUUID());
        if (entityId == null) {
            return false;
        }
        TelekineticBlock tracked = ACTIVE.get(entityId);
        if (tracked == null || tracked.phase != Phase.HOLDING || tracked.entity.isRemoved()
                || !tracked.ownerId.equals(player.getUUID()) || !ownerValid(tracked)) {
            HOVER_BY_OWNER.remove(player.getUUID(), entityId);
            if (tracked != null) {
                despawn(tracked);
            }
            return false;
        }

        HOVER_BY_OWNER.remove(player.getUUID(), entityId);
        tracked.phase = Phase.LAUNCHED;
        tracked.age = 0;
        tracked.collisionTargetId = null;
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        tracked.launchVelocity = look.scale(LAUNCH_SPEED);
        // The custom entity never runs vanilla falling-block ticking. Enable
        // collision physics for the server-owned launch movement below.
        tracked.entity.noPhysics = false;
        tracked.entity.setNoGravity(false);
        tracked.entity.setDeltaMovement(tracked.launchVelocity);
        tracked.entity.setOnGround(false);
        tracked.entity.hurtMarked = true;
        tracked.level.playSound(null, tracked.entity.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.9F, 0.75F);
        sendFlightEffects(tracked, tracked.entity.position());
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            UUID id = tracked.entity.getUUID();
            if (ACTIVE.get(id) != tracked) {
                continue;
            }
            if (!ownerValid(tracked)) {
                cancelOwned(tracked);
                continue;
            }
            ServerPlayer owner = owner(tracked);
            SkillData data = SkillCapabilities.get(owner).orElse(null);
            if (data == null || !data.isManaActive() || data.getMagicStance() != MagicStance.MINING
                    || !MiningSkills.Ability.TELEKINETIC_QUARRY.isUnlocked(data)) {
                // A stance, mana, or progression change invalidates the cast.
                // Cleanup restores the source and never creates impact loot.
                cancelOwned(tracked);
                continue;
            }
            if (tracked.entity.isRemoved() || !tracked.entity.isAlive()) {
                if (tracked.phase == Phase.LAUNCHED) {
                    impact(tracked, tracked.entity.position(), true);
                } else {
                    despawn(tracked);
                }
                continue;
            }
            if (tracked.phase == Phase.HOLDING) {
                tickHover(tracked);
            } else {
                tickLaunched(tracked);
            }
        }
    }

    private static ServerPlayer owner(TelekineticBlock tracked) {
        return tracked.level.getPlayerByUUID(tracked.ownerId) instanceof ServerPlayer player ? player : null;
    }

    private static boolean ownerValid(TelekineticBlock tracked) {
        ServerPlayer owner = owner(tracked);
        return owner != null && owner.isAlive() && !owner.isRemoved()
                && owner.level() == tracked.level && tracked.entity.level() == tracked.level;
    }

    private static void tickHover(TelekineticBlock tracked) {
        tracked.age++;
        ServerPlayer owner = owner(tracked);
        if (owner == null) {
            cancelOwned(tracked);
            return;
        }
        // Do not raycast or test collisions during HOLDING. In particular, the
        // source floor and the player's bounding box are irrelevant here.
        Vec3 desired = hoverPosition(owner);
        Vec3 current = tracked.entity.position();
        Vec3 next = current.add(desired.subtract(current).scale(0.25D));
        if (current.distanceToSqr(desired) < 1.0E-4D) {
            next = desired;
        }
        tracked.entity.noPhysics = true;
        tracked.entity.setNoGravity(true);
        tracked.entity.setPos(next.x, next.y, next.z);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.setOnGround(false);
        tracked.entity.hurtMarked = true;
        if (tracked.age % 5 == 0) {
            tracked.level.sendParticles(ParticleTypes.SOUL, next.x, next.y, next.z,
                    3, 0.18D, 0.18D, 0.18D, 0.025D);
            sendHoverEffects(tracked, next);
        }
    }

    private static void sendLiftingEffects(ServerLevel level, BlockState state, BlockPos pos) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                x, y, z, 16, 0.3D, 0.45D, 0.3D, 0.05D);
        level.sendParticles(ParticleTypes.ENCHANT, x, y + 0.25D, z,
                8, 0.25D, 0.35D, 0.25D, 0.04D);
        level.sendParticles(ParticleTypes.PORTAL, x, y + 0.35D, z,
                4, 0.2D, 0.3D, 0.2D, 0.03D);
    }

    private static void sendHoverEffects(TelekineticBlock tracked, Vec3 point) {
        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y + 0.15D, point.z, 3, 0.16D, 0.35D, 0.16D, 0.025D);
        tracked.level.sendParticles(tracked.age % 10 == 0 ? ParticleTypes.ENCHANT : ParticleTypes.PORTAL,
                point.x, point.y + 0.25D, point.z, 2, 0.15D, 0.25D, 0.15D, 0.025D);
    }

    private static void sendFlightEffects(TelekineticBlock tracked, Vec3 point) {
        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y + 0.2D, point.z, 2, 0.08D, 0.08D, 0.08D, 0.01D);
        tracked.level.sendParticles(ParticleTypes.PORTAL,
                point.x, point.y + 0.25D, point.z, 1, 0.12D, 0.12D, 0.12D, 0.02D);
    }

    private static Vec3 hoverPosition(ServerPlayer owner) {
        Vec3 look = owner.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        return owner.getEyePosition().add(look.scale(HOVER_DISTANCE));
    }

    private static void tickLaunched(TelekineticBlock tracked) {
        tracked.age++;
        if (tracked.age >= LAUNCH_TIMEOUT_TICKS) {
            // A timeout is not a collision: restore the source rather than
            // awarding loot without the requested impact event.
            despawn(tracked);
            return;
        }
        Vec3 current = tracked.entity.position();
        Vec3 velocity = tracked.launchVelocity;
        Vec3 next = current.add(velocity);
        double centerOffset = tracked.entity.getBbHeight() * 0.5D;
        Vec3 rayFrom = current.add(0.0D, centerOffset, 0.0D);
        Vec3 rayTo = next.add(0.0D, centerOffset, 0.0D);

        Collision entityCollision = findEntityCollision(tracked, current, next);
        BlockHitResult blockHit = tracked.level.clip(new ClipContext(
                rayFrom, rayTo, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, tracked.entity));
        boolean blockCollision = blockHit.getType() == HitResult.Type.BLOCK;
        if (entityCollision != null && (!blockCollision
                || current.distanceToSqr(entityCollision.point) <= current.distanceToSqr(blockHit.getLocation()))) {
            tracked.collisionTargetId = entityCollision.entity.getUUID();
            impact(tracked, entityCollision.point, true);
            return;
        }
        if (blockCollision) {
            impact(tracked, blockHit.getLocation(), true);
            return;
        }

        // Move with normal block collision physics, but never call the native
        // FallingBlockEntity.tick method (the custom entity's tick is a no-op).
        tracked.entity.noPhysics = false;
        tracked.entity.setDeltaMovement(velocity);
        tracked.entity.move(MoverType.SELF, velocity);
        tracked.entity.hurtMarked = true;
        Vec3 moved = tracked.entity.position();
        if (moved.distanceToSqr(next) > 1.0E-6D || tracked.entity.onGround()) {
            impact(tracked, moved, true);
            return;
        }
        tracked.launchVelocity = velocity.scale(0.98D).add(0.0D, -0.04D, 0.0D);
        tracked.entity.setDeltaMovement(tracked.launchVelocity);
        sendFlightEffects(tracked, moved);
    }

    private static Collision findEntityCollision(TelekineticBlock tracked, Vec3 current, Vec3 next) {
        double centerOffset = tracked.entity.getBbHeight() * 0.5D;
        Vec3 from = current.add(0.0D, centerOffset, 0.0D);
        Vec3 to = next.add(0.0D, centerOffset, 0.0D);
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
                entity -> !entity.getUUID().equals(tracked.ownerId) && entity.isAlive())) {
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

    private static void impact(TelekineticBlock tracked, Vec3 impact, boolean kinetic) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        ServerPlayer owner = owner(tracked);
        HOVER_BY_OWNER.remove(tracked.ownerId, id);
        Vec3 point = impact == null ? tracked.entity.position() : impact;
        BlockPos pos = BlockPos.containing(point);
        dropLoot(tracked, point, owner);

        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                point.x, point.y, point.z, 48, 0.65D, 0.65D, 0.65D, 0.08D);
        tracked.level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
                24, 0.55D, 0.55D, 0.55D, 0.09D);
        tracked.level.sendParticles(ParticleTypes.LARGE_SMOKE, point.x, point.y, point.z,
                12, 0.45D, 0.45D, 0.45D, 0.035D);
        tracked.level.playSound(null, pos, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.2F, 1.8F);
        tracked.level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.0F, 1.8F);
        if (owner != null) {
            SkillNetwork.sendMiningVisual(owner,
                    new MiningVisualS2CPacket(MiningVisualS2CPacket.Kind.QUARRY_IMPACT, 0.55F));
        }

        if (kinetic && owner != null) {
            damageEntities(tracked, point, owner);
        }
        tracked.entity.discard();
    }

    private static void dropLoot(TelekineticBlock tracked, Vec3 point, ServerPlayer owner) {
        // Use the normal loot table, but spawn each resulting item at the actual
        // hit point instead of Block.dropResources' block-center/random offset.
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

    private static void damageEntities(TelekineticBlock tracked, Vec3 impact, ServerPlayer owner) {
        if (tracked.collisionTargetId == null) {
            return;
        }
        Entity entity = tracked.level.getEntity(tracked.collisionTargetId);
        if (!(entity instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        CombatAbilityEvents.runWithoutProcs(owner,
                () -> target.hurt(tracked.level.damageSources().playerAttack(owner), IMPACT_DAMAGE));
        if (target.isAlive()) {
            Vec3 away = target.position().subtract(impact);
            if (away.lengthSqr() > 1.0E-6D) {
                target.setDeltaMovement(target.getDeltaMovement().add(
                        away.normalize().scale(0.45D).add(0.0D, 0.2D, 0.0D)));
                target.hurtMarked = true;
            }
        }
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void leftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof TelekineticBlockEntity entity)) {
            return;
        }
        TelekineticBlock tracked = ACTIVE.get(entity.getUUID());
        if (tracked == null || tracked.entity != entity) {
            return;
        }
        if (tracked.phase == Phase.LAUNCHED && entity.level() == tracked.level && entity.isRemoved()) {
            // This is only an external removal fallback. Normal impacts remove
            // ACTIVE first, so this event cannot produce a second loot pass.
            impact(tracked, entity.position(), true);
        } else {
            despawn(tracked);
        }
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelOwned(player);
        }
    }

    /** Restores the source on cleanup; only an actual impact creates loot. */
    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            if (tracked.ownerId.equals(player.getUUID())) {
                cancelOwned(tracked);
            }
        }
    }

    private static void cancelOwned(TelekineticBlock tracked) {
        despawn(tracked);
    }

    /** Restores unimpacted sources and discards transient entities without drops. */
    public static void cancelAll() {
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            despawn(tracked);
        }
        ACTIVE.clear();
        HOVER_BY_OWNER.clear();
    }

    private static void despawn(TelekineticBlock tracked) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.ownerId, id);
        restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        tracked.entity.discard();
    }

    private static void restoreSource(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, 3);
        }
    }

    private enum Phase {
        HOLDING,
        LAUNCHED
    }

    private static final class Collision {
        private final LivingEntity entity;
        private final Vec3 point;
        private final double distance;

        private Collision(LivingEntity entity, Vec3 point, double distance) {
            this.entity = entity;
            this.point = point;
            this.distance = distance;
        }
    }

    private static final class TelekineticBlock {
        private final UUID ownerId;
        private final TelekineticBlockEntity entity;
        private final ServerLevel level;
        private final BlockState state;
        private final BlockPos sourcePos;
        private Phase phase = Phase.HOLDING;
        private int age;
        private Vec3 launchVelocity = Vec3.ZERO;
        private UUID collisionTargetId;

        private TelekineticBlock(ServerPlayer owner, TelekineticBlockEntity entity,
                                 ServerLevel level, BlockState state, BlockPos sourcePos) {
            this.ownerId = owner.getUUID();
            this.entity = entity;
            this.level = level;
            this.state = state;
            this.sourcePos = sourcePos;
        }
    }
}
