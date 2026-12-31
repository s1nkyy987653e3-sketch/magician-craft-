package magiciancraft;

import magiciancraft.combo.ComboCapabilities;
import magiciancraft.entity.MagicianMobs;
import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.entity.SeismicJuggernaut;
import magiciancraft.entity.VoidFlyer;
import magiciancraft.entity.VoidHeraldEntity;
import magiciancraft.entity.VoidSnatcherEntity;
import magiciancraft.entity.VoidSorcererEntity;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Mod-bus registrations which are safe on both physical sides. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEvents {
    private ModEvents() {
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        SkillCapabilities.register(event);
        ComboCapabilities.register(event);
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(MagicianMobs.SEISMIC_JUGGERNAUT.get(),
                SeismicJuggernaut.createAttributes().build());
        event.put(MagicianMobs.VOID_FLYER.get(), VoidFlyer.createAttributes().build());
        event.put(MagicianMobs.VOID_SNATCHER.get(), VoidSnatcherEntity.createAttributes().build());
        event.put(MagicianMobs.VOID_HERALD.get(), VoidHeraldEntity.createAttributes().build());
        event.put(MagicianMobs.CORRUPTED_BOMBER.get(), PlagueBomberEntity.createAttributes().build());
        event.put(MagicianMobs.CORRUPTED_SORCERER.get(), VoidSorcererEntity.createAttributes().build());
    }

    @SubscribeEvent
    public static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(SkillNetwork::register);
    }
}
