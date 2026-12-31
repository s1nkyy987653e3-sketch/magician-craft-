package magiciancraft.mana;

import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.SkillData;
import magiciancraft.skills.SkillModifiers;
import magiciancraft.skills.SkillTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Server-authoritative mana state transitions and tree-driven stat scaling. */
public final class ManaManager {
    public static final float BASE_MAX_MANA = 50.0F;
    public static final float MAX_MAX_MANA = 1000.0F;
    public static final float BASE_MANA_REGEN = 2.0F;
    public static final float MAX_MANA_PER_TIER = 190.0F;
    public static final float REGEN_PER_TIER = 3.0F;
    public static final int MANA_TREE_TIERS = 5;

    private ManaManager() {
    }

    /** Recomputes capability stats from the unlocked mana tree nodes. */
    public static void recalculateStats(SkillData data) {
        int maxTier = SkillTiers.unlockedCount(data, "mana_max", MANA_TREE_TIERS);
        int regenTier = SkillTiers.unlockedCount(data, "mana_regen", MANA_TREE_TIERS);
        data.setMaxMana(Math.min(MAX_MAX_MANA,
                BASE_MAX_MANA + maxTier * MAX_MANA_PER_TIER));
        data.setManaRegen(BASE_MANA_REGEN + regenTier * REGEN_PER_TIER);
        if (data.getCurrentMana() <= 0.0F) {
            data.setManaActive(false);
        }
    }

    /** Toggles mana mode on the server and immediately informs the client. */
    public static void toggle(ServerPlayer player, SkillData data) {
        recalculateStats(data);
        if (data.getCurrentMana() <= 0.0F) {
            deactivateWithFizzle(player, data);
            return;
        }

        boolean active = !data.isManaActive();
        data.setManaActive(active);
        refreshModifiers(player, data);
        player.playNotifySound(active ? SoundEvents.BEACON_ACTIVATE
                        : SoundEvents.FIRE_EXTINGUISH,
                SoundSource.PLAYERS, 0.55F, active ? 1.35F : 0.85F);
        SkillNetwork.syncMana(player, data, true);
    }

    /**
     * Atomically checks and spends mana for an ability. The ability is allowed
     * only while mana mode is active and the full cost is available.
     */
    public static boolean tryConsume(ServerPlayer player, SkillData data, float cost) {
        return tryConsume(player, data, cost, true);
    }

    /** Variant for transactional abilities which may need to refund a failed cast. */
    public static boolean tryConsume(ServerPlayer player, SkillData data, float cost, boolean awardXp) {
        if (player.level().isClientSide || data == null || !data.isManaActive()
                || !Float.isFinite(cost) || cost < 0.0F) {
            return false;
        }
        if (cost == 0.0F) {
            return true;
        }
        if (data.getCurrentMana() < cost) {
            return false;
        }
        consume(player, data, cost, awardXp);
        if (!awardXp) {
            SkillNetwork.syncMana(player, data, true);
        }
        return true;
    }

    /** Spends up to {@code amount}, returning the amount actually consumed. */
    public static float consume(Player player, SkillData data, float amount, boolean awardXp) {
        if (player == null || data == null || player.level().isClientSide
                || amount <= 0.0F || !Float.isFinite(amount)) {
            return 0.0F;
        }
        boolean wasActive = data.isManaActive();
        float before = data.getCurrentMana();
        float consumed = Math.min(before, amount);
        if (consumed <= 0.0F) {
            return 0.0F;
        }
        data.setCurrentMana(before - consumed);
        if (wasActive && data.getCurrentMana() <= 0.0F) {
            deactivateWithFizzle(player, data);
        }
        if (awardXp) {
            ExperienceManager.addXp(player, ExperienceCategory.MANA, consumed);
            SkillNetwork.syncMana(player, data, true);
        }
        return consumed;
    }

    /** Restores up to {@code amount}, returning the amount actually restored. */
    public static float restore(Player player, SkillData data, float amount, boolean awardXp) {
        if (player == null || data == null || player.level().isClientSide || data.isManaActive()
                || amount <= 0.0F || !Float.isFinite(amount)) {
            return 0.0F;
        }
        float before = data.getCurrentMana();
        float restored = Math.min(Math.max(0.0F, data.getMaxMana() - before), amount);
        if (restored <= 0.0F) {
            return 0.0F;
        }
        data.setCurrentMana(before + restored);
        if (awardXp) {
            ExperienceManager.addXp(player, ExperienceCategory.MANA, restored);
            SkillNetwork.syncMana(player, data, true);
        }
        return restored;
    }

    /**
     * Restores mana during Meditation even while Mana Mode is on. Normal
     * passive regeneration deliberately remains inactive-mode-only.
     */
    public static float restoreDuringMeditation(Player player, SkillData data, float amount) {
        if (player == null || data == null || player.level().isClientSide
                || amount <= 0.0F || !Float.isFinite(amount)) {
            return 0.0F;
        }
        float before = data.getCurrentMana();
        float restored = Math.min(Math.max(0.0F, data.getMaxMana() - before), amount);
        if (restored <= 0.0F) {
            return 0.0F;
        }
        data.setCurrentMana(before + restored);
        return restored;
    }

    /**
     * Restores mana specifically for an active Mana Mode effect such as a
     * Lapis Pylon. Unlike passive regeneration, this path is allowed while
     * Mana Mode is on and synchronizes the server value to the client.
     */
    public static float restoreActive(Player player, SkillData data, float amount) {
        if (player == null || data == null || player.level().isClientSide
                || !data.isManaActive() || amount <= 0.0F || !Float.isFinite(amount)) {
            return 0.0F;
        }
        float before = data.getCurrentMana();
        float restored = Math.min(Math.max(0.0F, data.getMaxMana() - before), amount);
        if (restored <= 0.0F) {
            return 0.0F;
        }
        data.setCurrentMana(before + restored);
        if (player instanceof ServerPlayer serverPlayer) {
            SkillNetwork.syncMana(serverPlayer, data, true);
        }
        return restored;
    }

    /** Re-applies Mana Mode-gated attribute passives after a state transition. */
    public static void refreshModifiers(Player player, SkillData data) {
        if (player instanceof ServerPlayer serverPlayer && data != null) {
            SkillModifiers.applyAll(serverPlayer, data);
        }
    }

    /** Forces mana mode off, notifies the player, and plays the fizzle sound. */
    public static void deactivateWithFizzle(Player player, SkillData data) {
        data.setManaActive(false);
        refreshModifiers(player, data);
        player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7F, 0.65F);
        player.displayClientMessage(Component.translatable("message.magiciancraft.mana_empty"), true);
        if (player instanceof ServerPlayer serverPlayer) {
            SkillNetwork.syncMana(serverPlayer, data, true);
        }
    }
}
