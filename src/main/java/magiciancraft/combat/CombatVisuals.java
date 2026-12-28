package magiciancraft.combat;

import magiciancraft.network.CombatVisualS2CPacket;
import magiciancraft.network.SkillNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

/** Server-emitted vanilla effects and optional client camera cues for combat. */
public final class CombatVisuals {
    private CombatVisuals() {
    }

    public static void levitationStart(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        levitationTick(target);
        send(owner, CombatVisualS2CPacket.Kind.LEVITATION_START, 0.35F);
    }

    /** Emits a rotating pair of magic trails and sparks around a suspended target. */
    public static void levitationTick(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double angle = level.getGameTime() * 0.35D + (target.getUUID().hashCode() & 0xFFFF) * 0.001D;
        for (int i = 0; i < 3; i++) {
            double current = angle + i * 2.0943951D;
            double x = target.getX() + Math.cos(current) * 0.45D;
            double y = target.getY() + target.getBbHeight() * 0.5D + Math.sin(current * 1.7D) * 0.25D;
            double z = target.getZ() + Math.sin(current) * 0.45D;
            level.sendParticles(i == 0 ? ParticleTypes.PORTAL : ParticleTypes.END_ROD,
                    x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.025D);
            if (i == 1) {
                level.sendParticles(ParticleTypes.SOUL, x, y + 0.2D, z,
                        1, 0.0D, 0.0D, 0.0D, 0.02D);
            }
        }
    }

    public static void levitationImpact(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double x = target.getX();
        double y = target.getY() + 0.15D;
        double z = target.getZ();
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6.0D;
            level.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.CLOUD,
                    x + Math.cos(angle) * 0.8D, y, z + Math.sin(angle) * 0.8D,
                    2, 0.15D, 0.1D, 0.15D, 0.04D);
        }
        level.sendParticles(ParticleTypes.SOUL, x, y + 0.5D, z,
                8, 0.35D, 0.35D, 0.35D, 0.04D);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 0.55F, 1.35F);
        send(owner, CombatVisualS2CPacket.Kind.LEVITATION_IMPACT, 0.55F);
    }

    /** Soul and magic dissolve used when a suspended target dies in mid-air. */
    public static void levitationDeath(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.5D;
        double z = target.getZ();
        level.sendParticles(ParticleTypes.SOUL, x, y, z,
                24, 0.45D, 0.65D, 0.45D, 0.05D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z,
                18, 0.35D, 0.55D, 0.35D, 0.04D);
        level.sendParticles(ParticleTypes.PORTAL, x, y, z,
                16, 0.5D, 0.6D, 0.5D, 0.03D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z,
                10, 0.35D, 0.5D, 0.35D, 0.02D);
        level.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 0.9F, 0.65F);
        level.playSound(null, target.blockPosition(), SoundEvents.WITHER_SHOOT,
                SoundSource.HOSTILE, 0.65F, 1.4F);
        send(owner, CombatVisualS2CPacket.Kind.LEVITATION_DEATH, 0.65F);
    }

    /** Dust/crit shockwave ring for the downward Slam impact. */
    public static void slamImpact(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double x = target.getX();
        double y = target.getY() + 0.1D;
        double z = target.getZ();
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8.0D;
            level.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.CLOUD,
                    x + Math.cos(angle) * 1.5D, y, z + Math.sin(angle) * 1.5D,
                    3, 0.2D, 0.12D, 0.2D, 0.05D);
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.25D, z,
                12, 0.5D, 0.2D, 0.5D, 0.03D);
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                SoundSource.HOSTILE, 1.1F, 0.65F);
        send(owner, CombatVisualS2CPacket.Kind.SLAM_IMPACT, 0.8F);
    }

    /** Flame, lava, ash and smoke plume with disintegration sounds. */
    public static void incineration(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.5D;
        double z = target.getZ();
        for (int i = 0; i < 4; i++) {
            double offset = (i - 1.5D) * 0.18D;
            level.sendParticles(ParticleTypes.FLAME, x + offset, y + i * 0.22D, z - offset,
                    8, 0.3D, 0.35D, 0.3D, 0.07D);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, x - offset, y + i * 0.3D, z + offset,
                    5, 0.3D, 0.4D, 0.3D, 0.025D);
            level.sendParticles(ParticleTypes.LAVA, x + offset, y, z + offset,
                    4, 0.25D, 0.15D, 0.25D, 0.04D);
            level.sendParticles(ParticleTypes.ASH, x, y + 0.4D + i * 0.2D, z,
                    3, 0.4D, 0.3D, 0.4D, 0.02D);
        }
        level.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 1.0F, 0.7F);
        level.playSound(null, target.blockPosition(), SoundEvents.WITHER_SHOOT,
                SoundSource.HOSTILE, 0.8F, 0.8F);
        send(owner, CombatVisualS2CPacket.Kind.INCINERATION, 0.55F);
    }

    /** Magic critical impact used when a boss is immune to an instant-kill proc. */
    public static void bossCritical(ServerPlayer owner, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        double x = target.getX();
        double y = target.getY() + target.getBbHeight() * 0.6D;
        double z = target.getZ();
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6.0D;
            level.sendParticles(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.PORTAL,
                    x + Math.cos(angle) * 0.75D, y + Math.sin(angle * 1.7D) * 0.35D,
                    z + Math.sin(angle) * 0.75D, 2, 0.12D, 0.18D, 0.12D, 0.035D);
        }
        level.sendParticles(ParticleTypes.CRIT, x, y, z, 20, 0.4D, 0.5D, 0.4D, 0.06D);
        level.sendParticles(ParticleTypes.SOUL, x, y + 0.25D, z, 8, 0.3D, 0.35D, 0.3D, 0.04D);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    private static void send(ServerPlayer owner, CombatVisualS2CPacket.Kind kind, float strength) {
        if (owner != null) {
            SkillNetwork.sendCombatVisual(owner, new CombatVisualS2CPacket(kind, strength));
        }
    }
}
