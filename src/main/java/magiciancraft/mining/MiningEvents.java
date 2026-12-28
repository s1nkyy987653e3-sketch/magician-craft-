package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerPlayer;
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
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || (player.getMainHandItem().isEmpty()
                && !MiningManager.canPlayerMineBlock(asServerPlayer(player), event.getState()))) {
            // Cancellation is stronger than a zero speed: vanilla cannot start
            // or continue a break, and other mods still see the same decision.
            event.setNewSpeed(0.0F);
            event.setCanceled(true);
            return;
        }

        SkillData data = SkillCapabilities.get(player).orElse(null);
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
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())
                || (player.getMainHandItem().isEmpty()
                && !MiningManager.canPlayerMineBlock(player, event.getState()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void harvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        if (player instanceof ServerPlayer serverPlayer && MiningBreak.isAbilityBreak(serverPlayer)) {
            // Abilities use the same tier authorization as ordinary bare hands;
            // the Forge break event has already had a chance to protect the block.
            event.setCanHarvest(MiningManager.canPlayerMineBlock(serverPlayer, event.getTargetBlock()));
            return;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            event.setCanHarvest(false);
            return;
        }
        if (player.getMainHandItem().isEmpty()) {
            event.setCanHarvest(player instanceof ServerPlayer serverPlayer
                    && MiningManager.canPlayerMineBlock(serverPlayer, event.getTargetBlock()));
        }
    }

    private static ServerPlayer asServerPlayer(Player player) {
        return player instanceof ServerPlayer serverPlayer ? serverPlayer : null;
    }
}
