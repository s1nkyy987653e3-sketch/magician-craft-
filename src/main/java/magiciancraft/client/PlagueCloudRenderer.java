package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.entity.PlagueCloudEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** The cloud's own particle tick supplies the visual; no mesh is necessary. */
public final class PlagueCloudRenderer extends EntityRenderer<PlagueCloudEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/particle/general.png");

    public PlagueCloudRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(PlagueCloudEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlagueCloudEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        // AreaEffectCloud emits its configured particles during client tick.
    }
}
