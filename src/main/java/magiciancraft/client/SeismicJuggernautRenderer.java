package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import magiciancraft.entity.SeismicJuggernaut;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Vanilla zombie model with a heavy silhouette and corruption eyes. */
public final class SeismicJuggernautRenderer extends MobRenderer<SeismicJuggernaut, ZombieModel<SeismicJuggernaut>> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/zombie/zombie.png");

    public SeismicJuggernautRenderer(EntityRendererProvider.Context context) {
        super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.55F);
        addLayer(new CorruptionEyeLayer<>(this, 1.55F, 1.0F));
    }

    @Override
    public ResourceLocation getTextureLocation(SeismicJuggernaut entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(SeismicJuggernaut entity, PoseStack pose, float tickDelta) {
        pose.scale(1.25F, 1.25F, 1.25F);
    }
}
