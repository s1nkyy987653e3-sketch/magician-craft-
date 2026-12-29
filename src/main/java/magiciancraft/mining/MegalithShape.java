package magiciancraft.mining;

/** Immutable footprint rules for the two Megalith forms. */
public final class MegalithShape {
    public static final int TIER_1_WIDTH = 3;
    public static final int TIER_1_DEPTH = 3;
    public static final double TIER_1_THICKNESS = 3.0D;
    public static final int TIER_2_WIDTH = 5;
    public static final int TIER_2_DEPTH = 4;
    public static final double TIER_2_THICKNESS = 1.5D;

    private final int tier;
    private final int width;
    private final int depth;
    private final double thickness;

    private MegalithShape(int tier) {
        this.tier = tier == 2 ? 2 : 1;
        this.width = this.tier == 2 ? TIER_2_WIDTH : TIER_1_WIDTH;
        this.depth = this.tier == 2 ? TIER_2_DEPTH : TIER_1_DEPTH;
        this.thickness = this.tier == 2 ? TIER_2_THICKNESS : TIER_1_THICKNESS;
    }

    public static MegalithShape forTier(int tier) {
        return new MegalithShape(tier);
    }

    public int getTier() {
        return tier;
    }

    public int getWidth() {
        return width;
    }

    public int getDepth() {
        return depth;
    }

    public double getThickness() {
        return thickness;
    }

    /** Cell offsets are centred as closely as possible on the impacted block. */
    public int getMinX() {
        return -(width / 2);
    }

    public int getMaxX() {
        return getMinX() + width - 1;
    }

    public int getMinZ() {
        return -(depth / 2);
    }

    public int getMaxZ() {
        return getMinZ() + depth - 1;
    }

    public boolean isBorder(int dx, int dz) {
        return dx == getMinX() || dx == getMaxX() || dz == getMinZ() || dz == getMaxZ();
    }

    /** Impact/stun searches include a one-block margin around the visual footprint. */
    public int getStunWidth() {
        return width + 2;
    }

    public int getStunDepth() {
        return depth + 2;
    }

    public double getStunHeight() {
        return Math.max(3.0D, thickness + 2.0D);
    }

    public double getHalfWidth() {
        return width / 2.0D;
    }

    public double getHalfDepth() {
        return depth / 2.0D;
    }
}
