package magiciancraft.experience;

import net.minecraft.network.chat.Component;

/** The independent progression tracks, including invasion bonus Magic XP. */
public enum ExperienceCategory {
    COMBAT("combat", 0xD95555),
    MANA("mana", 0xE3C34A),
    CHARACTER("character", 0x62B5E5),
    MINING("mining", 0x9BC53D),
    MAGIC("magic", 0xA855F7);

    private final String id;
    private final int color;

    ExperienceCategory(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public int getColor() {
        return color;
    }

    public Component getDisplayName() {
        return Component.translatable("experience.magiciancraft." + id);
    }

    public static ExperienceCategory byId(String id) {
        if (id != null) {
            for (ExperienceCategory category : values()) {
                if (category.id.equalsIgnoreCase(id) || category.name().equalsIgnoreCase(id)) {
                    return category;
                }
            }
        }
        return null;
    }
}
