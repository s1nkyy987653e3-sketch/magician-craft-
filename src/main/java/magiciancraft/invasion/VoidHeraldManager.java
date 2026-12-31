package magiciancraft.invasion;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianItems;
import magiciancraft.entity.VoidHeraldEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One-time Void Heart, Magic XP, and advancement rewards for Herald defeats. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class VoidHeraldManager {
    private static final String REWARD_KEY = "MagicianCraftVoidHeartClaimed";
    private static final String NIGHT_KEY = "MagicianCraftBossNight";

    private VoidHeraldManager() {
    }

    @SubscribeEvent
    public static void livingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof VoidHeraldEntity boss)
                || !(boss.level() instanceof ServerLevel level)) {
            return;
        }
        if (boss.getPersistentData().getBoolean(REWARD_KEY)) {
            return;
        }
        boss.getPersistentData().putBoolean(REWARD_KEY, true);

        ItemEntity heart = new ItemEntity(level, boss.getX(), boss.getY() + 0.8D, boss.getZ(),
                new ItemStack(MagicianItems.VOID_HEART.get()));
        level.addFreshEntity(heart);

        ServerPlayer recipient = event.getSource().getEntity() instanceof ServerPlayer player
                ? player : findNearbyPlayer(level, boss);
        if (recipient == null) {
            return;
        }
        int tier = boss.getMilestoneTier();
        float magicXp = 500.0F + tier * 100.0F;
        ExperienceManager.addXp(recipient, ExperienceCategory.MAGIC, magicXp);
        long night = boss.getPersistentData().getLong(NIGHT_KEY);
        recipient.displayClientMessage(Component.translatable(
                "message.magiciancraft.boss_reward", night, magicXp)
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), false);
        awardAchievement(recipient, "void_herald_slayer");
        if (tier >= VoidHeraldEntity.MAX_MILESTONE_TIER) {
            awardAchievement(recipient, "void_herald_final");
        }
    }

    private static ServerPlayer findNearbyPlayer(ServerLevel level, VoidHeraldEntity boss) {
        ServerPlayer nearest = null;
        double best = 32.0D * 32.0D;
        for (Player candidate : level.players()) {
            if (!(candidate instanceof ServerPlayer player) || !player.isAlive()
                    || player.isSpectator() || boss.distanceToSqr(player) > best) {
                continue;
            }
            nearest = player;
            best = boss.distanceToSqr(player);
        }
        return nearest;
    }

    private static void awardAchievement(ServerPlayer player, String id) {
        if (player.level().getServer() == null) {
            return;
        }
        Advancement advancement = player.level().getServer().getAdvancements().getAdvancement(
                new ResourceLocation(MagicianCraft.MODID, id));
        if (advancement != null) {
            player.getAdvancements().award(advancement, "boss_slain");
        }
    }
}
