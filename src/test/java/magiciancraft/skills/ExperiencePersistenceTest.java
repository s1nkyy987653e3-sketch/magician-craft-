package magiciancraft.skills;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperiencePersistenceTest {
    @Test
    void providerRoundTripsSkillsPointsAndCategoryExperience() {
        CompoundTag input = new CompoundTag();
        ListTag ids = new ListTag();
        ids.add(StringTag.valueOf("root"));
        ids.add(StringTag.valueOf("mana_root"));
        input.put("UnlockedSkills", ids);
        input.putInt("SkillPoints", 4);
        CompoundTag experience = new CompoundTag();
        CompoundTag combat = new CompoundTag();
        combat.putFloat("Xp", 75.5F);
        combat.putInt("Level", 2);
        experience.put("combat", combat);
        CompoundTag mining = new CompoundTag();
        mining.putFloat("Xp", 12.0F);
        mining.putInt("Level", 1);
        experience.put("mining", mining);
        input.put("CategoryExperience", experience);

        SkillCapabilityProvider provider = new SkillCapabilityProvider();
        provider.deserializeNBT(input);
        CompoundTag saved = provider.serializeNBT();
        assertTrue(saved.get("UnlockedSkills") instanceof ListTag);
        ListTag savedIds = (ListTag) saved.get("UnlockedSkills");
        assertTrue(savedIds.get(0) instanceof StringTag);
        assertEquals(4, saved.getInt("SkillPoints"));

        SkillCapabilityProvider loadedProvider = new SkillCapabilityProvider();
        loadedProvider.deserializeNBT(saved);
        CompoundTag loaded = loadedProvider.serializeNBT();
        assertEquals(4, loaded.getInt("SkillPoints"));
        CompoundTag loadedExperience = loaded.getCompound("CategoryExperience");
        assertEquals(75.5F, loadedExperience.getCompound("combat").getFloat("Xp"), 0.0001F);
        assertEquals(2, loadedExperience.getCompound("combat").getInt("Level"));
        assertEquals(12.0F, loadedExperience.getCompound("mining").getFloat("Xp"), 0.0001F);
        assertEquals(1, loadedExperience.getCompound("mining").getInt("Level"));
    }

    @Test
    void allCategoriesSurviveDataCopyAndNbtRoundTrip() {
        SkillDataImpl original = new SkillDataImpl();
        for (ExperienceCategory category : ExperienceCategory.values()) {
            original.setProgress(category, new CategoryExperience(10.0F + category.ordinal(), category.ordinal()));
        }
        original.addPoints(6);

        SkillDataImpl loaded = new SkillDataImpl();
        loaded.deserializeNBT(original.serializeNBT());
        SkillDataImpl copied = new SkillDataImpl();
        copied.copyFrom(loaded);

        assertEquals(6, copied.getSkillPoints());
        for (ExperienceCategory category : ExperienceCategory.values()) {
            assertEquals(original.getProgress(category), copied.getProgress(category));
        }
    }

    @Test
    void xpCurveStartsAtOneHundredAndGrowsByFifty() {
        assertEquals(100, ExperienceManager.xpNeeded(0));
        assertEquals(150, ExperienceManager.xpNeeded(1));
        assertEquals(200, ExperienceManager.xpNeeded(2));
    }
}
