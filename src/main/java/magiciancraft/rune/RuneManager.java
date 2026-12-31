package magiciancraft.rune;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.invasion.NightInvasionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Server-only rune triggering, area effects, and Vulnerability damage handling. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class RuneManager {
    private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(
            new Vector3f(0.55F, 0.05F, 0.95F), 1.0F);

    private RuneManager() {
    }

    /** Called by the block callback and by the standing-on-rune fallback below. */
    public static boolean tryTrigger(Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof Mob mob)
                || !isHostile(mob)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        RuneType type = Runes.typeForBlock(state.getBlock());
        if (type == null) {
            return false;
        }
        // Remove first: entityInside and the fallback can both run in one tick.
        if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) {
            return false;
        }
        Vec3 center = new Vec3(pos.getX() + 0.5D, pos.getY() + 0.0625D, pos.getZ() + 0.5D);
        switch (type) {
            case BLAST -> blast(serverLevel, pos, center, mob);
            case BINDING -> binding(serverLevel, pos, center, mob);
            case EXHAUSTION -> exhaustion(serverLevel, pos, center);
        }
        return true;
    }

    /** Hostile monsters and explicitly corrupted mobs; players/passive animals never trigger. */
    public static boolean isHostile(Mob mob) {
        return mob != null && mob.isAlive() && !mob.isRemoved()
                && (mob instanceof Enemy || NightInvasionManager.isCorrupted(mob));
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level) || !isHostile(mob)) {
            return;
        }
        BlockPos feet = mob.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 0; dy++) {
                    BlockPos pos = feet.offset(dx, dy, dz);
                    if (Runes.typeForBlock(level.getBlockState(pos).getBlock()) == null
                            || !isSteppingOn(mob, pos)) {
                        continue;
                    }
                    tryTrigger(level, pos, mob);
                    return;
                }
            }
        }
    }

    private static boolean isSteppingOn(Mob mob, BlockPos pos) {
        AABB touchArea = new AABB(pos).inflate(0.15D);
        return mob.getBoundingBox().intersects(touchArea)
                && mob.getY() >= pos.getY() - 0.25D
                && mob.getY() <= pos.getY() + 0.60D;
    }

    private static void blast(ServerLevel level, BlockPos pos, Vec3 center, Mob trigger) {
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 1.0F, 0.82F);
        emitBlastParticles(level, center);
        for (Mob mob : hostilesNear(level, pos, RuneRules.BLAST_RADIUS)) {
            // A Bomber can be forced into its caustic detonation before the
            // rune's damage would otherwise kill it.
            if (mob instanceof PlagueBomberEntity bomber) {
                bomber.onBlastRune();
            }
            if (!mob.isAlive() || mob.isRemoved()) {
                continue;
            }
            mob.hurt(level.damageSources().magic(), RuneRules.BLAST_DAMAGE);
            if (mob.isAlive() && !mob.isRemoved()) {
                Vec3 away = mob.position().subtract(center).multiply(1.0D, 0.0D, 1.0D);
                if (away.lengthSqr() > 1.0E-6D) {
                    away = away.normalize().scale(0.35D);
                }
                mob.setDeltaMovement(mob.getDeltaMovement().add(away.x, 0.85D, away.z));
                mob.hurtMarked = true;
            }
        }
        // The trigger is included even if a mod moved it between query and effect.
        if (trigger.isAlive() && !trigger.isRemoved()
                && trigger.distanceToSqr(center) > RuneRules.BLAST_RADIUS * RuneRules.BLAST_RADIUS) {
            trigger.hurt(level.damageSources().magic(), RuneRules.BLAST_DAMAGE);
        }
    }

    private static void binding(ServerLevel level, BlockPos pos, Vec3 center, Mob trigger) {
        level.playSound(null, pos, SoundEvents.CHAIN_FALL,
                SoundSource.HOSTILE, 1.0F, 0.72F);
        RuneRootManager.root(trigger);
        drawChains(level, center, trigger);
        List<Mob> adjacent = hostilesNear(level, pos, RuneRules.BINDING_RADIUS);
        adjacent.remove(trigger);
        adjacent.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(center)));
        int count = Math.min(RuneRules.BINDING_ADJACENT_LIMIT, adjacent.size());
        for (int i = 0; i < count; i++) {
            Mob mob = adjacent.get(i);
            RuneRootManager.root(mob);
            drawChains(level, center, mob);
        }
    }

    private static void exhaustion(ServerLevel level, BlockPos pos, Vec3 center) {
        for (Mob mob : hostilesNear(level, pos, RuneRules.EXHAUSTION_RADIUS)) {
            stripArmor(mob);
            mob.addEffect(new MobEffectInstance(RuneEffects.VULNERABILITY.get(),
                    RuneRules.EXHAUSTION_DURATION_TICKS, 0, false, true, true));
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,
                    RuneRules.EXHAUSTION_DURATION_TICKS, RuneRules.SECOND_EFFECT_AMPLIFIER,
                    false, true, true));
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    RuneRules.EXHAUSTION_DURATION_TICKS, RuneRules.SECOND_EFFECT_AMPLIFIER,
                    false, true, true));
            emitSiphonParticles(level, mob);
        }
        level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW,
                SoundSource.HOSTILE, 0.8F, 0.65F);
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI * 2.0D / 24.0D;
            level.sendParticles(ParticleTypes.WITCH,
                    center.x + Math.cos(angle) * 0.8D, center.y + 0.25D + (i % 4) * 0.18D,
                    center.z + Math.sin(angle) * 0.8D, 1, 0.08D, 0.12D, 0.08D, 0.01D);
        }
    }

    private static List<Mob> hostilesNear(ServerLevel level, BlockPos pos, double radius) {
        List<Mob> result = new ArrayList<>(level.getEntitiesOfClass(Mob.class,
                new AABB(pos).inflate(radius), RuneManager::isHostile));
        Vec3 center = new Vec3(pos.getX() + 0.5D, pos.getY() + 0.0625D, pos.getZ() + 0.5D);
        result.removeIf(mob -> mob.distanceToSqr(center) > radius * radius);
        return result;
    }

    private static void stripArmor(Mob mob) {
        for (EquipmentSlot slot : new EquipmentSlot[] {
                EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
            if (!mob.getItemBySlot(slot).isEmpty()) {
                mob.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    private static void drawChains(ServerLevel level, Vec3 start, Mob target) {
        Vec3 end = target.getEyePosition();
        Vec3 delta = end.subtract(start);
        for (int i = 0; i <= 16; i++) {
            Vec3 point = start.add(delta.scale(i / 16.0D));
            level.sendParticles(i % 3 == 0 ? PURPLE_DUST : ParticleTypes.PORTAL,
                    point.x, point.y, point.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.sendParticles(ParticleTypes.END_ROD, end.x, end.y, end.z,
                8, 0.25D, 0.35D, 0.25D, 0.01D);
    }

    private static void emitBlastParticles(ServerLevel level, Vec3 center) {
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.4D, center.z,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.3D, center.z,
                18, 0.45D, 0.30D, 0.45D, 0.02D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y + 0.4D, center.z,
                12, 0.40D, 0.35D, 0.40D, 0.01D);
    }

    private static void emitSiphonParticles(ServerLevel level, Mob mob) {
        level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 0.8D, mob.getZ(),
                10, 0.30D, 0.45D, 0.30D, 0.01D);
        level.sendParticles(PURPLE_DUST, mob.getX(), mob.getY() + 0.4D, mob.getZ(),
                8, 0.25D, 0.35D, 0.25D, 0.01D);
    }

    @SubscribeEvent
    public static void livingHurt(LivingHurtEvent event) {
        if (!event.getEntity().hasEffect(RuneEffects.VULNERABILITY.get())) {
            return;
        }
        boolean magic = event.getSource().is(DamageTypes.MAGIC)
                || event.getSource().is(DamageTypes.INDIRECT_MAGIC);
        float adjusted = RuneRules.magicDamageAfterVulnerability(
                event.getAmount(), magic, true);
        if (adjusted != event.getAmount()) {
            event.setAmount(adjusted);
        }
    }
}
