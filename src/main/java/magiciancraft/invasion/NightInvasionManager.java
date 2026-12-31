package magiciancraft.invasion;

import magiciancraft.MagicianCraft;
import magiciancraft.entity.MagicianItems;
import magiciancraft.entity.MagicianMobs;
import magiciancraft.entity.PlagueBomberEntity;
import magiciancraft.entity.SeismicJuggernaut;
import magiciancraft.entity.VoidFlyer;
import magiciancraft.entity.VoidHeraldEntity;
import magiciancraft.entity.VoidSnatcherEntity;
import magiciancraft.entity.VoidSorcererEntity;
import magiciancraft.experience.ExperienceCategory;
import magiciancraft.experience.ExperienceManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Server-owned Night Invasion waves, persistence, and corrupted-mob rewards. */
@Mod.EventBusSubscriber(modid = MagicianCraft.MODID)
public final class NightInvasionManager {
    public static final long DAY_LENGTH = 24000L;
    public static final long MIDNIGHT = 18000L;
    public static final int FIRST_INVASION_NIGHT = 2;
    public static final int MAX_INVASION_NIGHT = 50;
    public static final double MIN_SPAWN_RADIUS = 16.0D;
    public static final double MAX_SPAWN_RADIUS = 24.0D;
    private static final int[] BOSS_NIGHTS = {7, 14, 21, 28, 35, 42, 49};

    private static final String DATA_KEY = MagicianCraft.MODID + "_night_invasion";
    private static final String CORRUPTION_KEY = "MagicianCraftCorruption";
    private static final String NIGHT_KEY = "MagicianCraftNight";
    private static final String STATS_KEY = "MagicianCraftStatsApplied";
    private static final String DROP_KEY = "MagicianCraftRewardClaimed";
    private static final String XP_KEY = "MagicianCraftBonusXp";
    private static final String ZOMBIE_NAME_KEY = "entity.magiciancraft.corrupted_zombie";
    private static final String SKELETON_NAME_KEY = "entity.magiciancraft.corrupted_skeleton";
    private static final String JUGGERNAUT_NAME_KEY = "entity.magiciancraft.seismic_juggernaut";
    private static final String VOID_FLYER_NAME_KEY = "entity.magiciancraft.void_flyer";
    private static final String VOID_SNATCHER_NAME_KEY = "entity.magiciancraft.void_snatcher";
    private static final String VOID_HERALD_NAME_KEY = "entity.magiciancraft.boss_void_herald";
    private static final String BOMBER_NAME_KEY = "entity.magiciancraft.corrupted_bomber";
    private static final String SORCERER_NAME_KEY = "entity.magiciancraft.corrupted_sorcerer";
    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("4e7b3e1f-7b3f-4b2f-9f4f-000000000001");
    private static final UUID KNOCKBACK_MODIFIER_ID = UUID.fromString("4e7b3e1f-7b3f-4b2f-9f4f-000000000002");

    private NightInvasionManager() {
    }

    /** Day one is peaceful; exact midnights run continuously through Night 50. */
    public static boolean shouldTrigger(long dayTime) {
        int night = nightForDayTime(dayTime);
        return dayTime % DAY_LENGTH == MIDNIGHT
                && night >= FIRST_INVASION_NIGHT && night <= MAX_INVASION_NIGHT;
    }

    public static int nightForDayTime(long dayTime) {
        return (int) (dayTime / DAY_LENGTH) + 1;
    }

    /** The clarified base formula is 4 + (night * 1.2), rounded to a mob count. */
    public static int mobCountForNight(long night) {
        long safeNight = Math.max(FIRST_INVASION_NIGHT, night);
        return (int) Math.round(4.0D + safeNight * 1.2D);
    }

    /** Health and damage are flat through Night 7, then grow by 2.5% per night. */
    public static float healthScaleForNight(long night) {
        return progressionScaleForNight(night);
    }

    public static float damageScaleForNight(long night) {
        return progressionScaleForNight(night);
    }

