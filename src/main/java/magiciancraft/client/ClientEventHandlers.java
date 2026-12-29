package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.client.gui.RadialMenuEditorScreen;
import magiciancraft.client.gui.RadialWheelScreen;
import magiciancraft.client.gui.SkillTreeScreen;
import magiciancraft.network.CastAbilityKeyC2SPacket;
import magiciancraft.network.CastManaShieldC2SPacket;
import magiciancraft.network.DoubleJumpC2SPacket;
import magiciancraft.network.FireArsenalC2SPacket;
import magiciancraft.network.MeditationC2SPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.ToggleManaModeC2SPacket;
import magiciancraft.network.ToggleMagicStanceC2SPacket;
import magiciancraft.skills.RadialAbility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.client.gui.widget.ExtendedButton;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Client-only screen injection and snapshot cleanup. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID, value = Dist.CLIENT)
public final class ClientEventHandlers {
    private static final int MEDITATION_HOLD_TICKS = 5;
    private static boolean radialKeyDown;
    private static boolean manaKeyDown;
    private static int manaHoldTicks;
    private static boolean manaPressValid;
    private static boolean stanceToggleOnRelease;
    private static boolean meditationIntentActive;
    private static boolean jumpKeyDown;
    private static boolean jumpStartedOnGround;
    private static Boolean previousPlayerOnGround;
    private static final Map<Integer, Boolean> ABILITY_KEYS_DOWN = new HashMap<>();
    private static RadialWheelScreen activeWheel;

    private ClientEventHandlers() {
    }

