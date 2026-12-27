package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.client.network.ClientSkillNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Client-only mod-bus setup; never loaded on a dedicated server. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientModEvents {
    private ClientModEvents() {
    }

    @SubscribeEvent
    public static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(ClientSkillNetwork::register);
    }
}
