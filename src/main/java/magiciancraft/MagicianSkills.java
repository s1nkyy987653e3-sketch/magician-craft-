package magiciancraft;

import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import net.minecraft.world.entity.player.Player;

/** Public helpers for mods and debug commands that grant progression XP. */
public final class MagicianSkills {
    private MagicianSkills() {
    }

    public static int addXp(Player player, ExperienceCategory category, float amount) {
        return ExperienceManager.addXp(player, category, amount);
    }

    public static int addManaXp(Player player, float amount) {
        return addXp(player, ExperienceCategory.MANA, amount);
    }
}
