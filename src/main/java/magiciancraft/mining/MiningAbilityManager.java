package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.MiningVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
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
    private static final int RAPID_FIST_DURATION_TICKS = 40;
    private static final int RAPID_FIST_PULSE_INTERVAL = 4;
    private static final int RAPID_FIST_LAYERS = 10;

    private static final ConcurrentHashMap<UUID, RapidFistState> RAPID_FISTS =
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

    /** Handles an empty-air attack without trusting a client-supplied target. */
    public static boolean handleEmptyAirAttack(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        if (TelekineticMegalithManager.hasActive(player)) {
            return TelekineticMegalithManager.glideHeld(player);
        }
        if (TelekineticArsenalManager.hasActive(player)) {
            return TelekineticArsenalManager.tryFire(player);
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null || data.getMagicStance() != magiciancraft.skills.MagicStance.MINING) {
            return false;
        }
        return TelekineticQuarryManager.launchHeld(player);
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

    public static boolean activate(ServerPlayer player, SkillData data, MiningSkills.Ability ability) {
        if (player == null || data == null || !(player.level() instanceof ServerLevel)
                || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        // Megalith keeps its extraction implementation and progression node,
        // but is dispatched from the COMBAT wheel (and legacy selection packets).
        if (ability == MiningSkills.Ability.MEGALITH) {
            return TelekineticMegalithManager.activate(player, data);
        }
        // The arsenal has its own transactional cast path. Do not let an
        // unrelated Quarry hover consume this activation before validation.
        if (ability == MiningSkills.Ability.TELEKINETIC_ARSENAL) {
            return TelekineticArsenalManager.activate(player, data);
        }
        if (data.getMagicStance() != magiciancraft.skills.MagicStance.MINING) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.stance_required"), true);
            return false;
        }
        if (TelekineticMegalithManager.hasActive(player)) {
            // Megalith is launched by a left click, not by another ability key.
            return false;
        }
        // A second activation always resolves an existing hover, even if the
        // player cycled to another ability while the block was in the air.
        if (TelekineticQuarryManager.launchHeld(player)) {
            return true;
        }
        if (ability == null || !ability.isUnlocked(data)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_ability_locked"), true);
            return false;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            return false;
        }
        if (!data.isManaActive() || data.getCurrentMana() < ability.getManaCost()) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }
        if ((ability == MiningSkills.Ability.TELEKINETIC_QUARRY
                || ability == MiningSkills.Ability.RAPID_FISTS
                || ability == MiningSkills.Ability.MEGALITH)
                && data.getCurrentMana() <= ability.getManaCost()) {
            // Persistent abilities need mana mode after payment. Spending the
            // last point would switch it off and cancel the cast on its first tick.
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
                case TELEKINETIC_QUARRY -> TelekineticQuarryManager.extract(player);
                case RAPID_FISTS -> startRapidFists(player);
                case TELEKINETIC_ARSENAL -> TelekineticArsenalManager.extract(player);
                case MEGALITH -> TelekineticMegalithManager.extract(player);
            };
        } catch (RuntimeException exception) {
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
        ManaManager.refreshModifiers(player, data);
        SkillNetwork.syncMana(player, data, true);
    }

    private static List<MiningSkills.Ability> unlockedAbilities(SkillData data) {
        List<MiningSkills.Ability> result = new ArrayList<>();
        for (MiningSkills.Ability ability : MiningSkills.Ability.values()) {
            if (ability.isUnlocked(data)) {
                result.add(ability);
            }
        }
        return result;
    }

    private static boolean hasValidTarget(ServerPlayer player, MiningSkills.Ability ability) {
        return switch (ability) {
            case TITAN_SLAM -> titanPositions(player).stream().anyMatch(pos ->
                    MiningBreak.canAbilityBreak(player, pos, player.level().getBlockState(pos)));
            case TELEKINETIC_QUARRY -> TelekineticQuarryManager.findTarget(player) != null;
            case RAPID_FISTS -> hasRapidFistTarget(player);
            case TELEKINETIC_ARSENAL -> TelekineticArsenalManager.hasValidExtraction(player);
            case MEGALITH -> TelekineticMegalithManager.hasValidTarget(player);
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
                emitBlockBreakParticles(level, pos, state, 6);
            }
        }
        if (broken == 0) {
            return false;
        }
        BlockPos center = player.blockPosition().below();
        double x = center.getX() + 0.5D;
        double y = center.getY() + 0.2D;
        double z = center.getZ() + 0.5D;
        // A visible shockwave ring complements the individual block-dust puffs.
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8.0D;
            level.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.CLOUD,
                    x + Math.cos(angle) * 1.5D, y, z + Math.sin(angle) * 1.5D,
                    2, 0.15D, 0.1D, 0.15D, 0.05D);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z,
                12, 1.0D, 0.2D, 1.0D, 0.03D);
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, 1.25F, 0.55F);
        level.playSound(null, center, SoundEvents.STONE_BREAK,
                SoundSource.BLOCKS, 0.9F, 0.65F);
        SkillNetwork.sendMiningVisual(player,
                new MiningVisualS2CPacket(MiningVisualS2CPacket.Kind.TITAN_SLAM, 0.35F));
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

    private static boolean startRapidFists(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || RAPID_FISTS.containsKey(player.getUUID())) {
            return false;
        }
        RapidFistState state = new RapidFistState(player, level);
        RAPID_FISTS.put(player.getUUID(), state);
        try {
            player.swing(InteractionHand.MAIN_HAND);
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
        ServerPlayer player = currentOwner(state);
        if (player == null) {
            return;
        }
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
                    emitBlockBreakParticles(level, pos, blockState, 3);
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
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS, 0.55F, state.swingParity == 0 ? 1.15F : 0.9F);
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
    }

    private static void tickRapidFists(RapidFistState state) {
        UUID id = state.ownerId;
        if (RAPID_FISTS.get(id) != state) {
            return;
        }
        ServerPlayer player = currentOwner(state);
        SkillData data = player == null ? null : SkillCapabilities.get(player).orElse(null);
        if (player == null || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || player.level() != state.level || data == null || !data.isManaActive()
                || data.getMagicStance() != magiciancraft.skills.MagicStance.MINING
                || !MiningSkills.Ability.RAPID_FISTS.isUnlocked(data)) {
            RAPID_FISTS.remove(id, state);
            return;
        }
        state.remainingTicks--;
        if (state.remainingTicks <= 0) {
            RAPID_FISTS.remove(id, state);
            return;
        }
        state.swingParity ^= 1;
        player.swing(state.swingParity == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        state.ticksUntilPulse--;
        if (state.ticksUntilPulse <= 0 && state.layer < RAPID_FIST_LAYERS) {
            drillRapidFistLayer(state, state.layer);
            state.layer++;
            state.ticksUntilPulse = RAPID_FIST_PULSE_INTERVAL;
        }
    }

    private static ServerPlayer currentOwner(RapidFistState state) {
        return state.level.getPlayerByUUID(state.ownerId) instanceof ServerPlayer player ? player : null;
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
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelAll(player);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelAll(player);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        // Restore transient sources while levels are still writable. Cleanup
        // is not an impact and must not create drops during shutdown.
        TelekineticQuarryManager.cancelAll();
        TelekineticArsenalManager.cancelAll();
        TelekineticMegalithManager.cancelAll();
        TelekineticArsenalManager.clearCooldowns();
        TelekineticMegalithManager.clearCooldowns();
        RAPID_FISTS.clear();
    }

    private static void cancelAll(ServerPlayer player) {
        RAPID_FISTS.remove(player.getUUID());
        TelekineticQuarryManager.cancelOwned(player);
        TelekineticArsenalManager.cancelOwned(player);
        TelekineticMegalithManager.cancelOwned(player);
    }

    private static final class RapidFistState {
        private final UUID ownerId;
        private final ServerLevel level;
        private int remainingTicks = RAPID_FIST_DURATION_TICKS;
        private int ticksUntilPulse = RAPID_FIST_PULSE_INTERVAL;
        private int layer = 1;
        private int swingParity;

        private RapidFistState(ServerPlayer owner, ServerLevel level) {
            this.ownerId = owner.getUUID();
            this.level = level;
        }
    }
}
