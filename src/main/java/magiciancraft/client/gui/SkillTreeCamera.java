package magiciancraft.client.gui;

/**
 * Screen-to-tree transform shared by rendering, hover, and click handling.
 *
 * <p>The camera deliberately has no Minecraft dependency so its cursor anchoring
 * and hitbox round trips can be regression-tested on the JVM.</p>
 */
public final class SkillTreeCamera {
    public static final double MIN_ZOOM = 0.5D;
    public static final double MAX_ZOOM = 2.0D;

    private int viewportWidth;
    private int viewportHeight;
    private double panX;
    private double panY;
    private double zoom = 1.0D;

    public SkillTreeCamera(int viewportWidth, int viewportHeight) {
        resize(viewportWidth, viewportHeight);
    }

    /** Changes the viewport without resetting the user's pan or zoom. */
    public void resize(int width, int height) {
        this.viewportWidth = Math.max(0, width);
        this.viewportHeight = Math.max(0, height);
    }

    public float toTreeX(double screenX) {
        return (float) treeX(screenX);
    }

    public float toTreeY(double screenY) {
        return (float) treeY(screenY);
    }

    public double toScreenX(double treeX) {
        return viewportWidth / 2.0D + panX + treeX * zoom;
    }

    public double toScreenY(double treeY) {
        return viewportHeight / 2.0D + panY + treeY * zoom;
    }

    public double getOffsetX() {
        return viewportWidth / 2.0D + panX;
    }

    public double getOffsetY() {
        return viewportHeight / 2.0D + panY;
    }

    public double getPanX() {
        return panX;
    }

    public double getPanY() {
        return panY;
    }

    public double getZoom() {
        return zoom;
    }

    public void panBy(double dx, double dy) {
        panX += dx;
        panY += dy;
    }

    /** Zooms around the cursor, including when a zoom limit is reached. */
    public void zoomAt(double screenX, double screenY, double delta) {
        double treeX = treeX(screenX);
        double treeY = treeY(screenY);
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + delta * 0.1D));
        panX = screenX - viewportWidth / 2.0D - treeX * zoom;
        panY = screenY - viewportHeight / 2.0D - treeY * zoom;
    }

    private double treeX(double screenX) {
        return (screenX - viewportWidth / 2.0D - panX) / zoom;
    }

    private double treeY(double screenY) {
        return (screenY - viewportHeight / 2.0D - panY) / zoom;
    }
}
