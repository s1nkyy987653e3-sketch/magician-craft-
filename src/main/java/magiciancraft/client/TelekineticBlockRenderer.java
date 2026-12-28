package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.mining.TelekineticBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.world.entity.item.FallingBlockEntity;

/** Client-only block renderer with a type-specific miniature scale. */
public final class TelekineticBlockRenderer extends FallingBlockRenderer {
    public TelekineticBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(FallingBlockEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float scale = entity instanceof TelekineticBlockEntity telekinetic
                && entity.getType() == TelekineticBlockEntity.ARSENAL_TYPE.get()
                ? telekinetic.getAnimationScale() : 1.0F;
        poseStack.pushPose();
        poseStack.scale(scale, scale, scale);
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        poseStack.popPose();
    }
}
