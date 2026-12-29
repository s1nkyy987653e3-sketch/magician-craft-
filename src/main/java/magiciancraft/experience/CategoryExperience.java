package magiciancraft.experience;

/** Immutable XP/level snapshot used by NBT, packets and the client cache. */
public record CategoryExperience(float xp, int level) {
    public static final CategoryExperience EMPTY = new CategoryExperience(0.0F, 0);

    public CategoryExperience {
        if (!Float.isFinite(xp) || xp < 0.0F) {
            xp = 0.0F;
        }
        if (level < 0) {
            level = 0;
        }
    }
}
