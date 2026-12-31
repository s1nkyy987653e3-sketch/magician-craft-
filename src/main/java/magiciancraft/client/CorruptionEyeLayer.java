package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import magiciancraft.MagicianCraft;
import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayerParent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix4f;

/** Two small emissive quads, rather than a full-body purple recolor. */
public final class CorruptionEyeLayer<T extends Mob, M extends EntityModel<T>>
        extends RenderLayer<T, M> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/corruption_eyes.png");
    private final float eyeHeight;
    private final float eyeScale;

    public CorruptionEyeLayer(RenderLayerParent<T, M> renderer, float eyeHeight, float eyeScale) {
        super(renderer);
        this.eyeHeight = eyeHeight;
        this.eyeScale = eyeScale;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T entity,
                       float limbAngle, float limbDistance, float tickDelta,
                       float animationProgress, float headYaw, float headPitch) {
        if (!NightInvasionManager.isCorruptedVisual(entity)) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0D, eyeHeight, 0.28D * eyeScale);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entity.yBodyRot));
        VertexConsumer vertex = buffer.getBuffer(RenderType.eyes(TEXTURE));
        Matrix4f matrix = pose.last().pose();
        float size = 0.055F * eyeScale;
        addEye(vertex, matrix, -0.12F * eyeScale, size);
        addEye(vertex, matrix, 0.12F * eyeScale, size);
        pose.popPose();
    }

    private static void addEye(VertexConsumer vertex, Matrix4f matrix, float x, float size) {
        vertex.vertex(matrix, x - size, -size, 0.0F).color(0.65F, 0.08F, 1.0F, 1.0F)
                .uv(0.0F, 0.0F).uv2(15728880).endVertex();
        vertex.vertex(matrix, x + size, -size, 0.0F).color(0.65F, 0.08F, 1.0F, 1.0F)
                .uv(1.0F, 0.0F).uv2(15728880).endVertex();
        vertex.vertex(matrix, x + size, size, 0.0F).color(0.65F, 0.08F, 1.0F, 1.0F)
                .uv(1.0F, 1.0F).uv2(15728880).endVertex();
        vertex.vertex(matrix, x - size, size, 0.0F).color(0.65F, 0.08F, 1.0F, 1.0F)
                .uv(0.0F, 1.0F).uv2(15728880).endVertex();
    }
}
