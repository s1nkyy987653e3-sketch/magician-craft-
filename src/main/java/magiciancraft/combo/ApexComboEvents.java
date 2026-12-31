package magiciancraft.combo;

import magiciancraft.MagicianCraft;
import magiciancraft.combat.BossProtection;
import magiciancraft.combat.CombatEngagementManager;
import magiciancraft.entity.VoidHeraldEntity;
import magiciancraft.invasion.NightInvasionManager;
import magiciancraft.network.SkillNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side combo charge events; clients never submit charge values. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ApexComboEvents {
    private static final Map<UUID, Boolean> READY = new ConcurrentHashMap<>();

    private ApexComboEvents() {
    }

    /** Water's silence suppresses attacks from affected mobs for the opening phase. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void silencedAttack(LivingAttackEvent event) {
        if (!event.isCanceled() && ApexComboSequence.isSilenced(event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void livingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0.0F) {
            return;
        }
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (source == null) {
            return;
        }
        boolean spell = isSpellDamage(source, target);
        if (target instanceof ServerPlayer player && spell) {
            ComboData combo = ComboCapabilities.get(player).orElse(null);
            if (combo != null) {
                ComboRules.noteSpellDamageTaken(combo);
                SkillNetwork.syncCombo(player, combo);
            }
        }
        if (!(source.getEntity() instanceof ServerPlayer player)
                || ApexDamageTypes.isComboDamage(source)) {
            return;
        }
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (combo == null) {
            return;
        }
        boolean changed = false;
        if (spell && ApexComboManager.isHostile(target)) {
            float before = combo.getCharge();
            ComboRules.noteSpellDamageDealt(combo, event.getAmount());
            changed |= before != combo.getCharge() || combo.getTicksSinceSpellDamage() == 0;
        }
        if (BossProtection.isBoss(target)) {
            float before = combo.getCharge();
            ComboRules.noteBossHit(combo);
            changed |= before != combo.getCharge();
        }
        if (changed) {
            SkillNetwork.syncCombo(player, combo);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void livingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob)
                || !(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!NightInvasionManager.isCorrupted(mob) && !(mob instanceof VoidHeraldEntity)) {
            return;
        }
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (combo != null) {
            ComboRules.noteNightInvasionKill(combo);
            SkillNetwork.syncCombo(player, combo);
        }
    }

    /** Called once by each successful Mana Shield perfect-parry path. */
    public static void awardPerfectParry(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (combo == null) {
            return;
        }
        ComboRules.notePerfectParry(combo);
        SkillNetwork.syncCombo(player, combo);
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ComboData combo = ComboCapabilities.get(player).orElse(null);
        if (combo == null) {
            return;
        }
        ComboRules.tick(combo);
        boolean ready = combo.getCharge() >= ComboRules.MAX_CHARGE
                && combo.getUnlockedApexElement() != ApexElement.NONE;
        Boolean previous = READY.put(player.getUUID(), ready);
        boolean readinessChanged = previous == null || previous != ready;
        if (ready && readinessChanged && player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.35F, 1.8F);
        }
        if (readinessChanged || player.level().getGameTime() % 5L == 0L) {
            SkillNetwork.syncCombo(player, combo);
        }
    }

    private static boolean isSpellDamage(DamageSource source, LivingEntity target) {
        if (ApexDamageTypes.isMagic(source) || source.is(DamageTypes.FREEZE)) {
            return true;
        }
        // Levitation, Slam and Incineration use their established combat damage
        // sources. Their active ability window distinguishes them from melee.
        return source.getEntity() instanceof ServerPlayer
                && CombatEngagementManager.isInAbility(target);
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        READY.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        READY.clear();
    }
}
