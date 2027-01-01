package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.combo.ApexElement;
import magiciancraft.network.S2CCompleteApexCinematicPacket;
import magiciancraft.network.S2CStartApexCinematicPacket;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only temporary third-person camera and input lock for an Apex sequence. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ClientApexCinematic {
    private static final int FAILSAFE_TICKS = 85;

    private static boolean active;
    private static boolean cameraChanged;
    private static CameraType previousCameraType = CameraType.FIRST_PERSON;
    private static int playerId = -1;
    private static ApexElement apexType = ApexElement.NONE;
    private static int[] targetIds = new int[0];
    private static int ticks;
    private static ResourceKey<Level> dimension;
    private static float lockedYaw;
    private static float lockedPitch;

    private ClientApexCinematic() {
    }

    public static synchronized void start(S2CStartApexCinematicPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || minecraft.player == null
                || packet.getPlayerId() != minecraft.player.getId()) {
            return;
        }
        if (!active) {
            previousCameraType = minecraft.options.getCameraType();
            cameraChanged = true;
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        active = true;
        playerId = packet.getPlayerId();
        apexType = packet.getApexType();
        targetIds = packet.getTargetIds();
        ticks = 0;
        dimension = minecraft.player.level().dimension();
        lockedYaw = minecraft.player.getYRot();
        lockedPitch = minecraft.player.getXRot();
        minecraft.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        minecraft.player.setSprinting(false);
    }

    public static synchronized void complete(S2CCompleteApexCinematicPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (packet == null || !active || minecraft.player == null) {
            return;
        }
        // Keep the entity-id check even though packets are owner-only: a stale
        // or spoofed packet must never restore another player's camera.
        if (packet.getPlayerId() == minecraft.player.getId()) {
            clear();
        }
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            lockCameraAndLook();
        } else {
            tick();
        }
    }

    /** Reasserts the cinematic camera and look angles on both sides of the tick. */
    public static synchronized void lockCameraAndLook() {
        if (!isLocalActive()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        minecraft.player.setYRot(lockedYaw);
        minecraft.player.setXRot(lockedPitch);
        minecraft.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        minecraft.player.setSprinting(false);
    }

    /** Called once per client tick; also covers a lost completion packet. */
    public static synchronized void tick() {
        if (!active) {
            return;
        }
        lockCameraAndLook();
        Minecraft minecraft = Minecraft.getInstance();
        ticks++;
        if (minecraft.player == null || !minecraft.player.isAlive()
                || ticks >= FAILSAFE_TICKS
                || (dimension != null && !dimension.equals(minecraft.player.level().dimension()))) {
            clear();
        }
    }

    @SubscribeEvent
    public static void movementInput(MovementInputUpdateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isLocalActive() || event.getEntity() != minecraft.player) {
            return;
        }
        Input input = event.getInput();
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    public static synchronized boolean isLocalActive() {
        Minecraft minecraft = Minecraft.getInstance();
        return active && minecraft.player != null && minecraft.player.getId() == playerId
                && minecraft.player.isAlive();
    }

    public static synchronized boolean isActive() {
        return active;
    }

    public static synchronized ApexElement getApexType() {
        return apexType;
    }

    public static synchronized int[] getTargetIds() {
        return targetIds.clone();
    }

    public static synchronized int getTicks() {
        return ticks;
    }

    public static synchronized void clear() {
        Minecraft minecraft = Minecraft.getInstance();
        if (cameraChanged && minecraft.options != null) {
            minecraft.options.setCameraType(previousCameraType);
        }
        active = false;
        cameraChanged = false;
        playerId = -1;
        apexType = ApexElement.NONE;
        targetIds = new int[0];
        ticks = 0;
        dimension = null;
        lockedYaw = 0.0F;
        lockedPitch = 0.0F;
    }
}
