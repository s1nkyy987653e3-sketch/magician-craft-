package magiciancraft.combo;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;

/** Capability registration and access helpers for combo state. */
public final class ComboCapabilities {
    public static final Capability<ComboData> COMBO_CAPABILITY =
            CapabilityManager.get(new CapabilityToken<ComboData>() { });

    private ComboCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(ComboData.class);
    }

    public static LazyOptional<ComboData> get(Player player) {
        return player == null ? LazyOptional.empty() : player.getCapability(COMBO_CAPABILITY);
    }
}
