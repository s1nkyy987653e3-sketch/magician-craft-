package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.network.CombatVisualS2CPacket;
import magiciancraft.network.MiningVisualS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only camera shake and focal punch driven by visual packets. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ClientCameraEffects {
    private static int shakeTicks;
    private static int shakeDuration = 1;
    private static float shakeStrength;
    private static int fovTicks;
    private static int fovDuration = 1;
    private static float fovStrength;
    private static int animationTick;
    private static int frostTicks;
    private static int frostDuration = 60;

    private ClientCameraEffects() {
    }

    /** Called only by the client network handler installed during client setup. */
    public static void receive(CombatVisualS2CPacket packet) {
        if (packet == null || Minecraft.getInstance().player == null) {
            return;
        }
        int shake;
        int fov;
        float shakeAmount;
        float fovAmount;
        switch (packet.getKind()) {
            case LEVITATION_START -> {
                shake = 8;
                fov = 10;
                shakeAmount = 0.25F * packet.getStrength();
                fovAmount = 0.35F * packet.getStrength();
            }
            case LEVITATION_IMPACT -> {
                shake = 12;
                fov = 12;
                shakeAmount = 0.65F * packet.getStrength();
                fovAmount = 0.65F * packet.getStrength();
            }
            case LEVITATION_DEATH -> {
                shake = 10;
                fov = 10;
                shakeAmount = 0.5F * packet.getStrength();
                fovAmount = 0.45F * packet.getStrength();
            }
            case SLAM_IMPACT -> {
                shake = 14;
                fov = 12;
                shakeAmount = 0.8F * packet.getStrength();
                fovAmount = 0.8F * packet.getStrength();
            }
            case INCINERATION -> {
                shake = 7;
                fov = 8;
                shakeAmount = 0.35F * packet.getStrength();
                fovAmount = 0.3F * packet.getStrength();
            }
            case FROST_NOVA -> {
                frostDuration = 60;
                frostTicks = frostDuration;
                shake = 8;
                fov = 5;
                shakeAmount = 0.18F * packet.getStrength();
                fovAmount = 0.12F * packet.getStrength();
            }
            default -> {
                return;
            }
        }
        shakeTicks = shake;
        shakeDuration = shake;
        shakeStrength = shakeAmount;
        fovTicks = fov;
        fovDuration = fov;
        fovStrength = fovAmount;
        animationTick = 0;
    }

    /** Receives mining-only camera cues without touching server entity state. */
    public static void receiveMining(MiningVisualS2CPacket packet) {
        if (packet == null || Minecraft.getInstance().player == null) {
            return;
        }
        int shake;
        int fov;
        float shakeAmount;
        float fovAmount;
        switch (packet.getKind()) {
            case TITAN_SLAM -> {
                shake = 8;
                fov = 6;
                shakeAmount = 0.25F * packet.getStrength();
                fovAmount = 0.25F * packet.getStrength();
            }
            case QUARRY_IMPACT -> {
                shake = 12;
                fov = 8;
                shakeAmount = 0.55F * packet.getStrength();
                fovAmount = 0.45F * packet.getStrength();
            }
            case MEGALITH_IMPACT -> {
                shake = 24;
                fov = 16;
                shakeAmount = 1.0F * packet.getStrength();
                fovAmount = 0.8F * packet.getStrength();
            }
            default -> {
                return;
            }
        }
        shakeTicks = shake;
        shakeDuration = Math.max(1, shake);
        shakeStrength = shakeAmount;
        fovTicks = fov;
        fovDuration = Math.max(1, fov);
        fovStrength = fovAmount;
        animationTick = 0;
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        animationTick++;
        if (shakeTicks > 0) {
            shakeTicks--;
        }
        if (fovTicks > 0) {
            fovTicks--;
        }
        if (frostTicks > 0) {
            frostTicks--;
        }
    }

    public static int getFrostTicks() {
        return frostTicks;
    }

    public static int getFrostDuration() {
        return Math.max(1, frostDuration);
    }

    @SubscribeEvent
    public static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakeTicks <= 0 || event.getCamera() == null) {
            return;
        }
        float decay = shakeTicks / (float) shakeDuration;
        float wave = (float) Math.sin(animationTick * 1.9D) * shakeStrength * decay;
        float vertical = (float) Math.cos(animationTick * 1.3D) * shakeStrength * decay;
        event.setYaw(event.getYaw() + wave * 0.025F);
        event.setPitch(event.getPitch() + vertical * 0.015F);
        event.setRoll(event.getRoll() + wave * 0.04F);
    }

    @SubscribeEvent
    public static void focalPunch(ComputeFovModifierEvent event) {
        if (fovTicks <= 0 || event.getPlayer() != Minecraft.getInstance().player) {
            return;
        }
        float decay = fovTicks / (float) fovDuration;
        float punch = fovStrength * decay * 0.08F;
        event.setNewFovModifier(event.getNewFovModifier() * (1.0F + punch));
    }

    public static void clear() {
        shakeTicks = 0;
        fovTicks = 0;
        shakeStrength = 0.0F;
        fovStrength = 0.0F;
        animationTick = 0;
        frostTicks = 0;
        frostDuration = 60;
    }
}
