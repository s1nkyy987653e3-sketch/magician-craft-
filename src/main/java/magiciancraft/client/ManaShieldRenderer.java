package magiciancraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import magiciancraft.MagicianCraft;
import magiciancraft.combat.ManaShieldManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Renders the active shield as a real translucent sphere around the local player. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ManaShieldRenderer {
    private static final ResourceLocation SHIELD_TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/mana_shield.png");
    private static final RenderType SHIELD_RENDER_TYPE = RenderType.entityTranslucentCull(SHIELD_TEXTURE);
    private static final int SPHERE_LONGITUDES = 24;
    private static final int SPHERE_LATITUDES = 12;
    private static final int SHIELD_ALPHA = 90; // approximately 0.35 opacity
    private static final List<ShieldVertex> SPHERE = buildSphere(
            SPHERE_LONGITUDES, SPHERE_LATITUDES);

    private ManaShieldRenderer() {
    }

    @SubscribeEvent
    public static void renderPlayer(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        if (player != Minecraft.getInstance().player || !ClientManaShieldData.isActive()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            // RenderPlayerEvent's pose is at the player's feet. The sphere is
            // centred on the body and uses the same authoritative radius as the
            // server-side melee/repulsion boundary.
            poseStack.translate(0.0D, player.getBbHeight() * 0.5D, 0.0D);
            float radius = (float) ManaShieldManager.SHIELD_RADIUS;
            poseStack.scale(radius, radius, radius);
            PoseStack.Pose pose = poseStack.last();
            Matrix4f matrix = pose.pose();
            Matrix3f normals = pose.normal();
            MultiBufferSource buffers = event.getMultiBufferSource();
            VertexConsumer consumer = buffers.getBuffer(SHIELD_RENDER_TYPE);
            int light = LightTexture.pack(15, 15);
            for (ShieldVertex vertex : SPHERE) {
                consumer.vertex(matrix, vertex.x(), vertex.y(), vertex.z())
                        .color(35, 190, 255, SHIELD_ALPHA)
                        .uv(vertex.u(), vertex.v())
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(normals, vertex.nx(), vertex.ny(), vertex.nz())
                        .endVertex();
            }
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch(SHIELD_RENDER_TYPE);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static List<ShieldVertex> buildSphere(int longitudes, int latitudes) {
        if (longitudes < 3 || latitudes < 2) {
            throw new IllegalArgumentException("Sphere resolution is too low");
        }
        List<ShieldVertex> vertices = new ArrayList<>(longitudes * latitudes * 4);
        for (int latitude = 0; latitude < latitudes; latitude++) {
            float phi0 = (float) (Math.PI * latitude / latitudes);
            float phi1 = (float) (Math.PI * (latitude + 1) / latitudes);
            for (int longitude = 0; longitude < longitudes; longitude++) {
                float theta0 = (float) (Math.PI * 2.0D * longitude / longitudes);
                float theta1 = (float) (Math.PI * 2.0D * (longitude + 1) / longitudes);
                // Counter-clockwise from outside: theta first, then phi.
                addQuad(vertices, phi0, phi1, theta0, theta1);
            }
        }
        return List.copyOf(vertices);
    }

    private static void addQuad(List<ShieldVertex> vertices, float phi0, float phi1,
                                float theta0, float theta1) {
        vertices.add(point(phi0, theta0));
        vertices.add(point(phi0, theta1));
        vertices.add(point(phi1, theta1));
        vertices.add(point(phi1, theta0));
    }

    private static ShieldVertex point(float phi, float theta) {
        float sinPhi = (float) Math.sin(phi);
        float x = sinPhi * (float) Math.cos(theta);
        float y = (float) Math.cos(phi);
        float z = sinPhi * (float) Math.sin(theta);
        float u = (float) (theta / (Math.PI * 2.0D));
        float v = (float) (phi / Math.PI);
        return new ShieldVertex(x, y, z, x, y, z, u, v);
    }

    private record ShieldVertex(float x, float y, float z,
                                float nx, float ny, float nz, float u, float v) {
    }
}
