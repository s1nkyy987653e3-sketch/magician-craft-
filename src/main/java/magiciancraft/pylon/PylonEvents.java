package magiciancraft.pylon;

import magiciancraft.MagicianCraft;
import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Attaches Iron Pylon priority AI without changing other invasion goals. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class PylonEvents {
    private PylonEvents() {
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)
                || mob.level().isClientSide || !NightInvasionManager.isCorrupted(mob)) {
            return;
        }
        boolean attached = mob.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof PylonAttackGoal);
        if (!attached) {
            mob.goalSelector.addGoal(1, new PylonAttackGoal(mob));
        }
    }
}
