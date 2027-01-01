package magiciancraft;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import magiciancraft.combat.ManaShieldManager;
import magiciancraft.combo.ApexComboManager;
import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillCapabilityProvider;
import magiciancraft.skills.SkillManager;
import magiciancraft.skills.SkillModifiers;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge-bus lifecycle, persistence, command and mining-speed hooks. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class SkillForgeEvents {
    private static final ResourceLocation SKILLS_CAPABILITY_ID =
            new ResourceLocation(MagicianCraft.MODID, "skills");
    private static final int QA_PERMISSION_LEVEL = 2;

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

    /** Copies and refreshes skills before the combo clone listener reconciles. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        Player original = event.getOriginal();
        // Clone is used for death and for the End respawn path. Both can invalidate
        // the old provider, so temporarily revive it for either case.
        original.reviveCaps();
        try {
            SkillData oldData = SkillCapabilities.get(original).orElse(null);
            SkillData newData = SkillCapabilities.get(event.getEntity()).orElse(null);
            if (oldData != null && newData != null) {
                newData.copyFrom(oldData);
            }
            // A respawn creates a new ServerPlayer and its attribute map. Restore
            // every modifier now, rather than waiting for a later GUI action.
            refreshPlayer(event.getEntity());
        } finally {
            original.invalidateCaps();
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
            ManaManager.recalculateStats(data);
            SkillModifiers.applyAll(serverPlayer, data);
            ManaShieldManager.refresh(serverPlayer, data);
            ApexComboManager.reconcileAttunement(serverPlayer);
            // Send immediately after login/respawn; do not wait for another GUI action.
            SkillNetwork.sync(serverPlayer, data);
            SkillNetwork.syncMana(serverPlayer, data, true);
        }
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        var unlockAllCommand = Commands.literal("unlock_all")
                .requires(SkillForgeEvents::canUseQaCommands)
                .executes(context -> unlockAll(context.getSource()));
        var resetCommand = Commands.literal("reset")
                .requires(SkillForgeEvents::canUseQaCommands)
                .executes(context -> reset(context.getSource()));
        var addPointsCommand = Commands.literal("add_points")
                .requires(SkillForgeEvents::canUseQaCommands)
                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 1_000_000))
                        .executes(context -> addPoints(context.getSource(),
                                IntegerArgumentType.getInteger(context, "amount"))));
        var addManaXpCommand = Commands.literal("add_mana_xp")
                .then(Commands.argument("amount", FloatArgumentType.floatArg(0.0F, 1_000_000.0F))
                        .executes(context -> addManaXp(context.getSource(),
                                FloatArgumentType.getFloat(context, "amount"))));
        var addXpCommand = Commands.literal("add_xp")
                .then(Commands.argument("category", StringArgumentType.word())
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0.0F, 1_000_000.0F))
                                .executes(context -> addXp(context.getSource(),
                                        StringArgumentType.getString(context, "category"),
                                        FloatArgumentType.getFloat(context, "amount")))));
        event.getDispatcher().register(Commands.literal("magician")
                .then(Commands.literal("skills")
                        .then(unlockAllCommand)
                        .then(resetCommand)
                        .then(addPointsCommand)
                        .then(addManaXpCommand)
                        .then(addXpCommand)));
    }

    private static boolean canUseQaCommands(CommandSourceStack source) {
        return source.hasPermission(QA_PERMISSION_LEVEL)
                || (source.getEntity() instanceof ServerPlayer player
                        && player.getAbilities().instabuild);
    }

    private static int unlockAll(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (SkillManager.unlockAll(player) < 0) {
            source.sendFailure(Component.translatable("command.magiciancraft.skills.unavailable"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.magiciancraft.skills.unlock_all"), true);
        return 1;
    }

    private static int reset(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int refund = SkillManager.reset(player);
        if (refund < 0) {
            source.sendFailure(Component.translatable("command.magiciancraft.skills.unavailable"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.magiciancraft.skills.reset", refund), true);
        return 1;
    }

    private static int addPoints(CommandSourceStack source, int amount) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            source.sendFailure(Component.translatable("command.magiciancraft.skills.unavailable"));
            return 0;
        }
        data.addPoints(amount);
        SkillNetwork.sync(player, data);
        source.sendSuccess(() -> Component.translatable(
                "command.magiciancraft.points_added", amount, data.getSkillPoints()), true);
        return amount;
    }

    private static int addManaXp(CommandSourceStack source, float amount) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        MagicianSkills.addManaXp(player, amount);
        sendXpSuccess(source, player, ExperienceCategory.MANA, amount);
        return 1;
    }

    private static int addXp(CommandSourceStack source, String categoryId, float amount)
            throws CommandSyntaxException {
        ExperienceCategory category = ExperienceCategory.byId(categoryId);
        if (category == null) {
            source.sendFailure(Component.translatable(
                    "command.magiciancraft.invalid_category", categoryId));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        MagicianSkills.addXp(player, category, amount);
        sendXpSuccess(source, player, category, amount);
        return 1;
    }

    private static void sendXpSuccess(CommandSourceStack source, ServerPlayer player,
                                      ExperienceCategory category, float amount) {
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            return;
        }
        CategoryExperience progress = data.getProgress(category);
        source.sendSuccess(() -> Component.translatable("command.magiciancraft.xp_added",
                category.getDisplayName(), amount, progress.xp(),
                ExperienceManager.xpNeeded(progress.level()), progress.level()), true);
    }
}
