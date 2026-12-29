package magiciancraft.experience;

import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillCapabilities;
import magiciancraft.skills.SkillData;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Server-authoritative XP curve and level-up rewards. */
public final class ExperienceManager {
    private static final int MAX_LEVELS_PER_CALL = 10000;

    private ExperienceManager() {
    }

    /** XP required to advance from {@code level} to the next level. */
    public static int xpNeeded(int level) {
        return 100 + Math.max(0, level) * 50;
    }

    /**
     * Adds XP on the server, consumes each completed curve, grants one skill
     * point per level and synchronizes the resulting snapshot.
     *
     * @return number of levels gained
     */
    public static int addXp(Player player, ExperienceCategory category, float amount) {
        if (player == null || category == null || player.level().isClientSide
                || amount <= 0.0F || !Float.isFinite(amount)) {
            return 0;
        }
        SkillData data = SkillCapabilities.get(player).orElse(null);
        if (data == null) {
            return 0;
        }

        float remaining = amount;
        int levelsGained = 0;
        boolean changed = false;
        while (remaining > 0.0001F && levelsGained < MAX_LEVELS_PER_CALL) {
            CategoryExperience current = data.getProgress(category);
            float required = Math.max(0.0F, xpNeeded(current.level()) - current.xp());
            if (remaining < required) {
                data.setProgress(category, new CategoryExperience(
                        current.xp() + remaining, current.level()));
                changed = true;
                remaining = 0.0F;
                break;
            }

            remaining -= required;
            data.setProgress(category, new CategoryExperience(0.0F, current.level() + 1));
            data.addPoints(1);
            levelsGained++;
            changed = true;
        }

        if (changed) {
            int finalLevel = data.getProgress(category).level();
            for (int i = 0; i < levelsGained; i++) {
                int level = finalLevel - levelsGained + i + 1;
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
                player.displayClientMessage(Component.translatable(
                        "message.magiciancraft.level_up", category.getDisplayName(), level), true);
            }
            SkillNetwork.sync(player, data);
        }
        return levelsGained;
    }
}
