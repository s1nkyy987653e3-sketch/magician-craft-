package magiciancraft.combat;

import java.util.Set;

/** Fixed levitation, slam, incineration ordering with ineligible abilities skipped. */
public final class CombatAbilityCycle {
    public enum Ability {
        LEVITATION,
        SLAM,
        INCINERATION
    }

    private CombatAbilityCycle() {
    }

    /** Selects the next eligible ability at or after the persisted cycle index. */
    public static Ability select(int cycle, Set<Ability> eligible) {
        if (eligible == null || eligible.isEmpty()) {
            return null;
        }
        Ability[] abilities = Ability.values();
        int start = Math.floorMod(cycle, abilities.length);
        for (int offset = 0; offset < abilities.length; offset++) {
            Ability candidate = abilities[(start + offset) % abilities.length];
            if (eligible.contains(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** Returns the cycle index immediately following a successfully used ability. */
    public static int next(Ability ability) {
        return (ability.ordinal() + 1) % Ability.values().length;
    }
}
