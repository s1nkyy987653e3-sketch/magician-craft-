package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.network.MiningVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Two-stage, server-authoritative Telekinetic Quarry hover/launch mechanics. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class TelekineticQuarryManager {
    private static final double TARGET_RANGE = 8.0D;
    private static final double HOVER_DISTANCE = 2.0D;
    private static final double HOVER_HEIGHT = 1.5D;
    private static final double LAUNCH_SPEED = 1.8D;
    private static final int HOVER_DURATION_TICKS = 100;
    private static final int LAUNCH_TIMEOUT_TICKS = 100;
    private static final float IMPACT_DAMAGE = 10.0F;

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
        return MiningBreak.canAbilityBreak(player, pos, state) ? pos : null;
    }

    /** Extracts the aimed block and starts its five-second hover phase. */
    public static boolean extract(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        BlockPos sourcePos = findTarget(player);
        if (sourcePos == null) {
            return false;
        }
        BlockState state = level.getBlockState(sourcePos);
        if (!MiningBreak.breakBlock(player, sourcePos, false)) {
            return false;
        }

        FallingBlockEntity entity = null;
        try {
            entity = FallingBlockEntity.fall(level, sourcePos, state);
            if (entity == null || entity.isRemoved()) {
                restoreSource(level, sourcePos, state);
                return false;
            }
            configureEntity(entity);
            TelekineticBlock tracked = new TelekineticBlock(player, entity, level, state, sourcePos);
            Vec3 hover = hoverPosition(tracked);
            entity.setPos(hover.x, hover.y, hover.z);
            entity.setOnGround(false);
            entity.setNoGravity(true);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hurtMarked = true;
            ACTIVE.put(entity.getUUID(), tracked);
            HOVER_BY_OWNER.put(player.getUUID(), entity.getUUID());
            level.sendParticles(ParticleTypes.SOUL, hover.x, hover.y, hover.z,
                    16, 0.3D, 0.3D, 0.3D, 0.04D);
            level.playSound(null, sourcePos, SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 0.8F, 1.25F);
            return true;
        } catch (RuntimeException exception) {
            if (entity != null) {
                entity.discard();
            }
            restoreSource(level, sourcePos, state);
            throw exception;
        }
    }

    /** Launches the block held by this player, if a hover is active. */
    public static boolean launchHeld(ServerPlayer player) {
        if (player == null || PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            return false;
        }
        UUID entityId = HOVER_BY_OWNER.get(player.getUUID());
        if (entityId == null) {
            return false;
        }
        TelekineticBlock tracked = ACTIVE.get(entityId);
        if (tracked == null || tracked.phase != Phase.HOVER || tracked.entity.isRemoved()
                || !tracked.owner.getUUID().equals(player.getUUID())) {
            HOVER_BY_OWNER.remove(player.getUUID(), entityId);
            if (tracked != null) {
                despawn(tracked);
            }
            return false;
        }

        HOVER_BY_OWNER.remove(player.getUUID(), entityId);
        tracked.phase = Phase.LAUNCH;
        tracked.age = 0;
        tracked.lastPosition = tracked.entity.position();
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        tracked.entity.setOnGround(false);
        tracked.entity.setNoGravity(false);
        tracked.entity.setDeltaMovement(look.scale(LAUNCH_SPEED).add(0.0D, 0.12D, 0.0D));
        tracked.entity.hurtMarked = true;
        tracked.level.playSound(null, tracked.entity.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.9F, 0.75F);
        return true;
    }

    private static void configureEntity(FallingBlockEntity entity) {
        // Vanilla landing logic must never create a second drop or damage pass.
        CompoundTag flags = new CompoundTag();
        entity.saveWithoutId(flags);
        flags.putBoolean("CancelDrop", true);
        flags.putBoolean("HurtEntities", false);
        flags.putBoolean("DropItem", false);
        flags.putBoolean("NoGravity", true);
        entity.load(flags);
        entity.dropItem = false;
        entity.setOnGround(false);
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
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
            if (tracked.entity.isRemoved() || !tracked.entity.isAlive()) {
                if (tracked.phase == Phase.LAUNCH) {
                    impact(tracked, true);
                } else {
                    despawn(tracked);
                }
                continue;
            }
            if (tracked.phase == Phase.HOVER) {
                tickHover(tracked);
            } else {
                tickLaunched(tracked);
            }
        }
    }

    private static boolean ownerValid(TelekineticBlock tracked) {
        return tracked.owner.isAlive() && !tracked.owner.isRemoved()
                && tracked.owner.level() == tracked.level && tracked.entity.level() == tracked.level;
    }

    private static void tickHover(TelekineticBlock tracked) {
        tracked.age++;
        if (tracked.age >= HOVER_DURATION_TICKS) {
            // Expiration still resolves the single loot drop for the extracted block.
            impact(tracked, false);
            return;
        }
        Vec3 current = tracked.entity.position();
        Vec3 desired = hoverPosition(tracked);
        double blend = 0.18D;
        double x = current.x + (desired.x - current.x) * blend;
        double y = current.y + (desired.y - current.y) * blend;
        double z = current.z + (desired.z - current.z) * blend;
        tracked.entity.setPos(x, y, z);
        tracked.entity.setOnGround(false);
        tracked.entity.setDeltaMovement(Vec3.ZERO);
        tracked.entity.hurtMarked = true;
        if (tracked.age % 5 == 0) {
            tracked.level.sendParticles(ParticleTypes.SOUL, x, y, z,
                    3, 0.18D, 0.18D, 0.18D, 0.025D);
        }
    }

    private static Vec3 hoverPosition(TelekineticBlock tracked) {
        Vec3 sourceHover = Vec3.atCenterOf(tracked.sourcePos).add(0.0D, HOVER_HEIGHT, 0.0D);
        Vec3 look = tracked.owner.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        Vec3 inFront = tracked.owner.getEyePosition().add(look.scale(HOVER_DISTANCE));
        // Keep the hover at the elevated source height while it follows the
        // horizontal line of sight of the player.
        Vec3 desired = new Vec3(inFront.x, sourceHover.y, inFront.z);
        if (hoverSpaceFree(tracked.level, desired)) {
            return desired;
        }
        if (hoverSpaceFree(tracked.level, sourceHover)) {
            return sourceHover;
        }
        for (int height = 2; height <= 4; height++) {
            Vec3 candidate = Vec3.atCenterOf(tracked.sourcePos).add(0.0D, height, 0.0D);
            if (hoverSpaceFree(tracked.level, candidate)) {
                return candidate;
            }
        }
        return sourceHover;
    }

    private static boolean hoverSpaceFree(ServerLevel level, Vec3 position) {
        BlockPos pos = BlockPos.containing(position);
        return level.getBlockState(pos.below()).isAir()
                && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir();
    }

    private static void tickLaunched(TelekineticBlock tracked) {
        tracked.age++;
        Vec3 current = tracked.entity.position();
        LivingEntity collision = findCollision(tracked);
        if (collision != null) {
            tracked.collisionTarget = collision;
            impact(tracked, true);
            return;
        }
        boolean stalled = tracked.age > 1
                && current.distanceToSqr(tracked.lastPosition) < 1.0E-4D
                && tracked.entity.getDeltaMovement().lengthSqr() > 0.01D;
        if (tracked.entity.onGround() || stalled || tracked.age >= LAUNCH_TIMEOUT_TICKS) {
            impact(tracked, true);
            return;
        }
        tracked.lastPosition = current;
    }

    private static LivingEntity findCollision(TelekineticBlock tracked) {
        Vec3 current = tracked.entity.position();
        double reach = 0.35D;
        if (tracked.lastPosition != null) {
            Vec3 delta = current.subtract(tracked.lastPosition);
            // Inflate along the swept tick distance so a fast shot cannot pass
            // through a mob between two server ticks.
            reach += Math.max(Math.abs(delta.x), Math.max(Math.abs(delta.y), Math.abs(delta.z)));
        }
        return tracked.level.getEntitiesOfClass(LivingEntity.class,
                tracked.entity.getBoundingBox().inflate(reach),
                entity -> entity != tracked.owner && entity.isAlive()).stream().findFirst().orElse(null);
    }

    private static void impact(TelekineticBlock tracked, boolean kinetic) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.owner.getUUID(), id);
        Vec3 impact = tracked.entity.position();
        BlockPos pos = BlockPos.containing(impact);
        dropLoot(tracked, pos);

        tracked.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tracked.state),
                impact.x, impact.y, impact.z, 36, 0.65D, 0.65D, 0.65D, 0.08D);
        tracked.level.sendParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z,
                24, 0.55D, 0.55D, 0.55D, 0.09D);
        tracked.level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, impact.y, impact.z,
                12, 0.45D, 0.45D, 0.45D, 0.035D);
        tracked.level.playSound(null, pos, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.2F, 1.8F);
        tracked.level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.0F, 1.8F);
        SkillNetwork.sendMiningVisual(tracked.owner,
                new MiningVisualS2CPacket(MiningVisualS2CPacket.Kind.QUARRY_IMPACT, 0.55F));

        if (kinetic) {
            damageEntities(tracked, impact);
        }
        tracked.entity.discard();
    }

    private static void dropLoot(TelekineticBlock tracked, BlockPos pos) {
        // The source was removed without drops. This is its only loot/XP pass.
        Block.dropResources(tracked.state, tracked.level, pos, null,
                tracked.owner, ItemStack.EMPTY);
    }

    private static void damageEntities(TelekineticBlock tracked, Vec3 impact) {
        List<LivingEntity> targets = tracked.collisionTarget != null
                ? List.of(tracked.collisionTarget)
                : List.copyOf(tracked.level.getEntitiesOfClass(LivingEntity.class,
                        tracked.entity.getBoundingBox().inflate(1.0D),
                        entity -> entity != tracked.owner && entity.isAlive()));
        for (LivingEntity target : targets) {
            if (!target.isAlive()) {
                continue;
            }
            CombatAbilityEvents.runWithoutProcs(tracked.owner,
                    () -> target.hurt(tracked.level.damageSources().playerAttack(tracked.owner),
                            IMPACT_DAMAGE));
            if (target.isAlive()) {
                Vec3 away = target.position().subtract(impact);
                if (away.lengthSqr() > 1.0E-6D) {
                    target.setDeltaMovement(target.getDeltaMovement().add(
                            away.normalize().scale(0.45D).add(0.0D, 0.2D, 0.0D)));
                    target.hurtMarked = true;
                }
            }
        }
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void leftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void attackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && launchHeld(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof FallingBlockEntity entity)) {
            return;
        }
        TelekineticBlock tracked = ACTIVE.get(entity.getUUID());
        if (tracked == null || tracked.entity != entity) {
            return;
        }
        if (tracked.phase == Phase.LAUNCH && entity.level() == tracked.level
                && (entity.onGround() || entity.getDeltaMovement().lengthSqr() < 0.05D)) {
            impact(tracked, true);
        } else {
            // Chunk unload, dimension change, and mod removal are not impacts.
            despawn(tracked);
        }
    }

    /** Restores a hovered source or resolves a launched block on owner cleanup. */
    public static void cancelOwned(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            if (tracked.owner.getUUID().equals(player.getUUID())) {
                cancelOwned(tracked);
            }
        }
    }

    private static void cancelOwned(TelekineticBlock tracked) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.owner.getUUID(), id);
        if (tracked.phase == Phase.HOVER) {
            restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        } else if (!tracked.entity.isRemoved() && tracked.entity.level() == tracked.level) {
            dropLoot(tracked, BlockPos.containing(tracked.entity.position()));
        }
        tracked.entity.discard();
    }

    /** Server shutdown discards transient entities without creating new drops. */
    public static void cancelAll() {
        for (TelekineticBlock tracked : List.copyOf(ACTIVE.values())) {
            ACTIVE.remove(tracked.entity.getUUID(), tracked);
            tracked.entity.discard();
        }
        ACTIVE.clear();
        HOVER_BY_OWNER.clear();
    }

    private static void despawn(TelekineticBlock tracked) {
        UUID id = tracked.entity.getUUID();
        if (!ACTIVE.remove(id, tracked)) {
            return;
        }
        HOVER_BY_OWNER.remove(tracked.owner.getUUID(), id);
        if (tracked.phase == Phase.HOVER) {
            restoreSource(tracked.level, tracked.sourcePos, tracked.state);
        }
        // A launched non-impact despawn deliberately creates no loot.
    }

    private static void restoreSource(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, state, 3);
        }
    }

    private enum Phase {
        HOVER,
        LAUNCH
    }

    private static final class TelekineticBlock {
        private final ServerPlayer owner;
        private final FallingBlockEntity entity;
        private final ServerLevel level;
        private final BlockState state;
        private final BlockPos sourcePos;
        private Phase phase = Phase.HOVER;
        private int age;
        private Vec3 lastPosition;
        private LivingEntity collisionTarget;

        private TelekineticBlock(ServerPlayer owner, FallingBlockEntity entity,
                                 ServerLevel level, BlockState state, BlockPos sourcePos) {
            this.owner = owner;
            this.entity = entity;
            this.level = level;
            this.state = state;
            this.sourcePos = sourcePos;
            this.lastPosition = entity.position();
        }
    }
}
