package magiciancraft.pylon;

/** Data shared by the three pylon blocks without exposing client-only state. */
public enum PylonType {
    LAPIS("pylon_lapis", 12.0D, 20),
    REDSTONE("pylon_redstone", 10.0D, 50),
    IRON("pylon_iron", 14.0D, 20);

    public static final int IRON_HEALTH = 120;
    private final String id;
    private final double radius;
    private final int pulseTicks;

    PylonType(String id, double radius, int pulseTicks) {
        this.id = id;
        this.radius = radius;
        this.pulseTicks = pulseTicks;
    }

    public String id() {
        return id;
    }

    public double radius() {
        return radius;
    }

    public int pulseTicks() {
        return pulseTicks;
    }

    public static PylonType byBlockId(String id) {
        for (PylonType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }
}
