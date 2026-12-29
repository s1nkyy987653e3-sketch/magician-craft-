package magiciancraft.client.gui;

import magiciancraft.skills.SkillNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillTreeCameraTest {
    @Test
    void cursorRemainsAnchoredAtZoomLimitsAndAfterPanning() {
        SkillTreeCamera camera = new SkillTreeCamera(800, 600);
        camera.panBy(37.25D, -19.5D);
        double mouseX = 613.75D;
        double mouseY = 177.25D;
        double treeX = camera.toTreeX(mouseX);
        double treeY = camera.toTreeY(mouseY);
        double anchoredX = camera.toScreenX(treeX);
        double anchoredY = camera.toScreenY(treeY);

        camera.zoomAt(mouseX, mouseY, 1000.0D);
        assertEquals(SkillTreeCamera.MAX_ZOOM, camera.getZoom());
        assertEquals(anchoredX, camera.toScreenX(treeX), 0.05D);
        assertEquals(anchoredY, camera.toScreenY(treeY), 0.05D);

        camera.panBy(-83.5D, 41.75D);
        double pannedTreeX = camera.toTreeX(mouseX);
        double pannedTreeY = camera.toTreeY(mouseY);
        double pannedAnchorX = camera.toScreenX(pannedTreeX);
        double pannedAnchorY = camera.toScreenY(pannedTreeY);
        camera.zoomAt(mouseX, mouseY, -1000.0D);
        assertEquals(SkillTreeCamera.MIN_ZOOM, camera.getZoom());
        assertEquals(pannedAnchorX, camera.toScreenX(pannedTreeX), 0.05D);
        assertEquals(pannedAnchorY, camera.toScreenY(pannedTreeY), 0.05D);
    }

    @Test
    void everyNodeHitboxRoundTripsThroughPanAndZoomOffsets() {
        SkillTreeCamera camera = new SkillTreeCamera(800, 600);
        SkillTreeLayout layout = SkillTreeLayout.create(SkillNode.all(), SkillTreeLayout.DEFAULT_NODE_SIZE);
        List<SkillNode> nodes = SkillNode.all();

        for (int step = 0; step < 12; step++) {
            camera.panBy(step * 7.0D - 20.0D, 11.0D - step * 3.0D);
            camera.zoomAt(100.0D + step * 41.0D, 80.0D + step * 27.0D,
                    step % 3 == 0 ? 4.0D : -3.0D);
            for (SkillNode node : nodes) {
                double treeX = layout.buttonX(node) + layout.getNodeSize() / 2.0D;
                double treeY = layout.buttonY(node) + layout.getNodeSize() / 2.0D;
                double screenX = camera.toScreenX(treeX);
                double screenY = camera.toScreenY(treeY);
                assertTrue(layout.contains(node, camera.toTreeX(screenX), camera.toTreeY(screenY)),
                        node.getId() + " missed at offset " + step);
            }
        }
    }

    @Test
    void minimalistGridPositionsHaveNonOverlappingHitboxes() {
        SkillTreeLayout layout = SkillTreeLayout.create(SkillNode.all(), SkillTreeLayout.DEFAULT_NODE_SIZE);
        List<SkillNode> nodes = SkillNode.all();
        int size = layout.getNodeSize();
        for (int i = 0; i < nodes.size(); i++) {
            SkillNode first = nodes.get(i);
            int firstX = layout.buttonX(first);
            int firstY = layout.buttonY(first);
            for (int j = i + 1; j < nodes.size(); j++) {
                SkillNode second = nodes.get(j);
                int secondX = layout.buttonX(second);
                int secondY = layout.buttonY(second);
                boolean overlaps = firstX < secondX + size && firstX + size > secondX
                        && firstY < secondY + size && firstY + size > secondY;
                assertFalse(overlaps, first.getId() + " overlaps " + second.getId());
            }
        }
    }
}
