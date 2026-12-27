package magiciancraft.client;

import magiciancraft.skills.SkillNode;
import magiciancraft.skills.SkillTree;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Client-side snapshot used by screens; never authoritative for unlocks. */
public final class ClientSkillData {
    private static Set<String> unlockedSkills = Set.of(SkillTree.ROOT_ID);
    private static int skillPoints;

    private ClientSkillData() {
    }

    public static synchronized void update(Collection<String> ids, int points) {
        Set<String> copy = new HashSet<>();
        copy.add(SkillTree.ROOT_ID);
        for (String id : ids) {
            if (SkillNode.byId(id) != null) {
                copy.add(id);
            }
        }
        unlockedSkills = Set.copyOf(copy);
        skillPoints = Math.max(0, points);
    }

    public static synchronized Set<String> getUnlockedSkills() {
        return Set.copyOf(unlockedSkills);
    }

    public static synchronized int getSkillPoints() {
        return skillPoints;
    }

    public static synchronized void clear() {
        unlockedSkills = Set.of(SkillTree.ROOT_ID);
        skillPoints = 0;
    }
}
