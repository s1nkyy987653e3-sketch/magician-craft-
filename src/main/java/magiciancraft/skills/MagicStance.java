package magiciancraft.skills;

import java.util.Locale;

/** Player-selected magical stance. The server capability is authoritative. */
public enum MagicStance {
    MINING,
    COMBAT;

    public MagicStance toggle() {
        return this == MINING ? COMBAT : MINING;
    }

    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Safely reads saved or network state; unknown values default to MINING. */
    public static MagicStance fromId(String id) {
        if (id != null) {
            for (MagicStance stance : values()) {
                if (stance.name().equalsIgnoreCase(id) || stance.getId().equalsIgnoreCase(id)) {
                    return stance;
                }
            }
        }
        return MINING;
    }

    public static MagicStance fromOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : MINING;
    }
}
