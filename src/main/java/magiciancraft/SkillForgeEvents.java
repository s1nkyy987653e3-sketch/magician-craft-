package magiciancraft;

import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillCapabilityProvider;
import magiciancraft.skills.SkillModifiers;
import magiciancraft.skills.SkillTree;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge-bus lifecycle, persistence, command and mining-speed hooks. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class SkillForgeEvents {
    private static final ResourceLocation SKILLS_CAPABILITY_ID =
            new ResourceLocation(MagicianCraft.MODID, "skills");

    private SkillForgeEvents() {
    }

    @SubscribeEvent
    public static void attachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            SkillCapabilityProvider provider = new SkillCapabilityProvider();
            event.addCapability(SKILLS_CAPABILITY_ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        Player original = event.getOriginal();
        boolean revived = event.isWasDeath();
        if (revived) {
            // Death invalidates the old provider; Forge requires a temporary revive for copying.
            original.reviveCaps();
        }
        try {
            SkillData oldData = SkillCapabilities.get(original).orElse(null);
            SkillData newData = SkillCapabilities.get(event.getEntity()).orElse(null);
            if (oldData != null && newData != null) {
                newData.copyFrom(oldData);
            }
        } finally {
            if (revived) {
                original.invalidateCaps();
            }
        }
    }

    @SubscribeEvent
    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        refreshPlayer(event.getEntity());
    }

    @SubscribeEvent
    public static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        refreshPlayer(event.getEntity());
    }

    @SubscribeEvent
    public static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        refreshPlayer(event.getEntity());
    }

    private static void refreshPlayer(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data != null) {
            SkillModifiers.applyAll(serverPlayer, data);
            SkillNetwork.sync(serverPlayer, data);
        }
    }

    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data != null && data.isUnlocked(SkillTree.MINING_SPEED_ID)) {
            event.setNewSpeed(event.getNewSpeed() * SkillModifiers.MINING_SPEED_MULTIPLIER);
        }
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        var addPointsCommand = net.minecraft.commands.Commands.literal("add_points")
                .then(net.minecraft.commands.Commands.argument("amount",
                                IntegerArgumentType.integer(0, 1_000_000))
                        .executes(context -> addPoints(context.getSource(),
                                IntegerArgumentType.getInteger(context, "amount"))));
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("magician")
                .then(net.minecraft.commands.Commands.literal("skills").then(addPointsCommand)));
    }

    private static int addPoints(net.minecraft.commands.CommandSourceStack source, int amount)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            source.sendFailure(Component.literal("Skill data is unavailable"));
            return 0;
        }
        data.addPoints(amount);
        SkillNetwork.sync(player, data);
        source.sendSuccess(() -> Component.translatable(
                "command.magiciancraft.points_added", amount, data.getSkillPoints()), true);
        return amount;
    }
}
