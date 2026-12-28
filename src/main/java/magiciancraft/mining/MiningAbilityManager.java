package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative active mining abilities and their transient entity state. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class MiningAbilityManager {
    private static final double TELEKINETIC_RANGE = 8.0D;
    private static final int RAPID_FIST_DURATION_TICKS = 40;
    private static final int RAPID_FIST_PULSE_INTERVAL = 4;
    private static final int RAPID_FIST_LAYERS = 10;
    private static final float TELEKINETIC_IMPACT_DAMAGE = 8.0F;

    private static final ConcurrentHashMap<UUID, RapidFistState> RAPID_FISTS =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, TelekineticShot> TELEKINETIC_SHOTS =
            new ConcurrentHashMap<>();

    private MiningAbilityManager() {
    }

    /** Cycles only through unlocked abilities; the server remains the source of truth. */
    public static boolean cycle(ServerPlayer player, SkillData data) {
        if (player == null || data == null) {
            return false;
        }
        List<MiningSkills.Ability> unlocked = unlockedAbilities(data);
        if (unlocked.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_ability_locked"), true);
            return false;
        }
        int current = data.getMiningAbilitySelection();
        int next = 0;
        for (int i = 0; i < unlocked.size(); i++) {
            if (unlocked.get(i).ordinal() == current) {
                next = (i + 1) % unlocked.size();
                break;
            }
        }
        MiningSkills.Ability selected = unlocked.get(next);
        data.setMiningAbilitySelection(selected.ordinal());
        SkillNetwork.sync(player, data);
        player.displayClientMessage(Component.translatable(
                "message.magiciancraft.mining_ability_selected",
                Component.translatable("skill.magiciancraft." + selected.getNodeId() + ".title")), true);
        return true;
    }

    /** Activates the saved selection after validating unlock, mode, mana, and target. */
    public static boolean activateSelected(ServerPlayer player, SkillData data) {
        return activate(player, data, data == null ? null
                : MiningSkills.Ability.bySelection(data.getMiningAbilitySelection()));
    }

    /** Explicit Titan Slam request used by the initial V binding. */
    public static boolean activateTitanSlam(ServerPlayer player, SkillData data) {
        return activate(player, data, MiningSkills.Ability.TITAN_SLAM);
    }

    private static boolean activate(ServerPlayer player, SkillData data, MiningSkills.Ability ability) {
        if (player == null || data == null || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (ability == null || !data.isUnlocked(ability.getNodeId())) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_ability_locked"), true);
            return false;
        }
        if (!data.isManaActive() || data.getCurrentMana() < ability.getManaCost()) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        if (ability == MiningSkills.Ability.RAPID_FISTS
                && data.getCurrentMana() <= ability.getManaCost()) {
            // Spending the last mana would immediately switch Mana Mode off and
            // cancel the two-second drill before its first server tick.
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        if (!hasValidTarget(player, ability)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_no_target"), true);
            return false;
        }

        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        // No XP is awarded until the cast succeeds. A failed/protected cast is
        // refunded exactly, including restoration of Mana Mode if it was emptied.
        if (!ManaManager.tryConsume(player, data, ability.getManaCost(), false)) {
            return false;
        }
        boolean success;
        try {
            success = switch (ability) {
                case TITAN_SLAM -> breakTitanSlam(player);
                case TELEKINETIC_QUARRY -> launchTelekineticBlock(player);
                case RAPID_FISTS -> startRapidFists(player);
            };
        } catch (RuntimeException exception) {
            success = false;
            // Do not leave a half-spent ability behind if a modded block or
            // entity implementation rejects the operation.
            restoreMana(player, data, before, wasActive);
            throw exception;
        }
        if (!success) {
            restoreMana(player, data, before, wasActive);
            return false;
        }
        ExperienceManager.addXp(player, ExperienceCategory.MANA, ability.getManaCost());
        SkillNetwork.syncMana(player, data, true);
        return true;
    }

    private static void restoreMana(ServerPlayer player, SkillData data, float before, boolean wasActive) {
        data.setCurrentMana(before);
        data.setManaActive(wasActive);
        SkillNetwork.syncMana(player, data, true);
    }

    private static List<MiningSkills.Ability> unlockedAbilities(SkillData data) {
        List<MiningSkills.Ability> result = new ArrayList<>();
        for (MiningSkills.Ability ability : MiningSkills.Ability.values()) {
            if (data.isUnlocked(ability.getNodeId())) {
                result.add(ability);
            }
        }
        return result;
    }

    private static boolean hasValidTarget(ServerPlayer player, MiningSkills.Ability ability) {
        return switch (ability) {
            case TITAN_SLAM -> titanPositions(player).stream().anyMatch(pos ->
                    MiningBreak.canAbilityBreak(player, pos, player.level().getBlockState(pos)));
            case TELEKINETIC_QUARRY -> findTelekineticTarget(player) != null;
            case RAPID_FISTS -> hasRapidFistTarget(player);
        };
    }

    /** Breaks the 3x3 cross-section at depths one and two below the player. */
    private static boolean breakTitanSlam(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        int broken = 0;
        for (BlockPos pos : titanPositions(player)) {
            BlockState state = level.getBlockState(pos);
            if (MiningBreak.breakBlock(player, pos, true)) {
                broken++;
                emitBlockBreakParticles(level, pos, state, 3);
            }
        }
        if (broken == 0) {
            return false;
        }
        BlockPos center = player.blockPosition().below();
        level.sendParticles(ParticleTypes.CRIT, center.getX() + 0.5D, center.getY() + 0.2D,
                center.getZ() + 0.5D, 24, 1.2D, 0.25D, 1.2D, 0.08D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.getX() + 0.5D, center.getY() + 0.2D,
                center.getZ() + 0.5D, 10, 1.0D, 0.2D, 1.0D, 0.03D);
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.25F, 0.62F);
        return true;
    }

    private static List<BlockPos> titanPositions(ServerPlayer player) {
        Set<BlockPos> positions = new LinkedHashSet<>();
        BlockPos feet = player.blockPosition();
        for (int depth = 1; depth <= 2; depth++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    positions.add(feet.offset(x, -depth, z));
                }
            }
        }
        return List.copyOf(positions);
    }

    private static BlockPos findTelekineticTarget(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return null;
        }
        HitResult hit = player.pick(TELEKINETIC_RANGE, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        return MiningBreak.canAbilityBreak(player, pos, state) ? pos : null;
    }

    /** Removes the source without drops, then launches a tracked falling block. */
    private static boolean launchTelekineticBlock(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        BlockPos pos = findTelekineticTarget(player);
        if (pos == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!MiningBreak.breakBlock(player, pos, false)) {
            return false;
        }

        Vec3 spawn = Vec3.atCenterOf(pos).add(0.0D, 0.35D, 0.0D);
        FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
        if (falling == null || falling.isRemoved()) {
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, state, 3);
            }
            return false;
        }
        // Stable NBT keys configure the private vanilla flags without
        // reflection, which would break after production reobfuscation.
        CompoundTag flags = new CompoundTag();
        falling.saveWithoutId(flags);
        flags.putBoolean("CancelDrop", true);
        flags.putBoolean("HurtEntities", false);
        flags.putBoolean("DropItem", false);
        falling.load(flags);
        falling.dropItem = false;
        falling.setPos(spawn.x, spawn.y, spawn.z);
        falling.setNoGravity(false);
        // Vanilla landing logic must not create a second drop or damage pass;
        // the tracked impact handler below owns both.
        Vec3 direction = telekineticLaunchDirection(player, spawn);
        falling.setDeltaMovement(direction.scale(0.85D).add(0.0D, 0.18D, 0.0D));
        TELEKINETIC_SHOTS.put(falling.getUUID(), new TelekineticShot(player, falling, level, state));
        level.sendParticles(ParticleTypes.SOUL, spawn.x, spawn.y, spawn.z,
                12, 0.25D, 0.25D, 0.25D, 0.04D);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 1.25F);
        return true;
    }

    private static Vec3 telekineticLaunchDirection(ServerPlayer player, Vec3 spawn) {
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            look = look.normalize();
        }
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(TELEKINETIC_RANGE).expandTowards(look.scale(TELEKINETIC_RANGE)),
                candidate -> candidate != player && candidate.isAlive())) {
            Vec3 toTarget = entity.getEyePosition().subtract(spawn);
            double along = toTarget.dot(look);
            if (along <= 0.0D || along > TELEKINETIC_RANGE) {
                continue;
            }
            double perpendicular = toTarget.subtract(look.scale(along)).length();
            if (perpendicular <= 1.5D && along < bestDistance) {
                best = entity;
                bestDistance = along;
            }
        }
        if (best != null) {
            Vec3 toward = best.getEyePosition().subtract(spawn);
            if (toward.lengthSqr() > 1.0E-6D) {
                return toward.normalize();
            }
        }
        return look;
    }

    private static boolean startRapidFists(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || RAPID_FISTS.containsKey(player.getUUID())) {
            return false;
        }
        RapidFistState state = new RapidFistState(player, level);
        RAPID_FISTS.put(player.getUUID(), state);
        try {
            drillRapidFistLayer(state, 0);
            return true;
        } catch (RuntimeException exception) {
            RAPID_FISTS.remove(player.getUUID(), state);
            throw exception;
        }
    }

    private static boolean hasRapidFistTarget(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        for (int layer = 0; layer < RAPID_FIST_LAYERS; layer++) {
            for (BlockPos pos : tunnelPositions(player, layer)) {
                if (!pos.equals(player.blockPosition())
                        && MiningBreak.canAbilityBreak(player, pos, level.getBlockState(pos))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void drillRapidFistLayer(RapidFistState state, int layer) {
        ServerPlayer player = state.owner;
        ServerLevel level = state.level;
        int broken = 0;
        for (BlockPos pos : tunnelPositions(player, layer)) {
            if (pos.equals(player.blockPosition())) {
                continue;
            }
            BlockState blockState = level.getBlockState(pos);
            if (MiningBreak.breakBlock(player, pos, true)) {
                broken++;
                if (broken <= 4) {
                    emitBlockBreakParticles(level, pos, blockState, 2);
                }
            }
        }
        Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(1.0D + layer));
        level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
                5, 0.35D, 0.35D, 0.35D, 0.04D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y, center.z,
                3, 0.25D, 0.25D, 0.25D, 0.02D);
        if (broken > 0) {
            level.playSound(null, BlockPos.containing(center), SoundEvents.STONE_BREAK,
                    SoundSource.BLOCKS, 0.9F, 0.7F);
        }
    }

    /** Returns a deduplicated 3x3 cross-section perpendicular to the look vector. */
    private static List<BlockPos> tunnelPositions(ServerPlayer player, int layer) {
        Vec3 forward = player.getLookAngle();
        if (forward.lengthSqr() < 1.0E-6D) {
            forward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            forward = forward.normalize();
        }
        Vec3 reference = Math.abs(forward.y) > 0.95D
                ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(reference);
        if (right.lengthSqr() < 1.0E-6D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        Vec3 up = right.cross(forward).normalize();
        Vec3 center = player.getEyePosition().add(forward.scale(1.0D + layer));
        Set<BlockPos> positions = new LinkedHashSet<>();
        for (int horizontal = -1; horizontal <= 1; horizontal++) {
            for (int vertical = -1; vertical <= 1; vertical++) {
                Vec3 point = center.add(right.scale(horizontal)).add(up.scale(vertical));
                positions.add(BlockPos.containing(point));
            }
        }
        return List.copyOf(positions);
    }

    private static void emitBlockBreakParticles(ServerLevel level, BlockPos pos, BlockState state, int count) {
        if (state == null || state.isAir()) {
            return;
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                count, 0.3D, 0.3D, 0.3D, 0.04D);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (RapidFistState state : List.copyOf(RAPID_FISTS.values())) {
            tickRapidFists(state);
        }
        for (TelekineticShot shot : List.copyOf(TELEKINETIC_SHOTS.values())) {
            tickTelekineticShot(shot);
        }
    }

    private static void tickRapidFists(RapidFistState state) {
        UUID id = state.owner.getUUID();
        if (RAPID_FISTS.get(id) != state) {
            return;
        }
        SkillData data = SkillCapabilities.get(state.owner).orElse(null);
        if (!state.owner.isAlive() || state.owner.isRemoved() || state.owner.level() != state.level
                || data == null || !data.isManaActive()) {
            RAPID_FISTS.remove(id, state);
            return;
        }
        state.remainingTicks--;
        if (state.remainingTicks <= 0) {
            RAPID_FISTS.remove(id, state);
            return;
        }
        state.swingParity ^= 1;
        state.owner.swing(state.swingParity == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        state.ticksUntilPulse--;
        if (state.ticksUntilPulse <= 0 && state.layer < RAPID_FIST_LAYERS) {
            drillRapidFistLayer(state, state.layer);
            state.layer++;
            state.ticksUntilPulse = RAPID_FIST_PULSE_INTERVAL;
        }
    }

    private static void tickTelekineticShot(TelekineticShot shot) {
        UUID id = shot.entity.getUUID();
        if (TELEKINETIC_SHOTS.get(id) != shot || shot.impacted) {
            return;
        }
        if (shot.entity.level() != shot.level) {
            TELEKINETIC_SHOTS.remove(id, shot);
            shot.entity.discard();
            return;
        }
        shot.age++;
        if (shot.entity.isRemoved() || !shot.entity.isAlive() || shot.entity.onGround()
                || shot.age > 200) {
            impactTelekineticShot(shot);
        }
    }

    private static void impactTelekineticShot(TelekineticShot shot) {
        UUID id = shot.entity.getUUID();
        if (!TELEKINETIC_SHOTS.remove(id, shot) || shot.impacted) {
            return;
        }
        shot.impacted = true;
        ServerLevel level = shot.level;
        Vec3 impact = shot.entity.position();
        BlockPos pos = BlockPos.containing(impact);
        if (!shot.state.isAir()) {
            // The source was removed without drops; this is its single loot drop.
            Block.dropResources(shot.state, level, pos, null, shot.owner, shot.owner.getMainHandItem());
            emitBlockBreakParticles(level, pos, shot.state, 8);
        }
        level.sendParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z,
                20, 0.5D, 0.5D, 0.5D, 0.08D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, impact.y, impact.z,
                8, 0.4D, 0.4D, 0.4D, 0.03D);
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.0F, 0.75F);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                shot.entity.getBoundingBox().inflate(1.5D),
                entity -> entity != shot.owner && entity.isAlive())) {
            CombatAbilityEvents.runWithoutProcs(shot.owner,
                    () -> target.hurt(level.damageSources().playerAttack(shot.owner),
                            TELEKINETIC_IMPACT_DAMAGE));
            if (target.isAlive()) {
                Vec3 away = target.position().subtract(impact);
                if (away.lengthSqr() > 1.0E-6D) {
                    target.setDeltaMovement(target.getDeltaMovement().add(
                            away.normalize().scale(0.35D).add(0.0D, 0.15D, 0.0D)));
                }
            }
        }
        shot.entity.discard();
    }

    @SubscribeEvent
    public static void entityLeftLevel(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof FallingBlockEntity entity)) {
            return;
        }
        TelekineticShot shot = TELEKINETIC_SHOTS.get(entity.getUUID());
        if (shot == null || shot.entity != entity) {
            return;
        }
        if (entity.level() == shot.level && (entity.onGround()
                || entity.getDeltaMovement().lengthSqr() < 0.05D)) {
            // A landing discard is the impact path; process it before the
            // server-tick snapshot sees the removed entity.
            impactTelekineticShot(shot);
        } else {
            // Chunk unload, dimension change, or another mod removing the
            // entity is a despawn, not an impact and must not create loot.
            TELEKINETIC_SHOTS.remove(entity.getUUID(), shot);
        }
    }

    @SubscribeEvent
    public static void playerDied(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelAll(player);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelAll(player);
        }
    }

    @SubscribeEvent
    public static void playerCloned(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer oldPlayer) {
            cancelAll(oldPlayer);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelAll(player);
        }
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        for (TelekineticShot shot : TELEKINETIC_SHOTS.values()) {
            shot.entity.discard();
        }
        TELEKINETIC_SHOTS.clear();
        RAPID_FISTS.clear();
    }

    private static void cancelAll(ServerPlayer player) {
        RAPID_FISTS.remove(player.getUUID());
        for (TelekineticShot shot : List.copyOf(TELEKINETIC_SHOTS.values())) {
            if (shot.owner.getUUID().equals(player.getUUID())
                    && TELEKINETIC_SHOTS.remove(shot.entity.getUUID(), shot)) {
                shot.entity.discard();
            }
        }
    }

    private static final class RapidFistState {
        private final ServerPlayer owner;
        private final ServerLevel level;
        private int remainingTicks = RAPID_FIST_DURATION_TICKS;
        private int ticksUntilPulse = RAPID_FIST_PULSE_INTERVAL;
        private int layer = 1;
        private int swingParity;

        private RapidFistState(ServerPlayer owner, ServerLevel level) {
            this.owner = owner;
            this.level = level;
        }
    }

    private static final class TelekineticShot {
        private final ServerPlayer owner;
        private final FallingBlockEntity entity;
        private final ServerLevel level;
        private final BlockState state;
        private int age;
        private boolean impacted;

        private TelekineticShot(ServerPlayer owner, FallingBlockEntity entity,
                                ServerLevel level, BlockState state) {
            this.owner = owner;
            this.entity = entity;
            this.level = level;
            this.state = state;
        }
    }
}
