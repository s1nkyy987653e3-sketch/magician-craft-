package magiciancraft.client;

import magiciancraft.MagicianCraft;
import magiciancraft.client.gui.RadialMenuEditorScreen;
import magiciancraft.client.gui.RadialWheelScreen;
import magiciancraft.client.gui.SkillTreeScreen;
import magiciancraft.combo.ApexComboKeybinds;
import magiciancraft.network.C2SActivateApexComboPacket;
import magiciancraft.network.CastAbilityKeyC2SPacket;
import magiciancraft.network.CastManaShieldC2SPacket;
import magiciancraft.network.DoubleJumpC2SPacket;
import magiciancraft.network.FireArsenalC2SPacket;
import magiciancraft.network.MeditationC2SPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.network.ToggleManaModeC2SPacket;
import magiciancraft.network.ToggleMagicStanceC2SPacket;
import magiciancraft.network.UpdateAbilityKeybindC2SPacket;
import magiciancraft.network.WispGestureC2SPacket;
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
import net.minecraftforge.client.event.InputEvent;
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
    private static final WispGestureTracker WISP_GESTURES = new WispGestureTracker();
    private static int wispGestureKeyCode;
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
        updateWispGestures(minecraft);
        ClientAbilityCooldownData.tick();
        while (ClientKeyBindings.MANA_SHIELD.consumeClick()) {
            if (canSendGameplayInput(minecraft)) {
                SkillNetwork.channel().sendToServer(new CastManaShieldC2SPacket());
            }
        }
        syncApexBinding(minecraft);
        while (ClientKeyBindings.APEX_COMBO.consumeClick()) {
            if (canSendGameplayInput(minecraft) && !ClientApexCinematic.isLocalActive()) {
                int keyCode = ClientKeyBindings.APEX_COMBO.getKey().getValue();
                SkillNetwork.channel().sendToServer(new C2SActivateApexComboPacket(keyCode));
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
        if (!manaKeyDown) {
            return;
        }
        boolean connected = minecraft.player != null && minecraft.getConnection() != null;
        boolean gameplay = canSendGameplayInput(minecraft);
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
        if ((!manaPressValid && manaHoldTicks < MEDITATION_HOLD_TICKS)
                || meditationIntentActive || stanceToggleOnRelease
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
            // Once a channel starts, release must cancel it rather than toggling
            // Mana Mode. GLFW repeats do not alter this state.
            manaPressValid = false;
        }
    }

    /** Raw GLFW actions are the source of truth for tap versus sustained hold. */
    @SubscribeEvent
    public static void keyInput(InputEvent.Key event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getKey() == GLFW.GLFW_KEY_R) {
            handleManaKey(event.getAction(), minecraft);
            return;
        }
        int gestureKey = wispKeyCode();
        if (event.getKey() == gestureKey) {
            handleWispKey(event.getAction(), minecraft);
        }
    }

    private static void handleManaKey(int action, Minecraft minecraft) {
        if (action == GLFW.GLFW_PRESS) {
            if (manaKeyDown) {
                return;
            }
            manaKeyDown = true;
            manaHoldTicks = 0;
            manaPressValid = canSendGameplayInput(minecraft);
            stanceToggleOnRelease = minecraft.player != null
                    && minecraft.player.isShiftKeyDown();
        } else if (action == GLFW.GLFW_REPEAT) {
            // A repeat is not a new press and never releases a channel. If the
            // initial press was missed, recover as an already-sustained hold.
            if (!manaKeyDown) {
                manaKeyDown = true;
                manaHoldTicks = MEDITATION_HOLD_TICKS;
                manaPressValid = false;
                stanceToggleOnRelease = false;
            }
        } else if (action == GLFW.GLFW_RELEASE) {
            if (!manaKeyDown) {
                return;
            }
            manaKeyDown = false;
            boolean connected = minecraft.player != null && minecraft.getConnection() != null;
            boolean gameplay = canSendGameplayInput(minecraft);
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
            manaHoldTicks = 0;
        }
    }

    private static int wispKeyCode() {
        int mapped = ClientSkillData.getAbilityKeybind(RadialAbility.LIGHT_ORB.getId());
        return mapped > 0 ? mapped : ClientKeyBindings.LIGHT_ORB.getKey().getValue();
    }

    private static void handleWispKey(int action, Minecraft minecraft) {
        long now = System.nanoTime();
        if (action == GLFW.GLFW_PRESS) {
            if (!canSendGameplayInput(minecraft)) {
                WISP_GESTURES.reset();
                return;
            }
            WISP_GESTURES.press(now);
        } else if (action == GLFW.GLFW_REPEAT) {
            WISP_GESTURES.repeat(now);
        } else if (action == GLFW.GLFW_RELEASE) {
            WISP_GESTURES.release(now);
        }
    }

    private static void updateWispGestures(Minecraft minecraft) {
        int key = wispKeyCode();
        if (key != wispGestureKeyCode) {
            wispGestureKeyCode = key;
            WISP_GESTURES.reset();
        }
        if (!canSendGameplayInput(minecraft)) {
            WISP_GESTURES.reset();
            return;
        }
        WispGestureTracker.Gesture gesture = WISP_GESTURES.tick(System.nanoTime());
        if (gesture == null) {
            return;
        }
        WispGestureC2SPacket.Gesture packetGesture = switch (gesture) {
            case TAP -> WispGestureC2SPacket.Gesture.TAP;
            case DOUBLE_TAP -> WispGestureC2SPacket.Gesture.DOUBLE_TAP;
            case DISMISS -> WispGestureC2SPacket.Gesture.DISMISS;
        };
        SkillNetwork.channel().sendToServer(new WispGestureC2SPacket(packetGesture));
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
        int gestureKey = wispKeyCode();
        for (Map.Entry<String, Integer> entry : keybinds.entrySet()) {
            int keyCode = entry.getValue();
            RadialAbility ability = RadialAbility.byId(entry.getKey());
            if (keyCode <= 0 || ability == null) {
                continue;
            }
            // R belongs to the tap/hold Mana Mode and Meditation gesture.
            if (keyCode == GLFW.GLFW_KEY_R || keyCode == gestureKey) {
                // R and the Light Orb gesture key have dedicated state machines;
                // polling them here would duplicate their casts.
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

    /** Sends a controls-screen rebind after gameplay resumes; never trusts a client charge. */
    private static void syncApexBinding(Minecraft minecraft) {
        int mapped = Math.max(0, ClientKeyBindings.APEX_COMBO.getKey().getValue());
        int saved = ClientSkillData.getAbilityKeybind(ApexComboKeybinds.ID);
        if (mapped == saved || !canSendGameplayInput(minecraft)) {
            return;
        }
        if (mapped > 0 && ClientComboData.getUnlockedApexElement()
                == magiciancraft.combo.ApexElement.NONE) {
            return;
        }
        // A zero/negative key is an explicit unbind, not a request to restore
        // the default. Positive bindings still require attunement.
        ClientSkillData.updateAbilityKeybind(ApexComboKeybinds.ID, mapped);
        SkillNetwork.channel().sendToServer(new UpdateAbilityKeybindC2SPacket(
                ApexComboKeybinds.ID, mapped));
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
        WISP_GESTURES.reset();
        wispGestureKeyCode = 0;
        activeWheel = null;
        ClientSkillData.clear();
        ClientComboData.clear();
        ClientApexCinematic.clear();
        ClientAbilityCooldownData.clear();
        ClientManaData.clear();
        ClientManaShieldData.clear();
        ClientArsenalData.clear();
        ClientMegalithData.clear();
        ClientCameraEffects.clear();
    }
}
