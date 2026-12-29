package magiciancraft.skills;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;

/** Capability registration and access helpers. */
public final class SkillCapabilities {
    public static final Capability<SkillData> SKILLS_CAPABILITY =
            CapabilityManager.get(new CapabilityToken<SkillData>() { });

    private SkillCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(SkillData.class);
    }

    public static LazyOptional<SkillData> get(Player player) {
        return player.getCapability(SKILLS_CAPABILITY);
    }
}
