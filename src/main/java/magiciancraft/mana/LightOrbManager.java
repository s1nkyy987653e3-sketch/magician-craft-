package magiciancraft.mana;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.entity.LightWispEntity;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.AbilityMath;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-owned Light Wisp summons, capacity, light blocks, and despawn lifetime. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class LightOrbManager {
    public static final float MANA_COST = 10.0F;
    public static final int MAX_ACTIVE_PER_PLAYER = 5;
    public static final int WISP_LIFETIME_TICKS = 12_000; // ten minutes at 20 TPS
    public static final int LIGHT_LEVEL = 15;
    public static final int COOLDOWN_TICKS = 40;

    private static final Map<UUID, LightWispState> BY_ENTITY = new ConcurrentHashMap<>();
    private static final Map<UUID, Set<UUID>> OWNER_WISPS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CAST = new ConcurrentHashMap<>();

    private LightOrbManager() {
    }

    public static int getTier(SkillData data) {
        return data == null ? 0 : AbilityMath.clampTier(data.getSkillLevel("mana_light_orb"), 3);
    }

    public static int getOrbCount(int tier) {
        return AbilityMath.lightOrbCount(tier);
    }

    public static int getActiveCount(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Set<UUID> entities = OWNER_WISPS.get(player.getUUID());
        return entities == null ? 0 : entities.size();
    }

    public static boolean activate(ServerPlayer player, SkillData data) {
        if (!validPlayer(player) || data == null || !data.isManaActive()
                || getTier(data) <= 0 || isOnCooldown(player)
                || PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        int existing = getActiveCount(player);
        int available = MAX_ACTIVE_PER_PLAYER - existing;
        if (available <= 0) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.light_orb_capacity"), true);
            return false;
        }
        int count = Math.min(getOrbCount(getTier(data)), available);
        if (data.getCurrentMana() < MANA_COST) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (!ManaManager.tryConsume(player, data, MANA_COST, false)) {
            return false;
        }

        BlockHitResult attachment = findAttachment(player);
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        Vec3 anchor = attachment == null
                ? player.getEyePosition().add(look.scale(1.5D))
                : attachment.getLocation().add(direction(attachment.getDirection()).scale(0.15D));
        Vec3 tangent = Math.abs(look.y) > 0.9D
                ? new Vec3(1.0D, 0.0D, 0.0D) : look.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        Vec3 bitangent = look.cross(tangent).normalize();
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            double angle = i * Math.PI * 2.0D / Math.max(1, count);
            Vec3 desired = anchor.add(tangent.scale(Math.cos(angle) * 0.35D))
                    .add(bitangent.scale(Math.sin(angle) * 0.35D));
            BlockPos preferred = attachment == null
                    ? BlockPos.containing(desired)
                    : attachment.getBlockPos().relative(attachment.getDirection());
            BlockPos air = findAirNear(level, preferred, 2);
            if (air != null && spawnWisp(player, level, air, data)) {
                spawned++;
            }
        }
        if (spawned == 0) {
            data.setCurrentMana(before);
            data.setManaActive(wasActive);
            ManaManager.refreshModifiers(player, data);
            SkillNetwork.syncMana(player, data, true);
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_no_target"), true);
            return false;
        }
        LAST_CAST.put(player.getUUID(), level.getGameTime());
        ExperienceManager.addXp(player, ExperienceCategory.MANA, MANA_COST);
        SkillNetwork.syncMana(player, data, true);
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.light_orb_summoned", spawned), true);
        return true;
    }

    private static BlockHitResult findAttachment(ServerPlayer player) {
        HitResult hit = player.pick(6.0D, 0.0F, false);
        return hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                ? blockHit : null;
    }

    private static Vec3 direction(Direction direction) {
        return new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    private static BlockPos findAirNear(ServerLevel level, BlockPos preferred, int radius) {
        if (isAir(level, preferred)) {
            return preferred.immutable();
        }
        for (int r = 1; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) != r) {
                            continue;
                        }
                        BlockPos candidate = preferred.offset(dx, dy, dz);
                        if (isAir(level, candidate)) {
                            return candidate.immutable();
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean isAir(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() && state.getFluidState().isEmpty() && level.getBlockEntity(pos) == null;
    }

    private static boolean spawnWisp(ServerPlayer player, ServerLevel level, BlockPos lightPos,
                                     SkillData data) {
        if (!isAir(level, lightPos)) {
            return false;
        }
        BlockState light = Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL,
                LIGHT_LEVEL);
        if (!level.setBlock(lightPos, light, 3)) {
            return false;
        }
        LightWispEntity entity = new LightWispEntity(MagicianEffectEntities.LIGHT_WISP.get(), level);
        entity.setPos(lightPos.getX() + 0.5D, lightPos.getY() + 0.5D, lightPos.getZ() + 0.5D);
        entity.noPhysics = true;
        entity.setNoGravity(true);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        if (!level.addFreshEntity(entity)) {
            level.removeBlock(lightPos, false);
            return false;
        }
        LightWispState state = new LightWispState(player.getUUID(), level, entity, lightPos);
        BY_ENTITY.put(entity.getUUID(), state);
        OWNER_WISPS.computeIfAbsent(player.getUUID(), ignored -> ConcurrentHashMap.newKeySet())
                .add(entity.getUUID());
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (LightWispState state : List.copyOf(BY_ENTITY.values())) {
            if (BY_ENTITY.get(state.entity.getUUID()) != state) {
                continue;
            }
            if (state.entity.isRemoved()) {
                cleanup(state, false);
                continue;
            }
            state.age++;
            if (state.age >= WISP_LIFETIME_TICKS) {
                cleanup(state, true);
            }
        }
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LightWispEntity entity) {
            LightWispState state = BY_ENTITY.get(entity.getUUID());
            if (state != null) {
                cleanup(state, false);
            }
        }
    }

    private static void cleanup(LightWispState state, boolean discard) {
        UUID entityId = state.entity.getUUID();
        if (!BY_ENTITY.remove(entityId, state)) {
            return;
        }
        Set<UUID> ownerEntities = OWNER_WISPS.get(state.ownerId);
        if (ownerEntities != null) {
            ownerEntities.remove(entityId);
            if (ownerEntities.isEmpty()) {
                OWNER_WISPS.remove(state.ownerId, ownerEntities);
            }
        }
        if (discard && !state.entity.isRemoved()) {
            state.entity.discard();
        }
        removeLight(state);
    }

    private static void removeLight(LightWispState state) {
        BlockState current = state.level.getBlockState(state.lightPos);
        if (current.is(Blocks.LIGHT) && current.hasProperty(BlockStateProperties.LEVEL)
                && current.getValue(BlockStateProperties.LEVEL) == LIGHT_LEVEL) {
            state.level.removeBlock(state.lightPos, false);
        }
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return getCooldownRemainingTicks(player) > 0;
    }

    public static int getCooldownRemainingTicks(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        Long activated = LAST_CAST.get(player.getUUID());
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
        for (LightWispState state : List.copyOf(BY_ENTITY.values())) {
            cleanup(state, true);
        }
        BY_ENTITY.clear();
        OWNER_WISPS.clear();
        LAST_CAST.clear();
    }

    private static final class LightWispState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final LightWispEntity entity;
        private final BlockPos lightPos;
        private int age;

        private LightWispState(UUID ownerId, ServerLevel level, LightWispEntity entity,
                               BlockPos lightPos) {
            this.ownerId = ownerId;
            this.level = level;
            this.entity = entity;
            this.lightPos = lightPos.immutable();
        }
    }
}
