package magiciancraft.client.gui;

/** Pure geometry shared by the hold wheel and the editor. */
public final class RadialWheelGeometry {
    public static final double INNER_RADIUS = 48.0D;
    public static final double OUTER_RADIUS = 112.0D;
    public static final double SLOT_ORBIT = 82.0D;
    public static final double SLOT_RADIUS = 25.0D;

    private RadialWheelGeometry() {
    }

    /** Returns a clockwise slot starting at north, or -1 for the neutral center/outside. */
    public static int slotAt(double cursorX, double cursorY, double centerX, double centerY) {
        double dx = cursorX - centerX;
        double dy = cursorY - centerY;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance < INNER_RADIUS || distance > OUTER_RADIUS) {
            return -1;
        }
        double angle = Math.atan2(dy, dx) + Math.PI / 2.0D;
        return Math.floorMod((int) Math.round(angle / (Math.PI / 4.0D)), 8);
    }

    public static double slotCenterX(int slot, double centerX) {
        double angle = -Math.PI / 2.0D + slot * Math.PI / 4.0D;
        return centerX + Math.cos(angle) * SLOT_ORBIT;
    }

    public static double slotCenterY(int slot, double centerY) {
        double angle = -Math.PI / 2.0D + slot * Math.PI / 4.0D;
        return centerY + Math.sin(angle) * SLOT_ORBIT;
    }
}
