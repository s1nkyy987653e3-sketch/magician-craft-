package magiciancraft.client;

import magiciancraft.entity.VoidSnatcherEntity;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Renderer for the high-tier Void Snatcher invasion mob. */
public final class VoidSnatcherRenderer extends MobRenderer<VoidSnatcherEntity, ZombieModel<VoidSnatcherEntity>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/zombie/zombie_villager.png");

    public VoidSnatcherRenderer(EntityRendererProvider.Context context) {
        super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5F);
        addLayer(new CorruptionEyeLayer<>(this, 1.75F, 1.15F));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidSnatcherEntity entity) {
        return TEXTURE;
    }
}
