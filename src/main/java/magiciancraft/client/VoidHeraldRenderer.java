package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.entity.VoidHeraldEntity;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Large corrupted zombie silhouette for the Void Herald boss. */
public final class VoidHeraldRenderer extends MobRenderer<VoidHeraldEntity, ZombieModel<VoidHeraldEntity>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/zombie/zombie.png");

    public VoidHeraldRenderer(EntityRendererProvider.Context context) {
        super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.7F);
        addLayer(new CorruptionEyeLayer<>(this, 2.25F, 1.8F));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidHeraldEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(VoidHeraldEntity entity, PoseStack pose, float tickDelta) {
        pose.scale(1.35F, 1.35F, 1.35F);
    }
}
