package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.MagicianCraft;
import magiciancraft.entity.PlagueBomberEntity;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Creeper silhouette with a dark plague texture and a visible custom fuse swell. */
public final class PlagueBomberRenderer extends MobRenderer<PlagueBomberEntity, CreeperModel<PlagueBomberEntity>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/corrupted_bomber.png");

    public PlagueBomberRenderer(EntityRendererProvider.Context context) {
        super(context, new CreeperModel<>(context.bakeLayer(ModelLayers.CREEPER)), 0.45F);
        addLayer(new CorruptionEyeLayer<>(this, 1.05F, 0.75F));
    }

    @Override
    public ResourceLocation getTextureLocation(PlagueBomberEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(PlagueBomberEntity entity, PoseStack pose, float tickDelta) {
        float swell = 1.0F + entity.getFuseProgress(tickDelta) * 0.18F;
        pose.scale(swell, swell, swell);
    }
}
