package magiciancraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.math.Axis;
import magiciancraft.MagicianCraft;
import magiciancraft.entity.LightWispEntity;
import magiciancraft.entity.ManaBladeEntity;
import magiciancraft.entity.MagicianEffectEntity;
import magiciancraft.entity.ManaShieldAuraEntity;
import magiciancraft.entity.MeditationEffectEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/** Shared translucent mesh renderer for shield, Meditation, and Light Wisps. */
public final class MagicianEffectRenderer<T extends MagicianEffectEntity> extends EntityRenderer<T> {
    private static final ResourceLocation EFFECT_TEXTURE = new ResourceLocation(
            MagicianCraft.MODID, "textures/entity/mana_shield.png");
    /* entityTranslucent, unlike entityTranslucentCull, keeps both faces. */
    private static final RenderType EFFECT_RENDER_TYPE = RenderType.entityTranslucent(EFFECT_TEXTURE);
    private static final int FULL_BRIGHT = LightTexture.pack(15, 15);
    private static final List<MeshVertex> SPHERE = buildSphere(20, 10);
    private static final List<MeshVertex> HORIZONTAL_RING = buildRing(40, 1.10F, 1.22F, false);
    private static final List<MeshVertex> OUTER_HORIZONTAL_RING = buildRing(48, 1.22F, 1.30F, false);
    private static final List<MeshVertex> VERTICAL_RING = buildRing(40, 1.10F, 1.22F, true);
    private static final List<MeshVertex> OUTER_VERTICAL_RING = buildRing(48, 1.22F, 1.30F, true);
    private static final List<MeshVertex> CYAN_CRESCENT = buildCrescent();

