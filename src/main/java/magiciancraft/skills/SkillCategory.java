package magiciancraft.skills;

import net.minecraft.network.chat.Component;

/** Visual and logical branches of the skill tree. */
public enum SkillCategory {
    CORE("core"),
    MANA("mana"),
    CHARACTER("character"),
    COMBAT("combat"),
    MINING("mining");

    private final String translationKey;

    SkillCategory(String translationKey) {
        this.translationKey = "category.magiciancraft." + translationKey;
    }

    public Component getDisplayName() {
        return Component.translatable(translationKey);
    }
}
