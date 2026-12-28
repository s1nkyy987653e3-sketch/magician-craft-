package magiciancraft.mining;

import magiciancraft.MagicianCraft;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge hooks for server-authoritative mining speed, harvesting, and ability ticks. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class MiningEvents {
    private MiningEvents() {
    }

    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.isCanceled()) {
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

    @SubscribeEvent
    public static void harvestCheck(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !player.getMainHandItem().isEmpty()) {
            return;
        }
        if (player instanceof ServerPlayer serverPlayer && MiningBreak.isAbilityBreak(serverPlayer)) {
            // Active abilities may harvest otherwise tool-locked blocks, but only
            // after MiningBreak has accepted the Forge break event.
            event.setCanHarvest(true);
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (MiningSkills.canHarvestEmptyHand(event.getTargetBlock(), MiningSkills.hardnessTier(data))) {
            event.setCanHarvest(true);
        }
    }
}