    @SubscribeEvent
    public static void inventoryInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen inventory)) {
            return;
        }
        // Vanilla inventory is 176 x 166. Put a vanilla-style button in its free top-right corner.
        int inventoryX = (event.getScreen().width - 176) / 2;
        int inventoryY = (event.getScreen().height - 166) / 2;
        ExtendedButton button = new ExtendedButton(
                inventoryX + 176 - 24, inventoryY + 4, 20, 20,
                Component.literal("S"),
                pressed -> Minecraft.getInstance().setScreen(new SkillTreeScreen(inventory)));
        event.addListener(button);
    }

    @SubscribeEvent
    public static void leftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && minecraft.player != null && minecraft.getConnection() != null) {
            // This Forge event is client-only. Block and entity attacks use
            // their server events; empty air needs this explicit intent.
            SkillNetwork.channel().sendToServer(new FireArsenalC2SPacket());
        }
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        updateManaAndMeditationInput(minecraft);
        while (ClientKeyBindings.MANA_SHIELD.consumeClick()) {
            if (canSendGameplayInput(minecraft)) {
                SkillNetwork.channel().sendToServer(new CastManaShieldC2SPacket());
            }
        }
        updateRadialInput(minecraft);
        updateCharacterInput(minecraft);
        updateMegalithOutline(minecraft);
    }

    /**
     * R is deliberately shared by two gestures: a short tap toggles Mana Mode
     * (or stance with Shift), while a hold channels Meditation. No packet is
     * sent on the initial press, so one physical press cannot perform both.
     */
    private static void updateManaAndMeditationInput(Minecraft minecraft) {
        boolean down = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_R);
        boolean connected = minecraft.player != null && minecraft.getConnection() != null;
        boolean gameplay = canSendGameplayInput(minecraft);
        if (down != manaKeyDown) {
            manaKeyDown = down;
            manaHoldTicks = 0;
            if (down) {
                // A press which began in a screen is not a gameplay tap, even
                // if the screen closes before the physical key is released.
                manaPressValid = gameplay && connected && minecraft.player != null;
                stanceToggleOnRelease = minecraft.player != null
                        && minecraft.player.isShiftKeyDown();
            } else {
                boolean cancelMeditation = connected && meditationIntentActive;
                boolean toggle = manaPressValid && connected && gameplay && minecraft.player != null;
                boolean toggleStance = stanceToggleOnRelease;
                if (cancelMeditation) {
                    SkillNetwork.channel().sendToServer(new MeditationC2SPacket(
                            MeditationC2SPacket.Action.CANCEL));
                } else if (toggle) {
                    if (toggleStance) {
                        SkillNetwork.channel().sendToServer(new ToggleMagicStanceC2SPacket());
                    } else {
                        SkillNetwork.channel().sendToServer(new ToggleManaModeC2SPacket());
                    }
                }
                meditationIntentActive = false;
                manaPressValid = false;
                stanceToggleOnRelease = false;
            }
            return;
        }
        if (!down) {
            return;
        }
        if (!gameplay) {
            manaHoldTicks = 0;
            manaPressValid = false;
            if (meditationIntentActive && connected) {
                SkillNetwork.channel().sendToServer(new MeditationC2SPacket(
                        MeditationC2SPacket.Action.CANCEL));
                meditationIntentActive = false;
            }
            return;
        }
        if (!manaPressValid || meditationIntentActive || stanceToggleOnRelease
                || minecraft.player.isShiftKeyDown()
                || !ClientSkillData.isAbilityUnlocked(RadialAbility.MEDITATION)) {
            manaHoldTicks = 0;
            return;
        }
        manaHoldTicks++;
        if (manaHoldTicks >= MEDITATION_HOLD_TICKS) {
            SkillNetwork.channel().sendToServer(new MeditationC2SPacket(
                    MeditationC2SPacket.Action.START));
            meditationIntentActive = true;
        }
    }

    private static void updateMegalithOutline(Minecraft minecraft) {
        if (minecraft.level == null || !ClientMegalithData.isActive()
                || ClientMegalithData.getPhase() != magiciancraft.network.MegalithTargetS2CPacket.Phase.HOLDING) {
            return;
        }
        BlockPos center = ClientMegalithData.getLandingPos();
        if (center == null) {
            return;
        }
        double y = center.getY() + 1.05D;
        magiciancraft.mining.MegalithShape shape =
                magiciancraft.mining.MegalithShape.forTier(ClientMegalithData.getTier());
        for (int x = shape.getMinX(); x <= shape.getMaxX(); x++) {
            for (int z = shape.getMinZ(); z <= shape.getMaxZ(); z++) {
                if (!shape.isBorder(x, z)) {
                    continue;
                }
                minecraft.level.addParticle(ParticleTypes.END_ROD,
                        center.getX() + x + 0.5D, y, center.getZ() + z + 0.5D,
                        0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static void updateCharacterInput(Minecraft minecraft) {
        Map<String, Integer> keybinds = ClientSkillData.getAbilityKeybinds();
        boolean spaceBoundToCombat = keybinds.entrySet().stream().anyMatch(entry ->
                entry.getValue() == GLFW.GLFW_KEY_SPACE
                        && RadialAbility.byId(entry.getKey()) != null
                        && RadialAbility.byId(entry.getKey()).getStance()
                        == magiciancraft.skills.MagicStance.COMBAT);
        boolean jumpDown = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE);
        boolean onGround = minecraft.player != null && minecraft.player.onGround();
        boolean jumpPressed = jumpDown && !jumpKeyDown;
        if (jumpDown != jumpKeyDown) {
            if (jumpDown) {
                // Use the previous tick as well as the current one: vanilla may
                // already have left the ground by the time this client tick runs.
                jumpStartedOnGround = onGround
                        || (previousPlayerOnGround != null && previousPlayerOnGround);
            } else {
                jumpStartedOnGround = false;
            }
            jumpKeyDown = jumpDown;
        }
        boolean doubleJumpAvailable = minecraft.player != null && !jumpStartedOnGround
                && !minecraft.player.onGround() && !minecraft.player.isInWater()
                && !minecraft.player.onClimbable()
                && ClientSkillData.getMagicStance() == magiciancraft.skills.MagicStance.COMBAT
                && ClientSkillData.isAbilityUnlocked(RadialAbility.DOUBLE_JUMP);
        // A Combat-stance binding owns Space and sends exactly one intent.
        // The first ground jump never sends a Double Jump intent, including
        // when Space itself is bound to Double Jump.
        if (jumpPressed && !spaceBoundToCombat && doubleJumpAvailable && canSendGameplayInput(minecraft)) {
            SkillNetwork.channel().sendToServer(new DoubleJumpC2SPacket());
        }
        Set<Integer> boundKeys = new HashSet<>();
        for (Map.Entry<String, Integer> entry : keybinds.entrySet()) {
            int keyCode = entry.getValue();
            RadialAbility ability = RadialAbility.byId(entry.getKey());
            if (keyCode <= 0 || ability == null) {
                continue;
            }
            // R belongs to the tap/hold Mana Mode and Meditation gesture.
            if (keyCode == GLFW.GLFW_KEY_R) {
                continue;
            }
            boundKeys.add(keyCode);
            boolean down = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), keyCode);
            boolean wasDown = ABILITY_KEYS_DOWN.getOrDefault(keyCode, false);
            ABILITY_KEYS_DOWN.put(keyCode, down);
            boolean firstGroundJump = keyCode == GLFW.GLFW_KEY_SPACE
                    && ability == RadialAbility.DOUBLE_JUMP && jumpStartedOnGround;
            if (down && !wasDown && !firstGroundJump && canSendGameplayInput(minecraft)) {
                SkillNetwork.channel().sendToServer(new CastAbilityKeyC2SPacket(keyCode));
            }
        }
        // A removed or reassigned binding must not leave a stuck pressed-key
        // entry which suppresses the next genuine key press.
        ABILITY_KEYS_DOWN.keySet().removeIf(key -> !boundKeys.contains(key));
        previousPlayerOnGround = minecraft.player == null ? null : onGround;
    }

    private static boolean canSendGameplayInput(Minecraft minecraft) {
        return minecraft.screen == null && minecraft.player != null && minecraft.getConnection() != null;
    }

    private static void updateRadialInput(Minecraft minecraft) {
        boolean down = ClientKeyBindings.MINING_ABILITY.isDown()
                || InputConstants.isKeyDown(minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_V);
        if (down == radialKeyDown) {
            return;
        }
        radialKeyDown = down;
        if (down) {
            if (minecraft.screen != null || minecraft.player == null
                    || minecraft.getConnection() == null) {
                return;
            }
            if (minecraft.player.isShiftKeyDown() || Screen.hasShiftDown()) {
                activeWheel = null;
                minecraft.setScreen(new RadialMenuEditorScreen());
            } else {
                RadialWheelScreen wheel = new RadialWheelScreen(
                        magiciancraft.client.ClientSkillData.getMagicStance());
                activeWheel = wheel;
                minecraft.setScreen(wheel);
            }
        } else if (activeWheel != null) {
            RadialWheelScreen wheel = activeWheel;
            activeWheel = null;
            if (minecraft.screen == wheel) {
                wheel.releaseAndClose();
            }
        }
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        radialKeyDown = false;
        manaKeyDown = false;
        manaHoldTicks = 0;
        manaPressValid = false;
        stanceToggleOnRelease = false;
        meditationIntentActive = false;
        jumpKeyDown = false;
        jumpStartedOnGround = false;
        previousPlayerOnGround = null;
        ABILITY_KEYS_DOWN.clear();
        activeWheel = null;
        ClientSkillData.clear();
        ClientManaData.clear();
        ClientManaShieldData.clear();
        ClientArsenalData.clear();
        ClientMegalithData.clear();
        ClientCameraEffects.clear();
    }
}
