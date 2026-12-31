package magiciancraft.rune;

import magiciancraft.MagicianCraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Temporary zero-speed rooting with restoration of the mob's previous AI state. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class RuneRootManager {
    private static final UUID ROOT_MODIFIER_ID =
            UUID.fromString("7f3a1c20-62a4-4f2f-9f4f-000000000101");
    private static final Map<UUID, RootState> ROOTS = new ConcurrentHashMap<>();

    private RuneRootManager() {
    }

    public static void root(Mob mob) {
        if (mob == null || !(mob.level() instanceof ServerLevel)) {
            return;
        }
        RootState state = ROOTS.get(mob.getUUID());
        if (state == null) {
            state = new RootState(mob);
            ROOTS.put(mob.getUUID(), state);
        }
        state.remainingTicks = RuneRules.BINDING_DURATION_TICKS;
        state.mob.setNoAi(true);
        state.mob.setDeltaMovement(Vec3.ZERO);
        state.mob.hurtMarked = true;
        AttributeInstance speed = state.mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(ROOT_MODIFIER_ID) == null) {
            // MULTIPLY_TOTAL -1 drives the final movement speed to zero while
            // preserving the mob's original base value and other modifiers.
            speed.addTransientModifier(new AttributeModifier(ROOT_MODIFIER_ID,
                    "Tactical Binding Rune", -1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
            state.addedModifier = true;
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (RootState state : List.copyOf(ROOTS.values())) {
            Mob mob = state.mob;
            if (mob.isRemoved() || !mob.isAlive()) {
                release(state);
                continue;
            }
            state.remainingTicks--;
            if (state.remainingTicks <= 0) {
                release(state);
                continue;
            }
            mob.setNoAi(true);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.hurtMarked = true;
        }
    }

    private static void release(RootState state) {
        Mob mob = state.mob;
        if (state.addedModifier) {
            AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                AttributeModifier modifier = speed.getModifier(ROOT_MODIFIER_ID);
                if (modifier != null) {
                    speed.removeModifier(modifier);
                }
            }
        }
        if (!mob.isRemoved()) {
            mob.setNoAi(state.previousNoAi);
            mob.hurtMarked = true;
        }
        ROOTS.remove(mob.getUUID(), state);
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (RootState state : List.copyOf(ROOTS.values())) {
            release(state);
        }
        ROOTS.clear();
    }

    private static final class RootState {
        private final Mob mob;
        private final boolean previousNoAi;
        private boolean addedModifier;
        private int remainingTicks = RuneRules.BINDING_DURATION_TICKS;

        private RootState(Mob mob) {
            this.mob = mob;
            this.previousNoAi = mob.isNoAi();
        }
    }
}
