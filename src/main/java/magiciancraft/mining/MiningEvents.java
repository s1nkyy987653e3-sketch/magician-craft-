package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge hooks for server-authoritative mining speed, harvesting, and ability ticks. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class MiningEvents {
    private MiningEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.isCanceled()) {
            return;
        }
        BlockPos targetPos = event.getPosition().orElse(null);
        boolean unbreakable = targetPos != null
                && isUnbreakable(player, targetPos, event.getState());
        if (unbreakable || !MiningManager.canPlayerMineBlock(asServerPlayer(player),
                event.getState(), player.level(), targetPos)) {
            // Cancellation is stronger than a zero speed: vanilla cannot start
            // or continue a break, and other mods still see the same decision.
            if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
                PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            }
            event.setNewSpeed(0.0F);
            event.setCanceled(true);
            return;
        }

        SkillData data = SkillCapabilities.get(player).orElse(null);
        // Miner's Pace is a Mana Mode passive in either stance. In particular,
        // do not let an unlocked node keep boosting breaks while Mana Mode is off.
        if (data == null || !data.isManaActive()) {
            return;
        }
        float multiplier = MiningSkills.speedMultiplier(MiningSkills.speedTier(data));
        if (multiplier == 1.0F) {
            return;
        }
        float speed = event.getNewSpeed();
        // Forge uses -1 to report a canceled break-speed event. Never turn that
        // sentinel into a positive speed or propagate NaN/infinity to vanilla.
        if (Float.isFinite(speed) && speed >= 0.0F) {
            float boosted = speed * multiplier;
            event.setNewSpeed(Float.isFinite(boosted) ? boosted : Float.MAX_VALUE);
        }
    }

    /** Final server guard for creative and other alternate break paths. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void blockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (isUnbreakable(player, event.getPos(), event.getState())
                || !MiningManager.canPlayerMineBlock(player, event.getState(),
                        player.level(), event.getPos())) {
            if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
                PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void harvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        BlockState state = event.getTargetBlock();
        if (PureMagicianEvents.isBannedTool(serverPlayer.getMainHandItem()) || state.isAir()) {
            event.setCanHarvest(false);
            return;
        }
        if (MiningSkills.isUnbreakable(state, null, null)) {
            event.setCanHarvest(false);
            return;
        }
        if (MiningBreak.isAbilityBreak(serverPlayer)) {
            // MiningBreak has already authorized this exact position and the
            // Forge protection event has had its opportunity to cancel.
            event.setCanHarvest(true);
            return;
        }
        // HarvestCheck has no BlockPos. It controls drops, not whether a block
        // may be extracted; BreakSpeed and BreakEvent have the position and are
        // the authoritative tier gate. Do not apply a second, position-less
        // tier decision here: it would disagree with position-aware modded
        // destroy-speed overrides and incorrectly suppress valid drops.
        event.setCanHarvest(true);
    }

    private static boolean isUnbreakable(Player player, BlockPos pos, BlockState state) {
        return player.level() instanceof ServerLevel level
                && MiningSkills.isUnbreakable(state, level, pos);
    }

    private static ServerPlayer asServerPlayer(Player player) {
        return player instanceof ServerPlayer serverPlayer ? serverPlayer : null;
    }
}
