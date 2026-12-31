package magiciancraft.client;

import magiciancraft.entity.VoidFlyer;
import net.minecraft.client.model.PhantomModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Vanilla Phantom model with a purple corruption-eye overlay. */
public final class VoidFlyerRenderer extends MobRenderer<VoidFlyer, PhantomModel<VoidFlyer>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/phantom.png");

    public VoidFlyerRenderer(EntityRendererProvider.Context context) {
        super(context, new PhantomModel<>(context.bakeLayer(ModelLayers.PHANTOM)), 0.45F);
        addLayer(new CorruptionEyeLayer<>(this, 0.25F, 0.7F));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidFlyer entity) {
        return TEXTURE;
    }
}
