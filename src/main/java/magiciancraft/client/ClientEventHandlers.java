package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.client.gui.SkillTreeScreen;
import magiciancraft.network.FireArsenalC2SPacket;
import magiciancraft.network.MiningAbilityC2SPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.ToggleManaModeC2SPacket;
import magiciancraft.network.ToggleMagicStanceC2SPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.client.gui.widget.ExtendedButton;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only screen injection and snapshot cleanup. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ClientEventHandlers {
    /* Ordinary V activates the server-saved selection. Sneak+V cycles it;
     * the default selection remains Titan Slam. */

    private ClientEventHandlers() {
    }

    @SubscribeEvent
    public static void inventoryInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen inventory)) {
            return;
        }
        // Vanilla inventory is 176 x 166. Put a vanilla-style button in its free top-right corner.
        int inventoryX = (event.getScreen().width - 176) / 2;
        int inventoryY = (event.getScreen().height - 166) / 2;
        ExtendedButton button = new ExtendedButton(
                inventoryX + 176 - 24, inventoryY + 4, 20, 20,
                Component.literal("S"),
                pressed -> Minecraft.getInstance().setScreen(new SkillTreeScreen(inventory)));
        event.addListener(button);
    }

    @SubscribeEvent
    public static void leftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && minecraft.player != null && minecraft.getConnection() != null) {
            // This Forge event is client-only. Block and entity attacks use
            // their server events; empty air needs this explicit intent.
            SkillNetwork.channel().sendToServer(new FireArsenalC2SPacket());
        }
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        while (ClientKeyBindings.TOGGLE_MANA.consumeClick()) {
            if (minecraft.screen == null && minecraft.player != null && minecraft.getConnection() != null) {
                if (minecraft.player.isShiftKeyDown()) {
                    SkillNetwork.channel().sendToServer(new ToggleMagicStanceC2SPacket());
                } else {
                    SkillNetwork.channel().sendToServer(new ToggleManaModeC2SPacket());
                }
            }
        }
        while (ClientKeyBindings.MINING_ABILITY.consumeClick()) {
            if (minecraft.screen == null && minecraft.player != null && minecraft.getConnection() != null) {
                MiningAbilityC2SPacket.Action action = minecraft.player.isShiftKeyDown()
                        ? MiningAbilityC2SPacket.Action.CYCLE : MiningAbilityC2SPacket.Action.ACTIVATE;
                SkillNetwork.channel().sendToServer(new MiningAbilityC2SPacket(action));
            }
        }
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientSkillData.clear();
        ClientManaData.clear();
        ClientCameraEffects.clear();
    }
}
