package magiciancraft.client;

import magiciancraft.MagicianCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** First-person shield pass before the hand renderer clears world depth. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ManaShieldFirstPersonRenderer {
    private ManaShieldFirstPersonRenderer() {
    }

    @SubscribeEvent
    public static void renderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.getCameraType().isFirstPerson()
                || minecraft.player == null || !ClientManaShieldData.isActive()) {
            return;
        }
        Vec3 center = minecraft.player.position().add(
                0.0D, minecraft.player.getBbHeight() * 0.5D, 0.0D);
        MagicianEffectRenderer.renderShieldStage(event.getPoseStack(),
                event.getProjectionMatrix(), event.getCamera().getPosition(), center);
    }
}
