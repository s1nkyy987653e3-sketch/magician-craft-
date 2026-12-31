package magiciancraft.combo;

/** The single Apex element a player may attune to. */
public enum ApexElement {
    NONE("none"),
    WIND("apex_wind_squall"),
    WATER("apex_water_maelstrom"),
    VOID("apex_void_collapse");

    private final String nodeId;

    ApexElement(String nodeId) {
        this.nodeId = nodeId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public String getTitleKey() {
        return "skill.magiciancraft." + nodeId + ".title";
    }

    public static ApexElement fromOrdinal(int ordinal) {
        ApexElement[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NONE;
    }

    public static ApexElement fromId(String id) {
        if (id != null) {
            for (ApexElement element : values()) {
                if (element.name().equalsIgnoreCase(id) || element.nodeId.equals(id)) {
                    return element;
                }
            }
        }
        return NONE;
    }
}
