package magiciancraft;

import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.MagicianItems;
import magiciancraft.mining.TelekineticBlockEntity;
import magiciancraft.skills.SkillAttributes;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Entry point for the Magician Craft skill-tree foundation. */
@Mod(MagicianCraft.MODID)
public class MagicianCraft {
    public static final String MODID = "magiciancraft";

    public MagicianCraft() {
        SkillAttributes.register(FMLJavaModLoadingContext.get().getModEventBus());
        TelekineticBlockEntity.register(FMLJavaModLoadingContext.get().getModEventBus());
        MagicianEffectEntities.register(FMLJavaModLoadingContext.get().getModEventBus());
        MagicianItems.register(FMLJavaModLoadingContext.get().getModEventBus());
        // Gameplay is registered through ModEvents and SkillForgeEvents.
    }
}
