package magiciancraft.client.gui;

import magiciancraft.skills.SkillNode;

/** Converts the sketch's virtual-pixel node positions into button bounds. */
public final class SkillTreeLayout {
    public static final int DEFAULT_NODE_SIZE = 18;

    private final int nodeSize;
    private final float centerX;
    private final float centerY;

    private SkillTreeLayout(int nodeSize, float centerX, float centerY) {
        this.nodeSize = nodeSize;
        this.centerX = centerX;
        this.centerY = centerY;
    }

    public static SkillTreeLayout create(Iterable<SkillNode> nodes, int nodeSize) {
        if (nodeSize <= 0) {
            throw new IllegalArgumentException("Node size must be positive");
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        boolean empty = true;
        for (SkillNode node : nodes) {
            empty = false;
            minX = Math.min(minX, node.getX());
            maxX = Math.max(maxX, node.getX());
            minY = Math.min(minY, node.getY());
            maxY = Math.max(maxY, node.getY());
        }
        if (empty) {
            return new SkillTreeLayout(nodeSize, 0.0F, 0.0F);
        }
        // Centre the complete tree in virtual space; pan and zoom remain independent.
        float centerX = -((minX + maxX) / 2.0F);
        float centerY = -((minY + maxY) / 2.0F);
        return new SkillTreeLayout(nodeSize, centerX, centerY);
    }

    public int getNodeSize() {
        return nodeSize;
    }

    public int buttonX(SkillNode node) {
        return Math.round(centerX + node.getX()) - nodeSize / 2;
    }

    public int buttonY(SkillNode node) {
        return Math.round(centerY + node.getY()) - nodeSize / 2;
    }

    public boolean contains(SkillNode node, float treeX, float treeY) {
        return contains(buttonX(node), buttonY(node), nodeSize, nodeSize, treeX, treeY);
    }

    /** Uses the actual button bounds for both rendering and inverse mouse input. */
    public static boolean contains(int x, int y, int width, int height, float treeX, float treeY) {
        return treeX >= x && treeX < x + width && treeY >= y && treeY < y + height;
    }
}