    public MagicianEffectRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return EFFECT_TEXTURE;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (entity instanceof ManaShieldAuraEntity) {
            // First person intentionally has no shield overlay: the view stays
            // clean and unobstructed. Third person shows the world-space aura.
            if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                renderShield(poseStack, buffers);
            }
            return;
        }
        boolean oldDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean oldBlend = GL11.glGetBoolean(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        poseStack.pushPose();
        try {
            if (entity instanceof ManaBladeEntity blade) {
                poseStack.translate(0.0D, 0.35D, 0.0D);
                poseStack.mulPose(Axis.YP.rotationDegrees(blade.getYRot() + 90.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                draw(poseStack, buffers, CYAN_CRESCENT, 35, 225, 255, 155);
                poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
                draw(poseStack, buffers, CYAN_CRESCENT, 115, 245, 255, 105);
            } else if (entity instanceof LightWispEntity) {
                // A gentle hover makes the airborne orb readable without
                // changing its server-owned light-block position.
                float hover = (float) Math.sin((entity.tickCount + partialTick) * 0.08D) * 0.08F;
                poseStack.translate(0.0D, hover, 0.0D);
                // Unit sphere scaled to 0.2 gives a 0.4-block diameter.
                poseStack.scale(0.2F, 0.2F, 0.2F);
                draw(poseStack, buffers, SPHERE, 255, 210, 80, 170);
            } else if (entity instanceof MeditationEffectEntity) {
                renderMeditation(entity, partialTick, poseStack, buffers);
            }
        } finally {
            poseStack.popPose();
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch(EFFECT_RENDER_TYPE);
            }
            RenderSystem.depthMask(oldDepthMask);
            if (oldBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    /** Draws one shield sphere with translucent, no-cull, non-depth-writing state. */
    public static void renderShield(PoseStack poseStack, MultiBufferSource buffers) {
        boolean oldDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean oldBlend = GL11.glGetBoolean(GL11.GL_BLEND);
        boolean oldCull = GL11.glGetBoolean(GL11.GL_CULL_FACE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        poseStack.pushPose();
        try {
            poseStack.scale(1.9F, 1.9F, 1.9F);
            draw(poseStack, buffers, SPHERE, 35, 190, 255, 90);
        } finally {
            poseStack.popPose();
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch(EFFECT_RENDER_TYPE);
            }
            RenderSystem.depthMask(oldDepthMask);
            if (oldCull) {
                RenderSystem.enableCull();
            } else {
                RenderSystem.disableCull();
            }
            if (oldBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    /**
     * Legacy world-space shield helper for callers that explicitly need a
     * stage pass. Vertices are camera-relative because the stage matrix
     * supplies the view; no first-person HUD overlay is involved.
     */
    public static void renderShieldStage(PoseStack poseStack, Matrix4f projection,
                                         Vec3 camera, Vec3 center) {
        Matrix4f view = poseStack.last().pose();
        boolean oldDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean oldDepthTest = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);
        boolean oldBlend = GL11.glGetBoolean(GL11.GL_BLEND);
        boolean oldCull = GL11.glGetBoolean(GL11.GL_CULL_FACE);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            double centerX = center.x - camera.x;
            double centerY = center.y - camera.y;
            double centerZ = center.z - camera.z;
            for (MeshVertex vertex : SPHERE) {
                builder.vertex(centerX + vertex.x() * 1.9D,
                                centerY + vertex.y() * 1.9D,
                                centerZ + vertex.z() * 1.9D)
                        .color(35.0F / 255.0F, 190.0F / 255.0F, 1.0F, 90.0F / 255.0F)
                        .endVertex();
            }
            vertexBuffer.bind();
            vertexBuffer.upload(builder.end());
            vertexBuffer.drawWithShader(view, projection, GameRenderer.getPositionColorShader());
        } finally {
            VertexBuffer.unbind();
            vertexBuffer.close();
            RenderSystem.depthMask(oldDepthMask);
            if (oldDepthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            if (oldCull) {
                RenderSystem.enableCull();
            } else {
                RenderSystem.disableCull();
            }
            if (oldBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    private static void renderMeditation(MagicianEffectEntity entity, float partialTick,
                                         PoseStack poseStack, MultiBufferSource buffers) {
        float time = (entity.tickCount + partialTick) * 0.065F;
        poseStack.translate(0.0D, 0.55D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(time));
        draw(poseStack, buffers, HORIZONTAL_RING, 45, 220, 255, 155);
        draw(poseStack, buffers, OUTER_HORIZONTAL_RING, 82, 229, 255, 145);
        poseStack.mulPose(Axis.XP.rotation(time * 0.73F));
        draw(poseStack, buffers, VERTICAL_RING, 45, 220, 255, 145);
        poseStack.mulPose(Axis.YP.rotation(-time * 1.4F));
        draw(poseStack, buffers, OUTER_VERTICAL_RING, 82, 229, 255, 135);
        poseStack.mulPose(Axis.ZP.rotation(time * 0.51F));
        draw(poseStack, buffers, VERTICAL_RING, 115, 240, 255, 120);
    }

    private static void draw(PoseStack poseStack, MultiBufferSource buffers,
                             List<MeshVertex> vertices, int red, int green, int blue, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normals = pose.normal();
        VertexConsumer consumer = buffers.getBuffer(EFFECT_RENDER_TYPE);
        for (MeshVertex vertex : vertices) {
            consumer.vertex(matrix, vertex.x(), vertex.y(), vertex.z())
                    .color(red, green, blue, alpha)
                    .uv(vertex.u(), vertex.v())
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(FULL_BRIGHT)
                    .normal(normals, vertex.nx(), vertex.ny(), vertex.nz())
                    .endVertex();
        }
    }

    /** A tapered annular arc, drawn as translucent cyan geometry. */
    private static List<MeshVertex> buildCrescent() {
        int segments = 18;
        List<MeshVertex> vertices = new ArrayList<>(segments * 4);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (-1.15D + 2.30D * i / segments);
            float a1 = (float) (-1.15D + 2.30D * (i + 1) / segments);
            MeshVertex outer0 = crescentPoint(0.72F, a0);
            MeshVertex inner0 = crescentPoint(0.46F, a0);
            MeshVertex outer1 = crescentPoint(0.72F, a1);
            MeshVertex inner1 = crescentPoint(0.46F, a1);
            vertices.add(outer0);
            vertices.add(inner0);
            vertices.add(inner1);
            vertices.add(outer1);
        }
        return List.copyOf(vertices);
    }

    private static MeshVertex crescentPoint(float radius, float angle) {
        return new MeshVertex((float) Math.cos(angle) * radius,
                (float) Math.sin(angle) * radius, 0.0F,
                0.0F, 0.0F, 1.0F,
                angle / (float) (Math.PI * 2.0D) + 0.5F, radius);
    }

    private static List<MeshVertex> buildSphere(int longitudes, int latitudes) {
        List<MeshVertex> vertices = new ArrayList<>(longitudes * latitudes * 4);
        for (int latitude = 0; latitude < latitudes; latitude++) {
            float phi0 = (float) (Math.PI * latitude / latitudes);
            float phi1 = (float) (Math.PI * (latitude + 1) / latitudes);
            for (int longitude = 0; longitude < longitudes; longitude++) {
                float theta0 = (float) (Math.PI * 2.0D * longitude / longitudes);
                float theta1 = (float) (Math.PI * 2.0D * (longitude + 1) / longitudes);
                vertices.add(spherePoint(phi0, theta0));
                vertices.add(spherePoint(phi0, theta1));
                vertices.add(spherePoint(phi1, theta1));
                vertices.add(spherePoint(phi1, theta0));
            }
        }
        return List.copyOf(vertices);
    }

    private static MeshVertex spherePoint(float phi, float theta) {
        float sinPhi = (float) Math.sin(phi);
        float x = sinPhi * (float) Math.cos(theta);
        float y = (float) Math.cos(phi);
        float z = sinPhi * (float) Math.sin(theta);
        return new MeshVertex(x, y, z, x, y, z,
                theta / (float) (Math.PI * 2.0D), phi / (float) Math.PI);
    }

    private static List<MeshVertex> buildRing(int segments, float inner, float outer,
                                               boolean vertical) {
        List<MeshVertex> vertices = new ArrayList<>(segments * 4);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0D * i / segments);
            float a1 = (float) (Math.PI * 2.0D * (i + 1) / segments);
            vertices.add(ringPoint(inner, a0, vertical));
            vertices.add(ringPoint(outer, a0, vertical));
            vertices.add(ringPoint(outer, a1, vertical));
            vertices.add(ringPoint(inner, a1, vertical));
        }
        return List.copyOf(vertices);
    }

    private static MeshVertex ringPoint(float radius, float angle, boolean vertical) {
        float x = (float) Math.cos(angle) * radius;
        float z = (float) Math.sin(angle) * radius;
        if (vertical) {
            return new MeshVertex(x, z, 0.0F, 0.0F, 0.0F, 1.0F,
                    angle / (float) (Math.PI * 2.0D), radius);
        }
        return new MeshVertex(x, 0.0F, z, 0.0F, 1.0F, 0.0F,
                angle / (float) (Math.PI * 2.0D), radius);
    }

    private record MeshVertex(float x, float y, float z,
                              float nx, float ny, float nz, float u, float v) {
    }
}
