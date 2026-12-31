package magiciancraft.combo;

import magiciancraft.MagicianCraft;
import magiciancraft.network.SkillNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Combo capability attachment, clone persistence, and login snapshots. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ComboForgeEvents {
    private static final ResourceLocation COMBO_CAPABILITY_ID =
            new ResourceLocation(MagicianCraft.MODID, "combo");

    private ComboForgeEvents() {
    }

    @SubscribeEvent
    public static void attachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            ComboCapabilityProvider provider = new ComboCapabilityProvider();
            event.addCapability(COMBO_CAPABILITY_ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer)
                || event.getOriginal() == null) {
            return;
        }
        Player original = event.getOriginal();
        original.reviveCaps();
        try {
            ComboData oldData = ComboCapabilities.get(original).orElse(null);
            ComboData newData = ComboCapabilities.get(event.getEntity()).orElse(null);
            if (oldData != null && newData != null) {
                newData.copyFrom(oldData);
            }
            ApexComboManager.reconcileAttunement((ServerPlayer) event.getEntity());
        } finally {
            original.invalidateCaps();
        }
    }

    @SubscribeEvent
    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.getEntity());
    }

    private static void sync(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ApexComboManager.reconcileAttunement(serverPlayer);
        ComboData data = ComboCapabilities.get(player).orElse(null);
        if (data != null) {
            SkillNetwork.syncCombo(serverPlayer, data);
        }
    }
}
