package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.mining.TelekineticBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.FallingBlockEntity;

/** Client-only block renderer with miniature and tier-specific Megalith scales. */
public final class TelekineticBlockRenderer<T extends FallingBlockEntity> extends EntityRenderer<T> {
    private final FallingBlockRenderer delegate;

    public TelekineticBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.delegate = new FallingBlockRenderer(context);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return delegate.getTextureLocation(entity);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        if (entity instanceof TelekineticBlockEntity telekinetic && telekinetic.isMegalith()) {
            float growth = telekinetic.getMegalithGrowth();
            boolean tierTwo = telekinetic.getMegalithTier() == 2;
            // Growth is never advanced by the renderer. The server keeps it at
            // zero while travelling and animates it only while stationary.
            float scaleX = 1.0F + growth * (tierTwo ? 4.0F : 2.0F);
            float scaleY = 1.0F + growth * (tierTwo ? 0.5F : 2.0F);
            float scaleZ = 1.0F + growth * (tierTwo ? 3.0F : 2.0F);
            poseStack.scale(scaleX, scaleY, scaleZ);
        } else if (entity instanceof TelekineticBlockEntity telekinetic) {
            float scale = telekinetic.getAnimationScale();
            poseStack.scale(scale, scale, scale);
        }
        delegate.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        poseStack.popPose();
    }
}
