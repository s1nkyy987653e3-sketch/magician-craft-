package magiciancraft.skills;

import magiciancraft.MagicianCraft;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Attributes used by the mana progression nodes. No mana consumption is implied. */
public final class SkillAttributes {
    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.Keys.ATTRIBUTES, MagicianCraft.MODID);

    public static final RegistryObject<Attribute> MANA_MAX = ATTRIBUTES.register(
            "mana_max",
            () -> new RangedAttribute("attribute.magiciancraft.mana_max", 100.0D, 0.0D, 10000.0D).setSyncable(true));

    public static final RegistryObject<Attribute> MANA_REGEN = ATTRIBUTES.register(
            "mana_regen",
            () -> new RangedAttribute("attribute.magiciancraft.mana_regen", 1.0D, 0.0D, 1000.0D).setSyncable(true));

    private SkillAttributes() {
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }
}
