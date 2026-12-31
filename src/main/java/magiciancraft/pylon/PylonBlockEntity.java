package magiciancraft.pylon;

import magiciancraft.mana.ManaManager;
import magiciancraft.skills.SkillCapabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/** Server-ticked aura, persistence, and damage state for a pylon. */
public final class PylonBlockEntity extends BlockEntity {
    public static final float LAPIS_MANA_PER_SECOND = 4.0F;
    public static final float REDSTONE_DAMAGE = 4.0F;
    public static final int REDSTONE_SLOWNESS_AMPLIFIER = 1;
    private static final String OWNER_KEY = "PylonOwner";
    private static final String ACTIVE_KEY = "PylonActive";
    private static final String DORMANT_KEY = "PylonDormant";
    private static final String HEALTH_KEY = "PylonHealth";

    private final DustParticleOptions blueSpiral =
            new DustParticleOptions(new Vector3f(0.12F, 0.32F, 1.0F), 0.9F);
    private final DustParticleOptions redstoneSpark =
            new DustParticleOptions(new Vector3f(1.0F, 0.04F, 0.02F), 1.0F);
    private UUID owner;
    private boolean active;
    private boolean dormant;
    private int health = PylonType.IRON_HEALTH;

    public PylonBlockEntity(BlockPos pos, BlockState state) {
        super(Pylons.PYLON_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  PylonBlockEntity pylon) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        PylonType type = pylon.getPylonType();
        if (type == null) {
            return;
        }
        long time = serverLevel.getGameTime();
        if (Math.floorMod(time + pos.asLong(), 100L) == 0L) {
            PylonNetwork.reconcile(serverLevel);
            pylon.checkOwnerAccess(serverLevel);
        }
        if (!pylon.active) {
            if (pylon.dormant && Math.floorMod(time + pos.asLong(), 10L) == 0L) {
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                        pos.getX() + 0.5D, pos.getY() + 1.1D, pos.getZ() + 0.5D,
                        2, 0.18D, 0.25D, 0.18D, 0.01D);
            }
            return;
        }
        switch (type) {
            case LAPIS -> pylon.tickLapis(serverLevel, pos, time);
            case REDSTONE -> pylon.tickRedstone(serverLevel, pos, time);
            case IRON -> {
                // Iron targeting is performed by PylonAttackGoal on corrupted mobs.
            }
        }
    }

    private void tickLapis(ServerLevel level, BlockPos pos, long time) {
        if (Math.floorMod(time + pos.asLong(), 20L) == 0L) {
            Vec3 center = Vec3.atCenterOf(pos);
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(center) <= PylonType.LAPIS.radius()
                        * PylonType.LAPIS.radius()) {
                    SkillCapabilities.get(player).ifPresent(data ->
                            ManaManager.restoreActive(player, data, LAPIS_MANA_PER_SECOND));
                }
            }
        }
        if (Math.floorMod(time + pos.asLong(), 4L) == 0L) {
            double angle = (time + pos.asLong()) * 0.17D;
            for (int i = 0; i < 8; i++) {
                double a = angle + i * Math.PI / 4.0D;
                double radius = 0.65D + (i % 3) * 0.22D;
                level.sendParticles(blueSpiral,
                        pos.getX() + 0.5D + Math.cos(a) * radius,
                        pos.getY() + 0.35D + (i % 4) * 0.22D,
                        pos.getZ() + 0.5D + Math.sin(a) * radius,
                        1, 0.0D, 0.03D, 0.0D, 0.0D);
            }
        }
    }

    private void tickRedstone(ServerLevel level, BlockPos pos, long time) {
        if (Math.floorMod(time + pos.asLong(), PylonType.REDSTONE.pulseTicks()) == 0L) {
            Vec3 center = Vec3.atCenterOf(pos);
            AABB area = new AABB(pos).inflate(PylonType.REDSTONE.radius());
            for (Mob mob : level.getEntitiesOfClass(Mob.class, area,
                    mob -> mob.isAlive() && (mob instanceof Enemy
                            || magiciancraft.invasion.NightInvasionManager.isCorrupted(mob))
                            && mob.distanceToSqr(center) <= PylonType.REDSTONE.radius()
                            * PylonType.REDSTONE.radius())) {
                mob.hurt(level.damageSources().magic(), REDSTONE_DAMAGE);
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        100, REDSTONE_SLOWNESS_AMPLIFIER));
            }
            for (int i = 0; i < 18; i++) {
                double angle = i * Math.PI * 2.0D / 18.0D;
                level.sendParticles(redstoneSpark,
                        pos.getX() + 0.5D + Math.cos(angle) * 1.1D,
                        pos.getY() + 0.3D + (i % 3) * 0.25D,
                        pos.getZ() + 0.5D + Math.sin(angle) * 1.1D,
                        1, 0.12D, 0.08D, 0.12D, 0.0D);
            }
        }
    }

    private void checkOwnerAccess(ServerLevel level) {
        if (owner == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null && !PylonAccess.canUse(player)) {
            setActive(false);
            setDormant(true);
        }
    }

    public PylonType getPylonType() {
        if (getBlockState().getBlock() instanceof PylonBlock block) {
            return block.getType();
        }
        return null;
    }

    public UUID getOwner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
        if (active) {
            this.dormant = false;
        }
        if (owner != null && getPylonType() != null && level instanceof ServerLevel serverLevel) {
            PylonNetwork.setActive(serverLevel, worldPosition, owner, getPylonType(), active);
        }
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public boolean isDormant() {
        return dormant;
    }

    public void setDormant(boolean dormant) {
        this.dormant = dormant;
        setChanged();
    }

    public int getHealth() {
        return health;
    }

    public void damage(int amount) {
        if (amount <= 0 || health <= 0) {
            return;
        }
        health = Math.max(0, health - amount);
        setChanged();
        if (health == 0 && level != null && !level.isClientSide) {
            level.destroyBlock(worldPosition, true);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (owner != null && level instanceof ServerLevel serverLevel && getPylonType() != null) {
            boolean overloaded = PylonNetwork.register(serverLevel, worldPosition, owner, getPylonType());
            if (overloaded) {
                active = false;
                dormant = true;
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID(OWNER_KEY, owner);
        }
        tag.putBoolean(ACTIVE_KEY, active);
        tag.putBoolean(DORMANT_KEY, dormant);
        tag.putInt(HEALTH_KEY, health);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID(OWNER_KEY) ? tag.getUUID(OWNER_KEY) : null;
        active = tag.getBoolean(ACTIVE_KEY);
        dormant = tag.getBoolean(DORMANT_KEY);
        health = tag.contains(HEALTH_KEY) ? tag.getInt(HEALTH_KEY) : PylonType.IRON_HEALTH;
    }
}
