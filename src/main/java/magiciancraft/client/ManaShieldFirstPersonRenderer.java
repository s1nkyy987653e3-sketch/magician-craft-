package magiciancraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import magiciancraft.MagicianCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** First-person Mana Shield visibility as a soft screen-edge energy vignette. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ManaShieldFirstPersonRenderer {
    private static final int BAND_COUNT = 24;
    private static final int BAND_WIDTH = 1;
    private static final ResourceLocation MANA_BAR_OVERLAY =
            new ResourceLocation(MagicianCraft.MODID, "mana_bar");

    private ManaShieldFirstPersonRenderer() {
    }

    @SubscribeEvent
    public static void renderOverlay(RenderGuiOverlayEvent.Post event) {
        // ForgeGui emits one Post event per registered overlay. The mod's
        // mana-bar overlay is registered unconditionally, so this remains a
        // single guaranteed HUD pass even when its survival elements are hidden.
        if (!MANA_BAR_OVERLAY.equals(event.getOverlay().id())) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.player == null
                || !minecraft.options.getCameraType().isFirstPerson()
                || !ClientManaShieldData.isActive()) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        int width = event.getWindow().getGuiScaledWidth();
        int height = event.getWindow().getGuiScaledHeight();
        float pulse = 0.82F + 0.18F * (float) Math.sin(
                (minecraft.player.tickCount + event.getPartialTick()) * 0.11D);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int band = 0; band < BAND_COUNT; band++) {
                int inset = band * BAND_WIDTH;
                if (width <= inset * 2 || height <= inset * 2) {
                    break;
                }
                int alpha = Math.max(5, (int) (82.0F * pulse
                        * (1.0F - band / (float) BAND_COUNT)));
                // ARGB cyan/mana-blue, fading towards the centre so the glow
                // reads as energy around the edges instead of a hard border.
                int color = (alpha << 24) | 0x0052E5FF;
                graphics.fill(inset, inset, width - inset, inset + BAND_WIDTH, color);
                graphics.fill(inset, height - inset - BAND_WIDTH,
                        width - inset, height - inset, color);
                graphics.fill(inset, inset, inset + BAND_WIDTH, height - inset, color);
                graphics.fill(width - inset - BAND_WIDTH, inset,
                        width - inset, height - inset, color);
            }
        } finally {
            RenderSystem.disableBlend();
        }
    }
}
