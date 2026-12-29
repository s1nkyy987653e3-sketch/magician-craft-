package magiciancraft.characters;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.mining.TelekineticMegalithManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.AbilityMath;
import magiciancraft.skills.MagicStance;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative Earth Rupture stomp and sequential/radial Evoker Fangs. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class EarthRuptureManager {
    public static final float MANA_COST = 25.0F;
    /** Damage applied once by the marked fang's vanilla server tick. */
    public static final float FANG_DAMAGE = 8.0F;
    public static final int FANG_COUNT = 6;
    public static final int COOLDOWN_TICKS = 100;
    public static final int SEISMIC_WINDOW_TICKS = 100;
    public static final double SEISMIC_AIM_RANGE = 5.0D;
    public static final float SEISMIC_BLAST_DAMAGE = 12.0F;
    private static final int FANG_DELAY_TICKS = 3;
    private static final int SEISMIC_DIRECTIONS = 8;
    private static final int SEISMIC_RINGS = 3;

    private static final Map<UUID, Long> CAST_TIMES = new ConcurrentHashMap<>();

    private EarthRuptureManager() {
    }

    public static boolean activate(ServerPlayer player, SkillData data) {
        if (!validPlayer(player) || data == null || data.getMagicStance() != MagicStance.COMBAT
                || !data.isManaActive() || !data.isUnlocked("char_earth_rupture")
                || isOnCooldown(player) || PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (data.getCurrentMana() < MANA_COST) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        BlockPos seismicCenter = findSeismicCenter(player);
        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (!ManaManager.tryConsume(player, data, MANA_COST, false)) {
            return false;
        }

        int spawned;
        if (seismicCenter != null) {
            spawned = spawnSeismic(level, player, seismicCenter);
            if (spawned > 0) {
                emitSeismicShockwave(level, seismicCenter);
                shatterNearbyMobs(level, player, seismicCenter);
            }
        } else {
            spawned = spawnLinear(level, player);
            emitStomp(level, player);
        }
        if (spawned == 0) {
            data.setCurrentMana(before);
            data.setManaActive(wasActive);
            ManaManager.refreshModifiers(player, data);
            SkillNetwork.syncMana(player, data, true);
            return false;
        }
        CAST_TIMES.put(player.getUUID(), level.getGameTime());
        ExperienceManager.addXp(player, ExperienceCategory.MANA, MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        player.displayClientMessage(Component.translatable(seismicCenter == null
                ? "message.magiciancraft.earth_rupture_cast"
                : "message.magiciancraft.seismic_shockwave"), true);
        return true;
    }

    /** The combo requires a recent crater and an aimed point within five blocks of it. */
    private static BlockPos findSeismicCenter(ServerPlayer player) {
        BlockPos center = TelekineticMegalithManager.getRecentImpactCenter(player);
        if (center == null) {
            return null;
        }
        HitResult hit = player.pick(32.0D, 0.0F, false);
        Vec3 aim = hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation() : player.getEyePosition().add(player.getLookAngle().scale(8.0D));
        Vec3 crater = new Vec3(center.getX() + 0.5D, center.getY() + 1.0D,
                center.getZ() + 0.5D);
        return aim.distanceToSqr(crater) <= SEISMIC_AIM_RANGE * SEISMIC_AIM_RANGE
                ? center : null;
    }

    private static int spawnLinear(ServerLevel level, ServerPlayer player) {
        Vec3 forward = horizontalLook(player);
        Vec3 startPos = player.position().add(forward.scale(1.5D));
        int spawned = 0;
        for (int step = 0; step < FANG_COUNT; step++) {
            // The first fang starts 1.5 blocks ahead; the last is six blocks
            // ahead. No upward or forward impulse is applied to the caster.
            Vec3 requested = startPos.add(forward.scale(step * 0.9D));
            Vec3 pos = fangPosition(level, player, requested);
            if (spawnFang(level, player, pos, step * FANG_DELAY_TICKS)) {
                spawned++;
            }
            emitDebris(level, BlockPos.containing(pos));
        }
        return spawned;
    }

    /** Eight directions, three radii: a radial star rather than a straight line. */
    private static int spawnSeismic(ServerLevel level, ServerPlayer player, BlockPos center) {
        int spawned = 0;
        for (int ring = 0; ring < SEISMIC_RINGS; ring++) {
            double radius = 1.5D + ring * 1.5D;
            for (int direction = 0; direction < SEISMIC_DIRECTIONS; direction++) {
                double angle = direction * Math.PI * 2.0D / SEISMIC_DIRECTIONS;
                Vec3 requested = new Vec3(
                        center.getX() + 0.5D + Math.cos(angle) * radius,
                        center.getY() + 1.0D,
                        center.getZ() + 0.5D + Math.sin(angle) * radius);
                Vec3 pos = seismicFangPosition(level, center, requested);
                if (spawnFang(level, player, pos, ring * 2 + direction % 2)) {
                    spawned++;
                }
                emitDebrisParticles(level, BlockPos.containing(pos));
            }
        }
        return spawned;
    }

    private static Vec3 horizontalLook(ServerPlayer player) {
        Vec3 forward = player.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        if (forward.lengthSqr() < 1.0E-6D) {
            // Looking straight up/down has no horizontal look direction.
            double yaw = Math.toRadians(player.getYRot());
            forward = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        return forward.normalize();
    }

    private static Vec3 fangPosition(ServerLevel level, ServerPlayer player, Vec3 point) {
        BlockPos column = BlockPos.containing(point);
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                new BlockPos(column.getX(), player.getBlockY() + 4, column.getZ()));
        if (surface.getY() < player.getBlockY() - 4 || surface.getY() > player.getBlockY() + 4) {
            surface = new BlockPos(column.getX(), player.getBlockY(), column.getZ());
        }
        // Keep the requested horizontal offset instead of snapping the fang
        // back to a block centre which could put it too close to the caster.
        return new Vec3(point.x, surface.above().getY(), point.z);
    }

    private static Vec3 seismicFangPosition(ServerLevel level, BlockPos center, Vec3 point) {
        BlockPos column = BlockPos.containing(point);
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                new BlockPos(column.getX(), center.getY() + 4, column.getZ()));
        if (surface.getY() < center.getY() - 4 || surface.getY() > center.getY() + 4) {
            surface = new BlockPos(column.getX(), center.getY(), column.getZ());
        }
        return new Vec3(point.x, surface.above().getY(), point.z);
    }

    private static boolean spawnFang(ServerLevel level, ServerPlayer player,
                                     Vec3 pos, int delay) {
        // The vanilla server tick owns the warmup and the single 8-damage hit.
        EvokerFangs fangs = new RuptureFangs(level, pos.x, pos.y, pos.z,
                player.getYRot(), delay, player);
        return level.addFreshEntity(fangs);
    }

    /** Keeps vanilla's single hit while enforcing this ability's damage value. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void adjustFangDamage(LivingHurtEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (event.getSource().getDirectEntity() instanceof RuptureFangs
                || event.getSource().getEntity() instanceof RuptureFangs) {
            event.setAmount(FANG_DAMAGE);
        }
    }

    private static void shatterNearbyMobs(ServerLevel level, ServerPlayer player, BlockPos center) {
        Vec3 crater = new Vec3(center.getX() + 0.5D, center.getY() + 1.0D,
                center.getZ() + 0.5D);
        AABB area = new AABB(center).inflate(SEISMIC_AIM_RANGE);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area,
                entity -> entity.isAlive() && !entity.isRemoved()
                        && entity.position().distanceToSqr(crater)
                        <= SEISMIC_AIM_RANGE * SEISMIC_AIM_RANGE)) {
            Vec3 outward = mob.position().subtract(crater).multiply(1.0D, 0.0D, 1.0D);
            if (outward.lengthSqr() < 1.0E-6D) {
                outward = new Vec3(1.0D, 0.0D, 0.0D);
            } else {
                outward = outward.normalize();
            }
            mob.hurt(level.damageSources().magic(), SEISMIC_BLAST_DAMAGE);
            if (mob.isAlive() && !mob.isRemoved()) {
                mob.move(MoverType.SELF, outward.scale(1.5D));
                mob.setDeltaMovement(outward.x * 0.45D, 0.2D, outward.z * 0.45D);
                mob.hurtMarked = true;
            }
        }
    }

    private static void emitSeismicShockwave(ServerLevel level, BlockPos center) {
        double x = center.getX() + 0.5D;
        double y = center.getY() + 0.15D;
        double z = center.getZ() + 0.5D;
        for (int ring = 0; ring < 4; ring++) {
            double radius = 0.8D + ring * 1.35D;
            for (int i = 0; i < 24; i++) {
                double angle = i * Math.PI / 12.0D;
                if (i % 3 == 0) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                            Blocks.STONE.defaultBlockState()),
                            x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius,
                            2, 0.18D, 0.12D, 0.18D, 0.06D);
                } else {
                    level.sendParticles(ParticleTypes.CRIT,
                            x + Math.cos(angle) * radius, y + 0.1D,
                            z + Math.sin(angle) * radius,
                            2, 0.15D, 0.12D, 0.15D, 0.04D);
                }
            }
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.2D, z,
                40, 3.5D, 0.5D, 3.5D, 0.05D);
        level.sendParticles(ParticleTypes.CLOUD, x, y + 0.3D, z,
                24, 3.0D, 0.4D, 3.0D, 0.035D);
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.5F, 0.55F);
        level.playSound(null, center, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 1.3F, 0.65F);
    }

    private static void emitStomp(ServerLevel level, ServerPlayer player) {
        BlockPos pos = player.blockPosition();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.STONE.defaultBlockState()), pos.getX() + 0.5D, pos.getY() + 0.1D,
                pos.getZ() + 0.5D, 24, 0.8D, 0.25D, 0.8D, 0.08D);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.DIRT.defaultBlockState()), pos.getX() + 0.5D, pos.getY() + 0.1D,
                pos.getZ() + 0.5D, 18, 0.7D, 0.2D, 0.7D, 0.06D);
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 1.1F, 0.65F);
    }

    private static void emitDebris(ServerLevel level, BlockPos pos) {
        emitDebrisParticles(level, pos);
        level.playSound(null, pos, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 0.8F, 0.75F);
    }

    private static void emitDebrisParticles(ServerLevel level, BlockPos pos) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.STONE.defaultBlockState()), pos.getX() + 0.5D, pos.getY() + 0.2D,
                pos.getZ() + 0.5D, 10, 0.35D, 0.35D, 0.35D, 0.05D);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.DIRT.defaultBlockState()), pos.getX() + 0.5D, pos.getY() + 0.2D,
                pos.getZ() + 0.5D, 6, 0.3D, 0.25D, 0.3D, 0.04D);
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return getCooldownRemainingTicks(player) > 0;
    }

    public static int getCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long activated = CAST_TIMES.get(player.getUUID());
        return activated == null ? 0 : AbilityMath.remainingCooldown(
                activated, player.level().getGameTime(), COOLDOWN_TICKS);
    }

    public static int getCooldownRemainingSeconds(ServerPlayer player) {
        return (getCooldownRemainingTicks(player) + 19) / 20;
    }

    private static boolean validPlayer(ServerPlayer player) {
        return player != null && player.level() instanceof ServerLevel
                && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        CAST_TIMES.clear();
    }

    /** Marker keeps the damage adjustment scoped to Earth Rupture fangs. */
    private static final class RuptureFangs extends EvokerFangs {
        private RuptureFangs(ServerLevel level, double x, double y, double z,
                             float yaw, int warmup, ServerPlayer owner) {
            super(level, x, y, z, yaw, warmup, owner);
        }
    }
}
