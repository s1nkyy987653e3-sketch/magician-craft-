package magiciancraft.skills;

import magiciancraft.experience.CategoryExperience;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperiencePersistenceTest {
    @Test
    void providerRoundTripsSkillsPointsAndCategoryExperience() {
        SkillCapabilityProvider provider = new SkillCapabilityProvider();
        SkillData data = provider.getCapability(SkillCapabilities.SKILLS_CAPABILITY, null).orElse(null);
        assertNotNull(data);
        data.unlock(SkillNode.MANA_ROOT.getId());
        data.addPoints(4);
        data.setProgress(ExperienceCategory.COMBAT, new CategoryExperience(75.5F, 2));
        data.setProgress(ExperienceCategory.MINING, new CategoryExperience(12.0F, 1));

        CompoundTag saved = provider.serializeNBT();
        assertTrue(saved.get("UnlockedSkills") instanceof ListTag);
        ListTag ids = (ListTag) saved.get("UnlockedSkills");
        assertTrue(ids.get(0) instanceof StringTag);

        SkillCapabilityProvider loadedProvider = new SkillCapabilityProvider();
        loadedProvider.deserializeNBT(saved);
        SkillData loaded = loadedProvider.getCapability(SkillCapabilities.SKILLS_CAPABILITY, null).orElse(null);
        assertNotNull(loaded);
        assertEquals(4, loaded.getSkillPoints());
        assertTrue(loaded.isUnlocked(SkillNode.MANA_ROOT.getId()));
        assertEquals(new CategoryExperience(75.5F, 2), loaded.getProgress(ExperienceCategory.COMBAT));
        assertEquals(new CategoryExperience(12.0F, 1), loaded.getProgress(ExperienceCategory.MINING));
    }

    @Test
    void xpCurveStartsAtOneHundredAndGrowsByFifty() {
        assertEquals(100, ExperienceManager.xpNeeded(0));
        assertEquals(150, ExperienceManager.xpNeeded(1));
        assertEquals(200, ExperienceManager.xpNeeded(2));
    }
}
