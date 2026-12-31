package magiciancraft.client;

import magiciancraft.entity.VoidSkullProjectile;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** Particle-backed skull renderer; the projectile itself has no item model. */
public final class VoidSkullRenderer extends EntityRenderer<VoidSkullProjectile> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/wither_skull.png");

    public VoidSkullRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidSkullProjectile entity) {
        return TEXTURE;
    }
}
