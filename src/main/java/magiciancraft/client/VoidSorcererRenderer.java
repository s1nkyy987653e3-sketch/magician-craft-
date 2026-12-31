package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.VoidSorcererEntity;
import net.minecraft.client.model.WitchModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Witch-style robes, purple corruption eyes, and the entity's orbiting orb particles. */
public final class VoidSorcererRenderer extends MobRenderer<VoidSorcererEntity, WitchModel<VoidSorcererEntity>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/corrupted_sorcerer.png");

    public VoidSorcererRenderer(EntityRendererProvider.Context context) {
        super(context, new WitchModel<>(context.bakeLayer(ModelLayers.WITCH)), 0.45F);
        addLayer(new CorruptionEyeLayer<>(this, 1.65F, 0.85F));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidSorcererEntity entity) {
        return TEXTURE;
    }
}
