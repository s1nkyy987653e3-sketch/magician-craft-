package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.client.gui.AbilityQuickbar;
import magiciancraft.client.gui.ApexComboHudOverlay;
import magiciancraft.client.gui.FrostOverlay;
import magiciancraft.client.gui.ManaHudOverlay;
import magiciancraft.client.network.ClientSkillNetwork;
import magiciancraft.entity.LightWispEntity;
import magiciancraft.entity.ManaBladeEntity;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.MagicianMobs;
import magiciancraft.entity.ManaShieldAuraEntity;
import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.entity.MeditationEffectEntity;
import magiciancraft.entity.VoidSkullProjectile;
import magiciancraft.mining.TelekineticBlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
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

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ClientKeyBindings.TOGGLE_MANA);
        event.register(ClientKeyBindings.MINING_ABILITY);
        event.register(ClientKeyBindings.MANA_SHIELD);
        event.register(ClientKeyBindings.LIGHT_ORB);
        event.register(ClientKeyBindings.APEX_COMBO);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "mana_bar", ManaHudOverlay::render);
        event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "ability_quickbar", AbilityQuickbar::render);
        event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "frost_overlay", FrostOverlay::render);
        event.registerAbove(VanillaGuiOverlay.PLAYER_HEALTH.id(), "apex_combo", ApexComboHudOverlay::render);
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TelekineticBlockEntity.TYPE.get(),
                context -> new TelekineticBlockRenderer<TelekineticBlockEntity>(context));
        event.registerEntityRenderer(TelekineticBlockEntity.ARSENAL_TYPE.get(),
                context -> new TelekineticBlockRenderer<TelekineticBlockEntity>(context));
        event.registerEntityRenderer(TelekineticBlockEntity.MEGALITH_TYPE.get(),
                context -> new TelekineticBlockRenderer<TelekineticBlockEntity>(context));
        event.registerEntityRenderer(MagicianEffectEntities.SHIELD.get(),
                context -> new MagicianEffectRenderer<ManaShieldAuraEntity>(context));
        event.registerEntityRenderer(MagicianEffectEntities.MEDITATION.get(),
                context -> new MagicianEffectRenderer<MeditationEffectEntity>(context));
        event.registerEntityRenderer(MagicianEffectEntities.LIGHT_WISP.get(),
                context -> new MagicianEffectRenderer<LightWispEntity>(context));
        event.registerEntityRenderer(MagicianEffectEntities.MANA_BLADE.get(),
                context -> new MagicianEffectRenderer<ManaBladeEntity>(context));
        event.registerEntityRenderer(MagicianEffectEntities.VOID_SKULL.get(),
                VoidSkullRenderer::new);
        event.registerEntityRenderer(MagicianEffectEntities.PLAGUE_CLOUD.get(),
                PlagueCloudRenderer::new);
        event.registerEntityRenderer(MagicianMobs.SEISMIC_JUGGERNAUT.get(),
                SeismicJuggernautRenderer::new);
        event.registerEntityRenderer(MagicianMobs.VOID_FLYER.get(), VoidFlyerRenderer::new);
        event.registerEntityRenderer(MagicianMobs.VOID_SNATCHER.get(), VoidSnatcherRenderer::new);
        event.registerEntityRenderer(MagicianMobs.VOID_HERALD.get(), VoidHeraldRenderer::new);
        event.registerEntityRenderer(MagicianMobs.CORRUPTED_BOMBER.get(), PlagueBomberRenderer::new);
        event.registerEntityRenderer(MagicianMobs.CORRUPTED_SORCERER.get(), VoidSorcererRenderer::new);
    }
}