    private static float progressionScaleForNight(long night) {
        long safeNight = Math.max(1L, night);
        return safeNight <= 7L ? 1.0F
                : 1.0F + 0.025F * (safeNight - 7L);
    }

    public static float bonusXpForNight(long night) {
        return 10.0F + 2.0F * Math.max(0L, night - FIRST_INVASION_NIGHT);
    }

    public static int juggernautCountForNight(long night) {
        if (night < 3) {
            return 0;
        }
        return night >= 5 ? 2 : 1;
    }

    public static int voidFlyerPackCountForNight(long night) {
        if (night < 4) {
            return 0;
        }
        return night >= 6 ? 2 : 1;
    }

    /** High-tier waves include a dedicated Snatcher group in addition to the base host. */
    public static int voidSnatcherCountForNight(long night) {
        if (night < 7) {
            return 0;
        }
        return Math.min(4, 1 + (int) ((night - 7L) / 7L));
    }

    public static int plagueBomberCountForNight(long night, int randomValue) {
        if (night < 8L) {
            return 0;
        }
        return boundedCount(2, 4, randomValue);
    }

    public static int voidSorcererCountForNight(long night, int randomValue) {
        if (night < 9L) {
            return 0;
        }
        return boundedCount(1, 2, randomValue);
    }

    public static int sorcererShardCount(int randomValue) {
        return boundedCount(2, 3, randomValue);
    }

    private static int boundedCount(int minimum, int maximum, int randomValue) {
        int roll = Math.max(0, Math.min(maximum - minimum, randomValue));
        return minimum + roll;
    }

    public static final float SORCERER_LAPIS_DROP_CHANCE = 0.35F;
    public static final float SORCERER_DIAMOND_DROP_CHANCE = 0.15F;

    public static boolean isHighTierNight(long night) {
        return night >= 7L;
    }

    /** randomValue is the vanilla nextInt(2) result: zero or one. */
    public static int voidFlyerPackSize(long night, int randomValue) {
        if (night < 4) {
            return 0;
        }
        return 2 + Math.max(0, Math.min(1, randomValue));
    }

    public static boolean isBossNight(long night) {
        return bossTierForNight(night) >= 0;
    }

    /** Zero-based tier: Night 7 is tier 0 and Night 49 is tier 6. */
    public static int bossTierForNight(long night) {
        for (int tier = 0; tier < BOSS_NIGHTS.length; tier++) {
            if (BOSS_NIGHTS[tier] == night) {
                return tier;
            }
        }
        return -1;
    }

