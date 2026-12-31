package magiciancraft.combat;

import magiciancraft.MagicianCraft;
import magiciancraft.PureMagicianEvents;
import magiciancraft.entity.MagicianEffectEntities;
import magiciancraft.entity.ManaBladeEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import magiciancraft.mana.ManaManager;
import magiciancraft.network.CombatVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import magiciancraft.skills.AbilityCooldownManager;
import magiciancraft.skills.MagicStance;
import magiciancraft.skills.RadialAbility;
import magiciancraft.skills.SkillData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-authoritative Mana Blade and Frost Nova casting and effects. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class CombatSpellManager {
    public static final float MANA_BLADE_MANA_COST = 15.0F;
    public static final int MANA_BLADE_COOLDOWN_TICKS = 30;
    public static final float FROST_NOVA_MANA_COST = 25.0F;
    public static final int FROST_NOVA_COOLDOWN_TICKS = 160;
    public static final double FROST_NOVA_RADIUS = 5.0D;
    public static final float FROST_NOVA_DAMAGE = 4.0F;
    public static final int FROST_NOVA_FREEZE_TICKS = 60;
    private static final int NOVA_DURATION_TICKS = 14;

    private static final Map<UUID, Long> LAST_MANA_BLADE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_FROST_NOVA = new ConcurrentHashMap<>();
    private static final Map<UUID, NovaState> ACTIVE_NOVAE = new ConcurrentHashMap<>();
    private static final Map<UUID, FreezeState> FREEZES = new ConcurrentHashMap<>();

    private CombatSpellManager() {
    }

    public static float manaCostFor(RadialAbility ability) {
        return ability == RadialAbility.MANA_BLADE ? MANA_BLADE_MANA_COST
                : ability == RadialAbility.FROST_NOVA ? FROST_NOVA_MANA_COST : 0.0F;
    }

    public static int cooldownFor(RadialAbility ability) {
        return ability == RadialAbility.MANA_BLADE ? MANA_BLADE_COOLDOWN_TICKS
                : ability == RadialAbility.FROST_NOVA ? FROST_NOVA_COOLDOWN_TICKS : 0;
    }

    public static boolean hasEnoughMana(float current, float cost) {
        return Float.isFinite(current) && Float.isFinite(cost) && cost >= 0.0F && current >= cost;
    }

    /** Pure tick arithmetic shared by the server and regression tests. */
    public static int remainingCooldownTicks(long currentTick, long castTick, int durationTicks) {
        if (durationTicks <= 0) {
            return 0;
        }
        long elapsed = currentTick - castTick;
        if (elapsed < 0L) {
            return durationTicks;
        }
        return (int) Math.max(0L, Math.min((long) durationTicks, durationTicks - elapsed));
    }

    public static int getCooldownRemainingTicks(ServerPlayer player, RadialAbility ability) {
        if (player == null) {
            return 0;
        }
        Long cast = castTime(player.getUUID(), ability);
        if (cast == null) {
            return 0;
        }
        return remainingCooldownTicks(player.level().getGameTime(), cast, cooldownFor(ability));
    }

    private static Long castTime(UUID owner, RadialAbility ability) {
        if (ability == RadialAbility.MANA_BLADE) {
            return LAST_MANA_BLADE.get(owner);
        }
        if (ability == RadialAbility.FROST_NOVA) {
            return LAST_FROST_NOVA.get(owner);
        }
        return null;
    }

    public static boolean activate(ServerPlayer player, SkillData data, RadialAbility ability) {
        if (player == null || data == null || ability == null
                || (ability != RadialAbility.MANA_BLADE && ability != RadialAbility.FROST_NOVA)
                || !(player.level() instanceof ServerLevel level)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || data.getMagicStance() != MagicStance.COMBAT || !data.isManaActive()
                || !ability.isValidForStance(MagicStance.COMBAT) || !ability.isUnlocked(data)) {
            return false;
        }
        if (PureMagicianEvents.isBannedTool(player.getMainHandItem())) {
            PureMagicianEvents.rejectBannedTool(player, player.getMainHandItem());
            return false;
        }
        if (getCooldownRemainingTicks(player, ability) > 0) {
            return false;
        }
        float cost = manaCostFor(ability);
        if (!hasEnoughMana(data.getCurrentMana(), cost)) {
            player.displayClientMessage(Component.translatable(
                    "message.magiciancraft.mining_mana_required"), true);
            return false;
        }

        float before = data.getCurrentMana();
        boolean wasActive = data.isManaActive();
        if (!ManaManager.tryConsume(player, data, cost, false)) {
            return false;
        }
        boolean success;
        try {
            success = ability == RadialAbility.MANA_BLADE
                    ? castManaBlade(player, level) : castFrostNova(player, level);
        } catch (RuntimeException exception) {
            restoreMana(player, data, before, wasActive);
            throw exception;
        }
        if (!success) {
            restoreMana(player, data, before, wasActive);
            return false;
        }

        long now = level.getGameTime();
        if (ability == RadialAbility.MANA_BLADE) {
            LAST_MANA_BLADE.put(player.getUUID(), now);
        } else {
            LAST_FROST_NOVA.put(player.getUUID(), now);
        }
        ExperienceManager.addXp(player, ExperienceCategory.MANA, cost);
        SkillNetwork.syncMana(player, data, true);
        AbilityCooldownManager.sync(player);
        return true;
    }

    private static boolean castManaBlade(ServerPlayer player, ServerLevel level) {
        ManaBladeEntity blade = new ManaBladeEntity(MagicianEffectEntities.MANA_BLADE.get(), level);
        blade.launch(player, player.getLookAngle());
        return level.addFreshEntity(blade);
    }

    private static boolean castFrostNova(ServerPlayer player, ServerLevel level) {
        ACTIVE_NOVAE.put(player.getUUID(),
                new NovaState(player.getUUID(), level, player.position()));
        SkillNetwork.sendCombatVisual(player, new CombatVisualS2CPacket(
                CombatVisualS2CPacket.Kind.FROST_NOVA, 1.0F));
        emitRing(level, player.position(), 0.5D);
        return true;
    }

    private static void restoreMana(ServerPlayer player, SkillData data,
                                    float before, boolean wasActive) {
        data.setCurrentMana(before);
        data.setManaActive(wasActive);
        ManaManager.refreshModifiers(player, data);
        SkillNetwork.syncMana(player, data, true);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (NovaState state : List.copyOf(ACTIVE_NOVAE.values())) {
            tickNova(state);
        }
        for (FreezeState state : List.copyOf(FREEZES.values())) {
            tickFreeze(state);
        }
    }

    private static void tickNova(NovaState state) {
        ServerPlayer owner = null;
        if (state.level.getPlayerByUUID(state.ownerId) instanceof ServerPlayer player) {
            owner = player;
        }
        if (owner == null || state.level != owner.level()) {
            ACTIVE_NOVAE.remove(state.ownerId, state);
            return;
        }
        state.age++;
        double radius = Math.min(FROST_NOVA_RADIUS, state.age * FROST_NOVA_RADIUS / 12.0D);
        AABB area = new AABB(
                state.center.x - radius, state.center.y - radius, state.center.z - radius,
                state.center.x + radius, state.center.y + radius, state.center.z + radius)
                .inflate(0.5D);
        for (Mob mob : state.level.getEntitiesOfClass(Mob.class, area,
                entity -> entity.isAlive() && !entity.isRemoved()
                        && entity.getType().getCategory() == MobCategory.MONSTER
                        && !state.hitIds.contains(entity.getUUID()))) {
            if (mob.position().distanceToSqr(state.center) > radius * radius) {
                continue;
            }
            state.hitIds.add(mob.getUUID());
            applyFrostHit(state, owner, mob);
        }
        emitRing(state.level, state.center, radius);
        if (state.age >= NOVA_DURATION_TICKS) {
            ACTIVE_NOVAE.remove(state.ownerId, state);
        }
    }

    private static void applyFrostHit(NovaState state, ServerPlayer owner, Mob mob) {
        DamageSource base = state.level.damageSources().freeze();
        DamageSource cold = new DamageSource(base.typeHolder(), owner);
        CombatAbilityEvents.runWithoutProcs(owner,
                () -> mob.hurt(cold, FROST_NOVA_DAMAGE));
        if (!mob.isAlive() || mob.isRemoved()) {
            return;
        }
        mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                FROST_NOVA_FREEZE_TICKS, 255, false, true, true));
        mob.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,
                FROST_NOVA_FREEZE_TICKS, 255, false, true, true));
        FreezeState freeze = FREEZES.get(mob.getUUID());
        if (freeze == null) {
            freeze = new FreezeState(mob);
            FREEZES.put(mob.getUUID(), freeze);
        }
        freeze.remainingTicks = FROST_NOVA_FREEZE_TICKS;
        mob.setNoAi(true);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.hurtMarked = true;
    }

    private static void tickFreeze(FreezeState state) {
        Mob mob = state.mob;
        if (mob.isRemoved() || !mob.isAlive()) {
            FREEZES.remove(mob.getUUID(), state);
            return;
        }
        state.remainingTicks--;
        if (state.remainingTicks > 0) {
            mob.setNoAi(true);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.hurtMarked = true;
            return;
        }
        mob.setNoAi(state.previousNoAi);
        mob.hurtMarked = true;
        FREEZES.remove(mob.getUUID(), state);
    }

    private static void emitRing(ServerLevel level, Vec3 center, double radius) {
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI * 2.0D / 48.0D;
            level.sendParticles(ParticleTypes.SNOWFLAKE,
                    center.x + Math.cos(angle) * radius, center.y + 0.18D,
                    center.z + Math.sin(angle) * radius, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (FreezeState state : List.copyOf(FREEZES.values())) {
            if (!state.mob.isRemoved() && state.mob.isAlive()) {
                state.mob.setNoAi(state.previousNoAi);
            }
        }
        FREEZES.clear();
        ACTIVE_NOVAE.clear();
        LAST_MANA_BLADE.clear();
        LAST_FROST_NOVA.clear();
    }

    private static final class NovaState {
        private final UUID ownerId;
        private final ServerLevel level;
        private final Vec3 center;
        private final java.util.Set<UUID> hitIds = new java.util.HashSet<>();
        private int age;

        private NovaState(UUID ownerId, ServerLevel level, Vec3 center) {
            this.ownerId = ownerId;
            this.level = level;
            this.center = center;
        }
    }

    private static final class FreezeState {
        private final Mob mob;
        private final boolean previousNoAi;
        private int remainingTicks = FROST_NOVA_FREEZE_TICKS;

        private FreezeState(Mob mob) {
            this.mob = mob;
            this.previousNoAi = mob.isNoAi();
        }
    }
}
