package magiciancraft.combo;

import magiciancraft.MagicianCraft;
import magiciancraft.combat.BossProtection;
import magiciancraft.combat.CombatAbilityEvents;
import magiciancraft.network.S2CCompleteApexCinematicPacket;
import magiciancraft.network.S2CStartApexCinematicPacket;
import magiciancraft.network.SkillNetwork;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-owned 75-tick Apex sequence with an 85-tick lifecycle failsafe. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class ApexComboSequence {
    private static final double NORMAL_LIFT_BLOCKS = 4.0D;
    private static final double FINAL_RADIUS = 8.0D;
    private static final int PRONE_TICKS = 50;
    private static final int STRIP_TICKS = 50;
    private static final int SILENCE_TICKS = 20;
    private static final int CINEMATIC_TARGET_LIMIT = 64;
    private static final String SILENCE_KEY = "MagicianCraftApexSilence";
    private static final Map<UUID, Sequence> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, EquipmentStrip> STRIPPED = new ConcurrentHashMap<>();
    private static final Map<UUID, ProneState> PRONE = new ConcurrentHashMap<>();
    private static final Map<UUID, SilenceState> SILENCED = new ConcurrentHashMap<>();

    private ApexComboSequence() {
    }

    public static boolean isActive(UUID playerId) {
        return playerId != null && ACTIVE.containsKey(playerId);
    }

    public static boolean isInputLocked(ServerPlayer player) {
        return player != null && isActive(player.getUUID());
    }

    public static boolean isSilenced(Entity entity) {
        return entity != null && SILENCED.containsKey(entity.getUUID())
                && entity.getPersistentData().getBoolean(SILENCE_KEY);
    }

    public static boolean start(ServerPlayer player, ApexElement element,
                                List<LivingEntity> targets) {
        if (player == null || element == null || element == ApexElement.NONE
                || !(player.level() instanceof ServerLevel level)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || isActive(player.getUUID())) {
            return false;
        }
        Sequence sequence = new Sequence(player, level, element, targets);
        ACTIVE.put(player.getUUID(), sequence);
        try {
            sequence.previousInvulnerable = player.isInvulnerable();
            player.setInvulnerable(true);
            for (TargetState target : sequence.targets) {
                target.apply();
            }
            sequence.applyOpeningEffects();
            SkillNetwork.broadcastApexStart(player, new S2CStartApexCinematicPacket(
                    player.getId(), element, sequence.targetIds()));
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.8F, 1.45F);
            return true;
        } catch (RuntimeException exception) {
            cancel(player, false);
            throw exception;
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (Sequence sequence : List.copyOf(ACTIVE.values())) {
            ServerPlayer player = sequence.player;
            if (player.isRemoved() || !player.isAlive() || player.level() != sequence.level) {
                cancel(player, false);
                continue;
            }
            // Reassert the lock on the server even if a modified client sends
            // movement or sprint packets during the cinematic.
            player.setDeltaMovement(Vec3.ZERO);
            player.setSprinting(false);
            player.hurtMarked = true;
            sequence.age++;
            if (sequence.age > ApexComboManager.FAILSAFE_TICKS) {
                cancel(player, false);
                continue;
            }
            try {
                sequence.tick();
            } catch (RuntimeException exception) {
                // A malformed entity/mod interaction must never leave a player
                // invulnerable or a target rooted forever.
                cancel(player, false);
                throw exception;
            }
            if (sequence.age >= ApexComboManager.SEQUENCE_TICKS) {
                finish(sequence, true);
            }
        }
        tickEquipmentStrips();
        tickProneStates();
        tickSilenceStates();
    }

    @SubscribeEvent
    public static void playerDied(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, true);
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, true);
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, false);
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (Sequence sequence : List.copyOf(ACTIVE.values())) {
            cancel(sequence.player, false);
        }
        for (EquipmentStrip strip : List.copyOf(STRIPPED.values())) {
            strip.restore();
        }
        STRIPPED.clear();
        for (ProneState prone : List.copyOf(PRONE.values())) {
            prone.restore();
        }
        PRONE.clear();
        for (SilenceState silence : List.copyOf(SILENCED.values())) {
            silence.clear();
        }
        SILENCED.clear();
    }

    public static void cancel(ServerPlayer player, boolean notify) {
        if (player == null) {
            return;
        }
        Sequence sequence = ACTIVE.remove(player.getUUID());
        if (sequence != null) {
            restore(sequence);
        }
        restoreTransientEffects(player.getUUID());
        if (sequence != null && notify) {
            SkillNetwork.broadcastApexComplete(player,
                    new S2CCompleteApexCinematicPacket(player.getId()));
        }
    }

    private static void finish(Sequence sequence, boolean notify) {
        if (!ACTIVE.remove(sequence.player.getUUID(), sequence)) {
            return;
        }
        restore(sequence);
        if (notify) {
            SkillNetwork.broadcastApexComplete(sequence.player,
                    new S2CCompleteApexCinematicPacket(sequence.player.getId()));
        }
    }

    private static void restore(Sequence sequence) {
        sequence.player.setInvulnerable(sequence.previousInvulnerable);
        for (TargetState target : sequence.targets) {
            target.restore();
        }
    }

    /** Restores only transient states created by this player's canceled sequence. */
    private static void restoreTransientEffects(UUID owner) {
        for (EquipmentStrip strip : List.copyOf(STRIPPED.values())) {
            if (strip.owner.equals(owner)) {
                strip.restore();
                STRIPPED.remove(strip.entity.getUUID(), strip);
            }
        }
        for (ProneState prone : List.copyOf(PRONE.values())) {
            if (prone.owner.equals(owner)) {
                prone.restore();
                PRONE.remove(prone.entity.getUUID(), prone);
            }
        }
        for (SilenceState silence : List.copyOf(SILENCED.values())) {
            if (silence.owner.equals(owner)) {
                silence.clear();
                SILENCED.remove(silence.entity.getUUID(), silence);
            }
        }
    }

    private static void tickEquipmentStrips() {
        for (EquipmentStrip strip : List.copyOf(STRIPPED.values())) {
            strip.remaining--;
            if (strip.remaining <= 0) {
                strip.restore();
                STRIPPED.remove(strip.entity.getUUID(), strip);
            } else if (strip.entity.isRemoved() || !strip.entity.isAlive()) {
                STRIPPED.remove(strip.entity.getUUID(), strip);
            }
        }
    }

    private static void tickProneStates() {
        for (ProneState prone : List.copyOf(PRONE.values())) {
            prone.remaining--;
            if (prone.remaining <= 0) {
                prone.restore();
                PRONE.remove(prone.entity.getUUID(), prone);
            } else if (prone.entity.isRemoved() || !prone.entity.isAlive()) {
                PRONE.remove(prone.entity.getUUID(), prone);
            }
        }
    }

    private static void tickSilenceStates() {
        for (SilenceState silence : List.copyOf(SILENCED.values())) {
            silence.remaining--;
            if (silence.remaining <= 0 || silence.entity.isRemoved() || !silence.entity.isAlive()) {
                silence.clear();
                SILENCED.remove(silence.entity.getUUID(), silence);
            }
        }
    }

    private static final class Sequence {
        private final ServerPlayer player;
        private final ServerLevel level;
        private final ApexElement element;
        private final List<TargetState> targets = new ArrayList<>();
        private int age;
        private boolean previousInvulnerable;

        private Sequence(ServerPlayer player, ServerLevel level, ApexElement element,
                         List<LivingEntity> targets) {
            this.player = player;
            this.level = level;
            this.element = element;
            if (targets != null) {
                for (LivingEntity target : targets) {
                    if (target != null && target.isAlive() && !target.isRemoved()
                            && target.level() == level) {
                        this.targets.add(new TargetState(target));
                    }
                }
            }
        }

        private int[] targetIds() {
            // Target ids are visual metadata only; damage still iterates every
            // selected entity. Keep the packet within its defensive limit.
            int count = Math.min(targets.size(), CINEMATIC_TARGET_LIMIT);
            int[] ids = new int[count];
            for (int i = 0; i < count; i++) {
                ids[i] = targets.get(i).entity.getId();
            }
            return ids;
        }

        private void tick() {
            if (age <= 20) {
                emitOpening();
            }
            if (age >= 20 && age < 55) {
                emitMiddle();
            }
            if (age >= ApexSequenceRules.FINAL_TICK) {
                if (age == ApexSequenceRules.FINAL_TICK) {
                    applyFinale();
                }
                emitFinale();
            }
            for (TargetState target : targets) {
                target.maintain(age);
            }
        }

        private void applyOpeningEffects() {
            if (element != ApexElement.WATER) {
                return;
            }
            for (TargetState target : targets) {
                LivingEntity entity = target.entity;
                if (!SILENCED.containsKey(entity.getUUID())) {
                    boolean previousFlag = entity.getPersistentData().getBoolean(SILENCE_KEY);
                    SILENCED.put(entity.getUUID(), new SilenceState(
                            entity, SILENCE_TICKS, player.getUUID(), previousFlag));
                }
                entity.getPersistentData().putBoolean(SILENCE_KEY, true);
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        SILENCE_TICKS, 255, false, false, true));
                entity.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,
                        SILENCE_TICKS, 255, false, false, true));
                entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                        SILENCE_TICKS, 255, false, false, true));
            }
        }

        private void emitOpening() {
            for (TargetState target : targets) {
                LivingEntity entity = target.entity;
                if (!valid(entity) || age % 4 != 0) {
                    continue;
                }
                switch (element) {
                    case WIND -> level.sendParticles(ParticleTypes.END_ROD,
                            entity.getX(), entity.getY() + 0.8D, entity.getZ(),
                            5, 0.45D, 0.8D, 0.45D, 0.025D);
                    case WATER -> level.sendParticles(ParticleTypes.SPLASH,
                            entity.getX(), entity.getY() + 0.5D, entity.getZ(),
                            5, 0.45D, 0.65D, 0.45D, 0.02D);
                    case VOID -> level.sendParticles(ParticleTypes.PORTAL,
                            entity.getX(), entity.getY() + 0.9D, entity.getZ(),
                            5, 0.4D, 0.8D, 0.4D, 0.02D);
                    default -> { }
                }
            }
            if (age % 10 == 0) {
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.PLAYERS, 0.35F, element == ApexElement.VOID ? 0.65F : 1.35F);
            }
        }

        private void emitMiddle() {
            if (!ApexSequenceRules.isVolleyTick(element, age)) {
                return;
            }
            volley(ApexSequenceRules.volleyDamage(element));
            switch (element) {
                case WIND -> emitBladeVolley(ParticleTypes.END_ROD, 1.5F);
                case WATER -> {
                    for (TargetState target : targets) {
                        if (valid(target.entity)) {
                            target.entity.setTicksFrozen(
                                    Math.max(target.entity.getTicksFrozen(), 40));
                        }
                    }
                    emitBladeVolley(ParticleTypes.SNOWFLAKE, 1.7F);
                }
                case VOID -> emitBladeVolley(ParticleTypes.PORTAL, 0.65F);
                default -> { }
            }
        }

        private void volley(float damage) {
            for (TargetState target : targets) {
                if (valid(target.entity)) {
                    hurt(target.entity, damage);
                }
            }
        }

        private void emitBladeVolley(SimpleParticleType type, float pitch) {
            for (TargetState target : targets) {
                LivingEntity entity = target.entity;
                if (!valid(entity)) {
                    continue;
                }
                Vec3 from = player.getEyePosition();
                Vec3 to = entity.getEyePosition();
                for (int i = 1; i <= 5; i++) {
                    Vec3 point = from.add(to.subtract(from).scale(i / 5.0D));
                    level.sendParticles(type, point.x, point.y, point.z,
                            1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
            }
            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.PLAYERS, 0.25F, pitch);
        }

        private void applyFinale() {
            List<LivingEntity> affected = new ArrayList<>();
            double radiusSqr = FINAL_RADIUS * FINAL_RADIUS;
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(FINAL_RADIUS), entity ->
                            entity != player && valid(entity) && ApexComboManager.isHostile(entity)
                                    && player.position().distanceToSqr(entity.position()) <= radiusSqr)) {
                affected.add(entity);
            }
            float damage = ApexSequenceRules.finalDamage(element);
            for (LivingEntity entity : affected) {
                hurt(entity, damage);
                if (!valid(entity)) {
                    continue;
                }
                switch (element) {
                    case WIND -> applyWindFinale(entity);
                    case WATER -> applyWaterFinale(entity);
                    case VOID -> {
                        stripEquipment(entity);
                        applyProne(entity);
                    }
                    default -> { }
                }
            }
        }

        private void applyWindFinale(LivingEntity entity) {
            Vec3 away = entity.position().subtract(player.position()).multiply(1.0D, 0.0D, 1.0D);
            if (away.lengthSqr() < 1.0E-5D) {
                away = new Vec3(1.0D, 0.0D, 0.0D);
            }
            away = away.normalize();
            entity.setDeltaMovement(away.x * 0.9D, 0.35D, away.z * 0.9D);
            entity.hurtMarked = true;
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    120, 1, false, true, true));
        }

        private void applyWaterFinale(LivingEntity entity) {
            entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), 140));
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    160, 3, false, true, true));
        }

        private void emitFinale() {
            Vec3 center = player.position().add(0.0D, 0.5D, 0.0D);
            if (age % 3 == 0) {
                switch (element) {
                    case WIND -> level.sendParticles(ParticleTypes.EXPLOSION,
                            center.x, center.y, center.z, 8, 2.0D, 0.5D, 2.0D, 0.04D);
                    case WATER -> level.sendParticles(ParticleTypes.SNOWFLAKE,
                            center.x, center.y, center.z, 12, 2.0D, 0.8D, 2.0D, 0.03D);
                    case VOID -> level.sendParticles(ParticleTypes.PORTAL,
                            center.x, center.y, center.z, 12, 1.5D, 1.0D, 1.5D, 0.04D);
                    default -> { }
                }
            }
            if (age == ApexSequenceRules.FINAL_TICK) {
                level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                        SoundSource.PLAYERS, 1.0F, element == ApexElement.VOID ? 0.55F : 0.85F);
            }
        }

        private boolean valid(LivingEntity entity) {
            return entity != null && entity.isAlive() && !entity.isRemoved()
                    && entity.level() == level;
        }

        private void hurt(LivingEntity entity, float damage) {
            if (!valid(entity) || damage <= 0.0F) {
                return;
            }
            ApexDamageSource source = ApexDamageTypes.create(level, player);
            CombatAbilityEvents.runWithoutProcs(player, () -> entity.hurt(source, damage));
        }

        private void stripEquipment(LivingEntity entity) {
            if (!STRIPPED.containsKey(entity.getUUID())) {
                STRIPPED.put(entity.getUUID(), new EquipmentStrip(entity, player.getUUID()));
            }
        }

        private void applyProne(LivingEntity entity) {
            if (PRONE.containsKey(entity.getUUID())) {
                return;
            }
            boolean previousNoAi = entity instanceof Mob mob && mob.isNoAi();
            for (TargetState target : targets) {
                if (target.entity == entity) {
                    // The target was already rooted by this sequence. Preserve
                    // its pre-cinematic state instead of capturing NoAI=true.
                    previousNoAi = target.previousNoAi;
                    break;
                }
            }
            PRONE.put(entity.getUUID(), new ProneState(
                    entity, previousNoAi, player.getUUID()));
            if (entity instanceof Mob mob) {
                mob.setNoAi(true);
            }
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hurtMarked = true;
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    PRONE_TICKS, 255, false, true, true));
        }
    }

    private static final class TargetState {
        private final LivingEntity entity;
        private final ServerLevel level;
        private final Vec3 originalPosition;
        private final Vec3 originalMovement;
        private final boolean boss;
        private final boolean previousNoAi;

        private TargetState(LivingEntity entity) {
            this.entity = entity;
            this.level = entity.level() instanceof ServerLevel serverLevel ? serverLevel : null;
            this.originalPosition = entity.position();
            this.originalMovement = entity.getDeltaMovement();
            this.boss = BossProtection.isBoss(entity);
            this.previousNoAi = entity instanceof Mob mob && mob.isNoAi();
        }

        private void apply() {
            if (!valid()) {
                return;
            }
            if (!boss) {
                entity.teleportTo(originalPosition.x, originalPosition.y + NORMAL_LIFT_BLOCKS,
                        originalPosition.z);
            }
            root();
        }

        private void maintain(int age) {
            if (!valid()) {
                return;
            }
            if (!boss) {
                entity.teleportTo(originalPosition.x, originalPosition.y + NORMAL_LIFT_BLOCKS,
                        originalPosition.z);
            } else if (age % 3 == 0) {
                // Bosses remain grounded, damageable, and visibly bound.
                level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 0.4D,
                        entity.getZ(), 8, 0.65D, 0.35D, 0.65D, 0.025D);
            }
            root();
        }

        private void root() {
            if (entity instanceof Mob mob) {
                mob.setNoAi(true);
            }
            entity.setDeltaMovement(Vec3.ZERO);
            entity.hurtMarked = true;
        }

        private boolean valid() {
            return !entity.isRemoved() && entity.isAlive() && entity.level() == level;
        }

        private void restore() {
            if (!valid()) {
                return;
            }
            if (!boss) {
                entity.teleportTo(originalPosition.x, originalPosition.y, originalPosition.z);
            }
            entity.setDeltaMovement(originalMovement);
            if (entity instanceof Mob mob && !PRONE.containsKey(entity.getUUID())) {
                mob.setNoAi(previousNoAi);
            }
            entity.hurtMarked = true;
        }
    }

    private static final class EquipmentStrip {
        private final LivingEntity entity;
        private final UUID owner;
        private final List<SavedStack> saved = new ArrayList<>();
        private int remaining = STRIP_TICKS;

        private EquipmentStrip(LivingEntity entity, UUID owner) {
            this.entity = entity;
            this.owner = owner;
            save(entity, EquipmentSlot.HEAD);
            save(entity, EquipmentSlot.CHEST);
            save(entity, EquipmentSlot.LEGS);
            save(entity, EquipmentSlot.FEET);
            saveShield(entity, EquipmentSlot.MAINHAND);
            saveShield(entity, EquipmentSlot.OFFHAND);
        }

        private void saveShield(LivingEntity entity, EquipmentSlot slot) {
            if (entity.getItemBySlot(slot).is(Items.SHIELD)) {
                save(entity, slot);
            }
        }

        private void save(LivingEntity entity, EquipmentSlot slot) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                saved.add(new SavedStack(slot, stack.copy()));
                entity.setItemSlot(slot, ItemStack.EMPTY);
            }
        }

        private void restore() {
            if (entity.isRemoved() || !entity.isAlive()) {
                return;
            }
            for (SavedStack stack : saved) {
                if (entity.getItemBySlot(stack.slot).isEmpty()) {
                    entity.setItemSlot(stack.slot, stack.stack.copy());
                }
            }
            entity.hurtMarked = true;
        }
    }

    private static final class SavedStack {
        private final EquipmentSlot slot;
        private final ItemStack stack;

        private SavedStack(EquipmentSlot slot, ItemStack stack) {
            this.slot = slot;
            this.stack = stack;
        }
    }

    private static final class ProneState {
        private final LivingEntity entity;
        private final UUID owner;
        private final boolean previousNoAi;
        private int remaining = PRONE_TICKS;

        private ProneState(LivingEntity entity, boolean previousNoAi, UUID owner) {
            this.entity = entity;
            this.owner = owner;
            this.previousNoAi = previousNoAi;
        }

        private void restore() {
            if (entity instanceof Mob mob && !entity.isRemoved() && entity.isAlive()) {
                mob.setNoAi(previousNoAi);
                entity.hurtMarked = true;
            }
        }
    }

    private static final class SilenceState {
        private final LivingEntity entity;
        private final UUID owner;
        private final boolean previousFlag;
        private int remaining;

        private SilenceState(LivingEntity entity, int remaining, UUID owner,
                             boolean previousFlag) {
            this.entity = entity;
            this.remaining = remaining;
            this.owner = owner;
            this.previousFlag = previousFlag;
        }

        private void clear() {
            if (previousFlag) {
                entity.getPersistentData().putBoolean(SILENCE_KEY, true);
            } else {
                entity.getPersistentData().remove(SILENCE_KEY);
            }
        }
    }
}