    public static int bossHealthForNight(long night) {
        int tier = bossTierForNight(night);
        return tier < 0 ? 0 : VoidHeraldEntity.BASE_HEALTH + VoidHeraldEntity.HEALTH_PER_TIER * tier;
    }

    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.level instanceof ServerLevel level)
                || !Level.OVERWORLD.equals(level.dimension())) {
            return;
        }
        long dayTime = level.getDayTime();
        if (!shouldTrigger(dayTime)) {
            return;
        }
        long night = nightForDayTime(dayTime);
        List<ServerPlayer> recipients = new ArrayList<>();
        for (Player candidate : level.players()) {
            if (candidate instanceof ServerPlayer player && isActive(player, level)) {
                recipients.add(player);
            }
        }
        // Do not consume the once-per-night trigger for a completely empty
        // world. Recipients are captured together at the exact midnight tick.
        if (recipients.isEmpty()) {
            return;
        }
        InvasionSavedData saved = getSavedData(level);
        if (!saved.tryStartNight(night, dayTime)) {
            return;
        }
        for (ServerPlayer player : recipients) {
            triggerInvasion(level, player, night);
        }
        if (isBossNight(night)) {
            spawnVoidHerald(level, recipients.get(0), night);
        }
    }

    private static InvasionSavedData getSavedData(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                InvasionSavedData::new, InvasionSavedData::new, DATA_KEY);
    }

    private static boolean isActive(ServerPlayer player, ServerLevel level) {
        return player != null && player.level() == level && player.isAlive()
                && !player.isRemoved() && !player.isSpectator();
    }

    private static void triggerInvasion(ServerLevel level, ServerPlayer player, long night) {
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(),
                SoundSource.HOSTILE, 1.0F, 0.8F);
        Component title = Component.translatable("message.magiciancraft.night_invasion.title", night)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        String announcementKey = isHighTierNight(night)
                ? "message.magiciancraft.night_invasion.high_tier"
                : night >= 4 ? "message.magiciancraft.night_invasion.void_flyers"
                : night >= 3 ? "message.magiciancraft.night_invasion.juggernaut"
                : "message.magiciancraft.night_invasion.announcement";
        player.displayClientMessage(Component.translatable(announcementKey, night), false);

        int count = mobCountForNight(night);
        for (int i = 0; i < count; i++) {
            boolean skeleton = (i & 1) == 1;
            Mob mob = skeleton ? new Skeleton(EntityType.SKELETON, level)
                    : new Zombie(EntityType.ZOMBIE, level);
            BlockPos spawn = findSpawnPosition(level, player);
            if (spawn == null) {
                continue;
            }
            mob.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D,
                    level.getRandom().nextFloat() * 360.0F, 0.0F);
            corrupt(mob, player, night);
            level.addFreshEntity(mob);
        }
        if (night >= 3) {
            int brutes = juggernautCountForNight(night);
            for (int i = 0; i < brutes; i++) {
                spawnEscalation(new SeismicJuggernaut(
                        MagicianMobs.SEISMIC_JUGGERNAUT.get(), level), player, night, false);
            }
        }
        if (isHighTierNight(night)) {
            int snatchers = voidSnatcherCountForNight(night);
            for (int i = 0; i < snatchers; i++) {
                spawnEscalation(new VoidSnatcherEntity(
                        MagicianMobs.VOID_SNATCHER.get(), level), player, night, false);
            }
        }
        if (night >= 4) {
            int packs = voidFlyerPackCountForNight(night);
            for (int pack = 0; pack < packs; pack++) {
                int flyers = voidFlyerPackSize(night, level.getRandom().nextInt(2));
                for (int i = 0; i < flyers; i++) {
                    spawnEscalation(new VoidFlyer(MagicianMobs.VOID_FLYER.get(), level),
                            player, night, true);
                }
            }
        }
        if (night >= 8) {
            int bombers = plagueBomberCountForNight(night, level.getRandom().nextInt(3));
            for (int i = 0; i < bombers; i++) {
                spawnEscalation(new PlagueBomberEntity(
                        MagicianMobs.CORRUPTED_BOMBER.get(), level), player, night, false);
            }
        }
        if (night >= 9) {
            int sorcerers = voidSorcererCountForNight(night, level.getRandom().nextInt(2));
            for (int i = 0; i < sorcerers; i++) {
                spawnEscalation(new VoidSorcererEntity(
                        MagicianMobs.CORRUPTED_SORCERER.get(), level), player, night, false);
            }
        }
    }

    private static void spawnVoidHerald(ServerLevel level, ServerPlayer player, long night) {
        BlockPos spawn = findSpawnPosition(level, player);
        if (spawn == null) {
            return;
        }
        VoidHeraldEntity boss = new VoidHeraldEntity(MagicianMobs.VOID_HERALD.get(), level);
        boss.setMilestoneTier(bossTierForNight(night));
        boss.getPersistentData().putLong("MagicianCraftBossNight", night);
        boss.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D,
                level.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.setTarget(player);
        boss.setGlowingTag(true);
        if (level.addFreshEntity(boss)) {
            for (Player candidate : level.players()) {
                candidate.displayClientMessage(Component.translatable(
                        "message.magiciancraft.boss_milestone", night), false);
            }
        }
    }

    /** Marks a phase-three summons as an elite using the normal corruption rules. */
    public static void markEliteMinion(VoidSnatcherEntity minion, long night) {
        if (minion == null) {
            return;
        }
        long safeNight = Math.max(7L, night);
        CompoundTag data = minion.getPersistentData();
        data.putBoolean(CORRUPTION_KEY, true);
        data.putLong(NIGHT_KEY, safeNight);
        data.putFloat(XP_KEY, bonusXpForNight(safeNight));
        data.putBoolean(STATS_KEY, false);
        minion.setPersistenceRequired();
        minion.setGlowingTag(true);
        minion.setCustomName(Component.translatable(VOID_SNATCHER_NAME_KEY)
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        ensureStats(minion);
    }

    private static void spawnEscalation(Mob mob, ServerPlayer player, long night, boolean aerial) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos spawn = findSpawnPosition(level, player);
        if (spawn == null) {
            return;
        }
        double y = spawn.getY() + (aerial ? 8.0D
                : mob instanceof VoidSorcererEntity ? 1.25D : 0.0D);
        mob.moveTo(spawn.getX() + 0.5D, y, spawn.getZ() + 0.5D,
                level.getRandom().nextFloat() * 360.0F, 0.0F);
        corrupt(mob, player, night);
        level.addFreshEntity(mob);
    }

    private static BlockPos findSpawnPosition(ServerLevel level, ServerPlayer player) {
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = MIN_SPAWN_RADIUS + level.getRandom().nextDouble()
                    * (MAX_SPAWN_RADIUS - MIN_SPAWN_RADIUS);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * radius);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * radius);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockPos surface = new BlockPos(x, y, z);
            if (isSpawnable(level, surface)) {
                return surface;
            }
            if (isSpawnable(level, surface.above())) {
                return surface.above();
            }
        }
        return null;
    }

    private static boolean isSpawnable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isSolidRender(level, pos.below());
    }

    private static void corrupt(Mob mob, ServerPlayer player, long night) {
        CompoundTag data = mob.getPersistentData();
        data.putBoolean(CORRUPTION_KEY, true);
        data.putLong(NIGHT_KEY, night);
        data.putFloat(XP_KEY, bonusXpForNight(night));
        data.putBoolean(STATS_KEY, false);
        mob.setPersistenceRequired();
        mob.setGlowingTag(true);
        String nameKey = mob instanceof SeismicJuggernaut ? JUGGERNAUT_NAME_KEY
                : mob instanceof VoidFlyer ? VOID_FLYER_NAME_KEY
                : mob instanceof VoidSnatcherEntity ? VOID_SNATCHER_NAME_KEY
                : mob instanceof VoidHeraldEntity ? VOID_HERALD_NAME_KEY
                : mob instanceof PlagueBomberEntity ? BOMBER_NAME_KEY
                : mob instanceof VoidSorcererEntity ? SORCERER_NAME_KEY
                : mob instanceof Zombie ? ZOMBIE_NAME_KEY : SKELETON_NAME_KEY;
        mob.setCustomName(Component.translatable(nameKey)
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        ensureStats(mob);
        ensureGoal(mob);
        mob.setTarget(player);
    }

    /** Reapplies runtime goals after chunk/entity reloads without duplicating them. */
    private static void ensureGoal(Mob mob) {
        if (mob instanceof VoidHeraldEntity || mob instanceof VoidSnatcherEntity
                || mob instanceof PlagueBomberEntity || mob instanceof VoidSorcererEntity) {
            return;
        }
        if (mob instanceof SeismicJuggernaut juggernaut) {
            boolean attached = mob.goalSelector.getAvailableGoals().stream()
                    .anyMatch(wrapped -> wrapped.getGoal() instanceof PillarPoundGoal);
            if (!attached) {
                mob.goalSelector.addGoal(1, new PillarPoundGoal(juggernaut));
            }
            return;
        }
        if (mob instanceof VoidFlyer flyer) {
            boolean attached = mob.goalSelector.getAvailableGoals().stream()
                    .anyMatch(wrapped -> wrapped.getGoal() instanceof VoidFlyerDiveGoal);
            if (!attached) {
                mob.goalSelector.addGoal(1, new VoidFlyerDiveGoal(flyer));
            }
            return;
        }
        if (mob instanceof Phantom) {
            return;
        }
        boolean attached = mob.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof AntiPillarGoal);
        if (!attached) {
            mob.goalSelector.addGoal(2, new AntiPillarGoal(mob));
        }
    }

    private static void ensureStats(Mob mob) {
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(STATS_KEY)) {
            return;
        }
        long night = Math.max(FIRST_INVASION_NIGHT, data.getLong(NIGHT_KEY));
        float scale = healthScaleForNight(night);
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * scale);
            mob.setHealth((float) health.getBaseValue());
        }
        AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            damage.setBaseValue(damage.getBaseValue() * damageScaleForNight(night));
        }
        if (!(mob instanceof PlagueBomberEntity)) {
            addModifier(mob, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID,
                    "MagicianCraft Corruption Speed", 0.25D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        addModifier(mob, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_MODIFIER_ID,
                "MagicianCraft Corruption Resistance", 0.50D, AttributeModifier.Operation.ADDITION);
        data.putBoolean(STATS_KEY, true);
    }

    private static void addModifier(Mob mob, net.minecraft.world.entity.ai.attributes.Attribute attribute,
                                    UUID id, String name, double amount,
                                    AttributeModifier.Operation operation) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier previous = instance.getModifier(id);
        if (previous != null) {
            instance.removeModifier(previous);
        }
        instance.addPermanentModifier(new AttributeModifier(id, name, amount, operation));
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level) || !isCorrupted(mob)) {
            return;
        }
        ensureStats(mob);
        ensureGoal(mob);
        // Two eye-height portal particles read as a purple glow, while the
        // lower trail makes the corruption visible without custom renderers.
        if (Math.floorMod(level.getGameTime() + mob.getUUID().hashCode(), 4L) == 0L) {
            Vec3 eyes = mob.getEyePosition();
            level.sendParticles(ParticleTypes.PORTAL, eyes.x - 0.12D, eyes.y, eyes.z,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.PORTAL, eyes.x + 0.12D, eyes.y, eyes.z,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 0.25D, mob.getZ(),
                    2, 0.25D, 0.35D, 0.25D, 0.01D);
        }
    }

    public static boolean isCorrupted(Mob mob) {
        return mob != null && mob.getPersistentData().getBoolean(CORRUPTION_KEY);
    }

    /**
     * Client-safe corruption check. ForgeData is saved server-side but is not
     * automatically synced, so the synced translatable name is the visual
     * fallback for newly tracked and reloaded entities.
     */
    public static boolean isCorruptedVisual(Mob mob) {
        if (mob == null) {
            return false;
        }
        if (isCorrupted(mob)) {
            return true;
        }
        if (mob instanceof PlagueBomberEntity || mob instanceof VoidSorcererEntity) {
            return true;
        }
        if (!(mob instanceof Zombie) && !(mob instanceof Skeleton) && !(mob instanceof Phantom)) {
            return false;
        }
        Component name = mob.getCustomName();
        if (name == null) {
            return false;
        }
        if (name.getContents() instanceof TranslatableContents translatable) {
            String key = translatable.getKey();
            if (ZOMBIE_NAME_KEY.equals(key) || SKELETON_NAME_KEY.equals(key)
                    || JUGGERNAUT_NAME_KEY.equals(key) || VOID_FLYER_NAME_KEY.equals(key)
                    || VOID_SNATCHER_NAME_KEY.equals(key) || VOID_HERALD_NAME_KEY.equals(key)) {
                return true;
            }
        }
        return name.getString().equals(Component.translatable(ZOMBIE_NAME_KEY).getString())
                || name.getString().equals(Component.translatable(SKELETON_NAME_KEY).getString())
                || name.getString().equals(Component.translatable(JUGGERNAUT_NAME_KEY).getString())
                || name.getString().equals(Component.translatable(VOID_FLYER_NAME_KEY).getString())
                || name.getString().equals(Component.translatable(VOID_SNATCHER_NAME_KEY).getString())
                || name.getString().equals(Component.translatable(VOID_HERALD_NAME_KEY).getString());
    }

    @SubscribeEvent
    public static void livingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !isCorrupted(mob)
                || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(DROP_KEY)) {
            return;
        }
        boolean sorcerer = mob instanceof VoidSorcererEntity;
        int shardCount = sorcerer ? sorcererShardCount(level.getRandom().nextInt(2)) : 1;
        ItemEntity shard = new ItemEntity(level, mob.getX(), mob.getY() + 0.5D, mob.getZ(),
                new ItemStack(MagicianItems.CORRUPTION_SHARD.get(), shardCount));
        event.getDrops().add(shard);
        if (sorcerer) {
            if (level.getRandom().nextFloat() < SORCERER_LAPIS_DROP_CHANCE) {
                event.getDrops().add(new ItemEntity(level, mob.getX(), mob.getY() + 0.5D, mob.getZ(),
                        new ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI)));
            }
            if (level.getRandom().nextFloat() < SORCERER_DIAMOND_DROP_CHANCE) {
                event.getDrops().add(new ItemEntity(level, mob.getX(), mob.getY() + 0.5D, mob.getZ(),
                        new ItemStack(net.minecraft.world.item.Items.DIAMOND)));
            }
        }
        data.putBoolean(DROP_KEY, true);

        ServerPlayer recipient = event.getSource().getEntity() instanceof ServerPlayer player
                ? player : findNearbyPlayer(level, mob);
        if (recipient != null) {
            float bonus = data.getFloat(XP_KEY);
            if (bonus <= 0.0F) {
                bonus = bonusXpForNight(data.getLong(NIGHT_KEY));
            }
            if (sorcerer) {
                bonus += VoidSorcererEntity.MAGIC_XP_BONUS;
            }
            ExperienceManager.addXp(recipient, ExperienceCategory.MAGIC, bonus);
            recipient.displayClientMessage(Component.translatable(
                    "message.magiciancraft.corruption_xp", bonus), true);
        }
    }

    private static ServerPlayer findNearbyPlayer(ServerLevel level, Mob mob) {
        ServerPlayer nearest = null;
        double distance = 24.0D * 24.0D;
        for (Player candidate : level.players()) {
            if (candidate instanceof ServerPlayer player && isActive(player, level)
                    && mob.distanceToSqr(player) <= distance) {
                nearest = player;
                distance = mob.distanceToSqr(player);
            }
        }
        return nearest;
    }

    /** World-saved once-per-night progress, independent of loaded player entities. */
    private static final class InvasionSavedData extends SavedData {
        private static final String LAST_NIGHT_KEY = "LastInvasionNight";
        private static final String LAST_DAY_TIME_KEY = "LastInvasionDayTime";
        private long lastNight;
        private long lastDayTime = Long.MIN_VALUE;

        private InvasionSavedData() {
        }

        private InvasionSavedData(CompoundTag tag) {
            lastNight = tag.getLong(LAST_NIGHT_KEY);
            lastDayTime = tag.contains(LAST_DAY_TIME_KEY)
                    ? tag.getLong(LAST_DAY_TIME_KEY) : Long.MIN_VALUE;
        }

        private boolean tryStartNight(long night, long dayTime) {
            if (night <= lastNight) {
                return false;
            }
            lastNight = night;
            lastDayTime = dayTime;
            setDirty();
            return true;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putLong(LAST_NIGHT_KEY, lastNight);
            tag.putLong(LAST_DAY_TIME_KEY, lastDayTime);
            return tag;
        }
    }
}
