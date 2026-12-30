package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import magiciancraft.MagicianCraft;
import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Client-only emissive eyes for corrupted invasion mobs. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class CorruptionEyeRenderer {
    private static final ResourceLocation EYE_TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/corruption_eyes.png");
    private static final RenderType EYE_RENDER_TYPE = RenderType.entityTranslucent(EYE_TEXTURE);
    private static final int FULL_BRIGHT = LightTexture.pack(15, 15);

    private CorruptionEyeRenderer() {
    }

    @SubscribeEvent
    @SuppressWarnings("rawtypes")
    public static void renderEyes(RenderLivingEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !NightInvasionManager.isCorruptedVisual(mob)
                || mob.isInvisible()) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        VertexConsumer consumer = buffers.getBuffer(EYE_RENDER_TYPE);
        poseStack.pushPose();
        try {
            // Post fires after the model pose is popped, leaving entity space.
            // Rotate the front-facing quads to follow the synced head yaw.
            poseStack.mulPose(Axis.YP.rotationDegrees(-mob.getYHeadRot()));
            Matrix4f matrix = poseStack.last().pose();
            Matrix3f normals = poseStack.last().normal();
            float eyeY = mob.getEyeHeight() - 0.12F;
            float eyeX = Math.max(0.12F, mob.getBbWidth() * 0.24F);
            float front = Math.max(0.25F, mob.getBbWidth() * 0.52F);
            drawEye(consumer, matrix, normals, -eyeX, eyeY, front);
            drawEye(consumer, matrix, normals, eyeX, eyeY, front);
        } finally {
            poseStack.popPose();
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch(EYE_RENDER_TYPE);
            }
        }
    }

    private static void drawEye(VertexConsumer consumer, Matrix4f matrix, Matrix3f normals,
                                float centerX, float centerY, float z) {
        float halfWidth = 0.065F;
        float halfHeight = 0.045F;
        vertex(consumer, matrix, normals, centerX - halfWidth, centerY - halfHeight, z, 0.0F, 1.0F);
        vertex(consumer, matrix, normals, centerX + halfWidth, centerY - halfHeight, z, 1.0F, 1.0F);
        vertex(consumer, matrix, normals, centerX + halfWidth, centerY + halfHeight, z, 1.0F, 0.0F);
        vertex(consumer, matrix, normals, centerX - halfWidth, centerY + halfHeight, z, 0.0F, 0.0F);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normals,
                               float x, float y, float z, float u, float v) {
        consumer.vertex(matrix, x, y, z)
                .color(190, 65, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_BRIGHT)
                .normal(normals, 0.0F, 0.0F, 1.0F)
                .endVertex();
    }
}
