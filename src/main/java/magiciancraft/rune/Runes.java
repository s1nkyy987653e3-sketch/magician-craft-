package magiciancraft.rune;

import magiciancraft.MagicianCraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Craftable, placeable, single-use floor runes. */
public final class Runes {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MagicianCraft.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MagicianCraft.MODID);

    public static final RegistryObject<Block> RUNE_BLAST = BLOCKS.register("rune_blast",
            () -> new TacticalRuneBlock(RuneType.BLAST));
    public static final RegistryObject<Block> RUNE_BINDING = BLOCKS.register("rune_binding",
            () -> new TacticalRuneBlock(RuneType.BINDING));
    public static final RegistryObject<Block> RUNE_EXHAUSTION = BLOCKS.register("rune_exhaustion",
            () -> new TacticalRuneBlock(RuneType.EXHAUSTION));

    public static final RegistryObject<Item> RUNE_BLAST_ITEM = ITEMS.register("rune_blast",
            () -> new RuneBlockItem(RUNE_BLAST.get(), RuneType.BLAST));
    public static final RegistryObject<Item> RUNE_BINDING_ITEM = ITEMS.register("rune_binding",
            () -> new RuneBlockItem(RUNE_BINDING.get(), RuneType.BINDING));
    public static final RegistryObject<Item> RUNE_EXHAUSTION_ITEM = ITEMS.register("rune_exhaustion",
            () -> new RuneBlockItem(RUNE_EXHAUSTION.get(), RuneType.EXHAUSTION));

    private Runes() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
    }

    public static RuneType typeForBlock(Block block) {
        return block instanceof TacticalRuneBlock rune ? rune.getType() : null;
    }

    public static RuneType typeForItem(Item item) {
        return item instanceof RuneBlockItem rune ? rune.getType() : null;
    }

    /** Properties deliberately retain a collision shape; the block overrides its thin shape. */
    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(0.1F).sound(SoundType.STONE).noOcclusion();
    }
}
