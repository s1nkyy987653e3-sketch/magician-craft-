package magiciancraft.pylon;

import java.util.Set;

/** Pure server-side rules for pylon access and the local network limit. */
public final class PylonRules {
    public static final String ARCHITECTURE_ID = "mining_architecture";
    public static final int MAX_ACTIVE_PER_TERRITORY = 2;
    public static final double TERRITORY_RADIUS = 48.0D;
    public static final String OVERLOAD_WARNING =
            "[Pylon Network Overloaded! Max 2 active pylons nearby]";

    private PylonRules() {
    }

    public static boolean hasArchitecture(Set<String> unlocked) {
        return unlocked != null && unlocked.contains(ARCHITECTURE_ID);
    }

    public static boolean canActivate(Set<String> unlocked, int activeNearby) {
        return hasArchitecture(unlocked) && activeNearby < MAX_ACTIVE_PER_TERRITORY;
    }

    public static boolean withinTerritory(double firstX, double firstZ,
                                          double secondX, double secondZ) {
        double dx = firstX - secondX;
        double dz = firstZ - secondZ;
        return dx * dx + dz * dz <= TERRITORY_RADIUS * TERRITORY_RADIUS;
    }

    public static int activeCount(Iterable<Boolean> states) {
        int count = 0;
        for (Boolean state : states) {
            if (Boolean.TRUE.equals(state)) {
                count++;
            }
        }
        return count;
    }
}
