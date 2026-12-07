package com.tempestwings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.tempestwings.mixin.MannequinAccessor;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.decoration.MannequinEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

/**
 * The sparring partner: a vanilla mannequin (player model, equipment, health, knockback, totems) that this class
 * steers once per server tick. Mannequins have no AI of their own, so nothing fights the steering. Server thread only.
 *
 * <p>Its hits use the player-attack damage type with a position and no attacker: your armour, shield and knockback
 * apply as usual, and the world difficulty (including Peaceful) does not scale or cancel them.
 */
final class PracticeBot {
    private static PracticeBot current;

    private final MannequinEntity bot;
    private final UUID owner;
    private final int mode;
    private final BotCommand.Level tune;
    private final String material;

    private int attackCooldown;
    private int leapCooldown;
    private int leapAge = -1; // -1 = not leaping
    private double apexY;
    private int strafeDir = 1;
    private int strafeTicks;
    private int retreatTicks;
    private boolean eating;
    private int apples;
    private int totems;
    private int totemWait;
    private EndCrystalEntity crystal;
    private BlockPos obsidian;
    private int fuse;
    private int crystalCooldown;

    private PracticeBot(MannequinEntity bot, UUID owner, int level, int mode, String material) {
        this.bot = bot;
        this.owner = owner;
        this.mode = mode;
        this.material = material;
        this.tune = BotCommand.level(level);
        this.apples = tune.apples();
        this.totems = tune.totems();
        this.leapCooldown = tune.leapTicks();
    }

    static void summon(MinecraftServer server, ServerPlayerEntity player, int level, int mode, int gear,
                       float health) {
        removeAll(server);
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        MannequinEntity bot = (MannequinEntity) EntityType.MANNEQUIN.create(world, SpawnReason.COMMAND);
        if (bot == null) {
            return;
        }
        int m = BotCommand.clamp(mode, BotCommand.MODES);
        String material = BotCommand.material(gear, level);

        double yaw = Math.toRadians(player.getYaw());
        bot.refreshPositionAndAngles(player.getX() - Math.sin(yaw) * 3, player.getY(),
                player.getZ() + Math.cos(yaw) * 3, player.getYaw() + 180f, 0f);
        if (!world.isSpaceEmpty(bot)) {
            bot.refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(), player.getYaw() + 180f, 0f);
        }

        bot.setCustomName(Text.literal("PvP Bot (" + BotCommand.LEVELS.get(BotCommand.clamp(level, BotCommand.LEVELS))
                + ", " + BotCommand.MODES.get(m) + ")"));
        bot.setCustomNameVisible(true);
        ((MannequinAccessor) bot).tempest$setHideDescription(true);
        bot.addCommandTag(BotCommand.TAG);
        bot.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(health);
        bot.setHealth(health);
        bot.equipStack(EquipmentSlot.HEAD, stack(material + "_helmet"));
        bot.equipStack(EquipmentSlot.CHEST, stack(material + "_chestplate"));
        bot.equipStack(EquipmentSlot.LEGS, stack(material + "_leggings"));
        bot.equipStack(EquipmentSlot.FEET, stack(material + "_boots"));
        bot.equipStack(EquipmentSlot.MAINHAND, stack(BotCommand.weapon(m, material)));

        PracticeBot practice = new PracticeBot(bot, player.getUuid(), level, m, material);
        if (practice.usesTotems()) {
            bot.equipStack(EquipmentSlot.OFFHAND, stack("totem_of_undying"));
        }
        world.spawnEntity(bot);
        current = practice;
        player.sendMessage(Text.literal("Practice bot ready"), true);
    }

    /** Removes the bot, its crystal and obsidian, and any tagged leftovers (including old zombie bots). */
    static void removeAll(MinecraftServer server) {
        if (current != null) {
            current.clearCrystal();
            current.bot.discard();
            current = null;
        }
        for (ServerWorld world : server.getWorlds()) {
            List<Entity> tagged = new ArrayList<>();
            for (Entity e : world.iterateEntities()) {
                if (e.getCommandTags().contains(BotCommand.TAG)) {
                    tagged.add(e);
                }
            }
            tagged.forEach(Entity::discard);
        }
    }

    static void tick(MinecraftServer server) {
        PracticeBot p = current;
        if (p == null) {
            return;
        }
        if (p.bot.isRemoved() || !p.bot.isAlive()) {
            p.clearCrystal();
            current = null;
            return;
        }
        ServerPlayerEntity target = server.getPlayerManager().getPlayer(p.owner);
        if (target == null || target.getEntityWorld() != p.bot.getEntityWorld()) {
            p.clearCrystal();
            return;
        }
        p.think((ServerWorld) p.bot.getEntityWorld(), target);
    }

    private boolean usesTotems() {
        return mode == BotCommand.MACE || mode == BotCommand.SPEAR || mode == BotCommand.CRYSTAL;
    }

    private void think(ServerWorld world, ServerPlayerEntity target) {
        refillTotem();
        boolean fighting = WingConfig.botMoves && target.isAlive() && !target.isSpectator();
        if (crystal != null) {
            tickCrystal(world, fighting);
        }
        if (!fighting) {
            leapAge = -1;
            return;
        }

        double dx = target.getX() - bot.getX();
        double dz = target.getZ() - bot.getZ();
        double dist = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        if (dist > 32) {
            return;
        }
        double fx = dx / dist;
        double fz = dz / dist;
        face(target, fx, fz, dist);

        attackCooldown = Math.max(0, attackCooldown - 1);
        leapCooldown = Math.max(0, leapCooldown - 1);
        crystalCooldown = Math.max(0, crystalCooldown - 1);
        retreatTicks = Math.max(0, retreatTicks - 1);

        if (leapAge >= 0) {
            tickLeap(world, target, fx, fz, dist);
            return;
        }
        if (bot.hurtTime == 9) {
            strafeDir = -strafeDir; // react to being hit: change direction
        }
        if (bot.hurtTime > 10 - tune.stagger()) {
            return; // still reeling: let the knockback play out
        }
        tickEating();
        move(fx, fz, dist);
        if (eating) {
            return;
        }

        boolean mace = mode == BotCommand.MACE || mode == BotCommand.SPEAR;
        if (mace && leapCooldown == 0 && bot.isOnGround() && dist > 2 && dist < 9) {
            startLeap(fx, fz, dist);
            return;
        }
        if (mode == BotCommand.CRYSTAL && crystal == null && crystalCooldown == 0 && dist > 2 && dist < 6) {
            placeCrystal(world, target, fx, fz);
        }
        attack(world, target);
    }

    private void face(ServerPlayerEntity target, double fx, double fz, double dist) {
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.getEyeY() - bot.getEyeY(), dist));
        bot.setYaw(yaw);
        bot.setHeadYaw(yaw);
        bot.setBodyYaw(yaw);
        bot.setPitch(pitch);
    }

    private void move(double fx, double fz, double dist) {
        if (!bot.isOnGround()) {
            return; // keep momentum in the air
        }
        double ideal = mode == BotCommand.SPEAR ? 3.5 : mode == BotCommand.CRYSTAL ? 4.0 : 2.2;
        double forward = dist > ideal + 0.4 ? 1 : dist < ideal - 0.6 ? -0.6 : 0;
        if (eating || retreatTicks > 0) {
            forward = -0.8;
        }
        if (--strafeTicks <= 0) {
            strafeTicks = 15 + ThreadLocalRandom.current().nextInt(30);
            strafeDir = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
        }
        double side = tune.strafes() && dist < 6 ? 0.7 * strafeDir : 0;
        double x = fx * forward - fz * side;
        double z = fz * forward + fx * side;
        double len = Math.sqrt(x * x + z * z);
        double speed = tune.speed() * (eating ? 0.5 : 1);
        double k = len > 1 ? speed / len : speed;
        double vy = bot.horizontalCollision && len > 0 ? 0.42 : bot.getVelocity().y; // hop up one block
        bot.setVelocity(x * k, vy, z * k);
    }

    private boolean inReach(ServerPlayerEntity target, double reach) {
        Vec3d eye = bot.getEyePos();
        Box box = target.getBoundingBox();
        double x = MathHelper.clamp(eye.x, box.minX, box.maxX) - eye.x;
        double y = MathHelper.clamp(eye.y, box.minY, box.maxY) - eye.y;
        double z = MathHelper.clamp(eye.z, box.minZ, box.maxZ) - eye.z;
        return x * x + y * y + z * z <= reach * reach && bot.canSee(target);
    }

    private void attack(ServerWorld world, ServerPlayerEntity target) {
        double reach = mode == BotCommand.SPEAR ? 4.2 : 3.0;
        // better bots hop first so the hit lands while falling (a critical hit)
        if (tune.tactics() && attackCooldown == 4 && bot.isOnGround() && inReach(target, reach)
                && ThreadLocalRandom.current().nextFloat() < 0.4f) {
            Vec3d v = bot.getVelocity();
            bot.setVelocity(v.x, 0.42, v.z);
        }
        if (attackCooldown > 0 || !inReach(target, reach)) {
            return;
        }
        attackCooldown = tune.attackTicks() + ThreadLocalRandom.current().nextInt(4);
        bot.swingHand(Hand.MAIN_HAND);
        if (ThreadLocalRandom.current().nextFloat() > tune.hitChance()) {
            return; // a miss: the bot is not meant to be perfect
        }
        float damage = BotCommand.meleeDamage(mode, material);
        if (!bot.isOnGround() && bot.getVelocity().y < 0) {
            damage *= 1.5f;
            sound(world, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT);
        }
        if (mode == BotCommand.AXE && target.isBlocking()) {
            target.getItemCooldownManager().set(target.getActiveItem(), 100); // axes disable shields
            target.stopUsingItem();
        }
        target.damage(world, hitSource(world, bot.getEntityPos()), damage);
        if (tune.tactics()) {
            retreatTicks = 6;
        }
    }

    private void startLeap(double fx, double fz, double dist) {
        double push = Math.min(0.6, dist / 16);
        bot.setVelocity(fx * push, tune.leap(), fz * push);
        if (mode == BotCommand.SPEAR) {
            bot.equipStack(EquipmentSlot.MAINHAND, stack("mace"));
        }
        leapAge = 0;
        apexY = bot.getY();
    }

    private void tickLeap(ServerWorld world, ServerPlayerEntity target, double fx, double fz, double dist) {
        leapAge++;
        apexY = Math.max(apexY, bot.getY());
        bot.fallDistance = 0; // mace users take no fall damage on a leap
        Vec3d v = bot.getVelocity();
        double push = Math.min(0.35, dist / 8);
        bot.setVelocity(fx * push, v.y, fz * push);

        boolean falling = v.y < 0;
        if (falling && inReach(target, 3.2)) {
            bot.swingHand(Hand.MAIN_HAND);
            if (ThreadLocalRandom.current().nextFloat() <= tune.hitChance()) {
                target.damage(world, hitSource(world, bot.getEntityPos()), BotCommand.smashDamage(apexY - bot.getY()));
                sound(world, SoundEvents.ITEM_MACE_SMASH_GROUND);
                bot.setVelocity(-fx * 0.2, 0.4, -fz * 0.2);
            }
            endLeap();
        } else if (leapAge > 5 && bot.isOnGround()) {
            endLeap();
        }
    }

    private void endLeap() {
        leapAge = -1;
        leapCooldown = tune.leapTicks();
        bot.equipStack(EquipmentSlot.MAINHAND, stack(BotCommand.weapon(mode, material)));
    }

    private void tickEating() {
        if (eating) {
            if (!bot.isUsingItem()) {
                eating = false;
                bot.equipStack(EquipmentSlot.MAINHAND, stack(BotCommand.weapon(mode, material)));
            }
        } else if (apples > 0 && bot.getHealth() < bot.getMaxHealth() * 0.4f) {
            apples--;
            eating = true;
            bot.equipStack(EquipmentSlot.MAINHAND, stack("golden_apple"));
            bot.setCurrentHand(Hand.MAIN_HAND); // vanilla eating: animation, time and effects
        }
    }

    private void refillTotem() {
        if (!usesTotems() || totems <= 1 || !bot.getOffHandStack().isEmpty()) {
            totemWait = 0;
        } else if (++totemWait >= tune.totemDelay()) {
            totems--;
            totemWait = 0;
            bot.equipStack(EquipmentSlot.OFFHAND, stack("totem_of_undying"));
        }
    }

    /** Obsidian plus crystal between you and the bot, only where there is already empty air on solid ground. */
    private void placeCrystal(ServerWorld world, ServerPlayerEntity target, double fx, double fz) {
        BlockPos pos = BlockPos.ofFloored(target.getX() - fx * 1.6, target.getY(), target.getZ() - fz * 1.6);
        if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.up()).isAir()
                || world.getBlockState(pos.down()).isAir()
                || bot.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) > 30
                || !world.getOtherEntities(null, new Box(pos).stretch(0, 1, 0)).isEmpty()) {
            return;
        }
        world.setBlockState(pos, Blocks.OBSIDIAN.getDefaultState());
        obsidian = pos;
        crystal = new EndCrystalEntity(world, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        crystal.setShowBottom(false);
        crystal.addCommandTag(BotCommand.TAG);
        world.spawnEntity(crystal);
        fuse = tune.crystalFuse();
        bot.swingHand(Hand.MAIN_HAND);
    }

    private void tickCrystal(ServerWorld world, boolean fighting) {
        if (crystal.isRemoved() || !fighting) {
            clearCrystal(); // you broke it first, or the bot was told to stand still
            return;
        }
        if (--fuse > 0) {
            return;
        }
        Vec3d at = crystal.getEntityPos();
        crystal.discard();
        bot.swingHand(Hand.MAIN_HAND);
        // ExplosionSourceType.NONE: hurts and knocks back, but never breaks your blocks. The bot itself is immune.
        DamageSource source = world.getDifficulty() == Difficulty.PEACEFUL ? hitSource(world, at) : null;
        world.createExplosion(bot, source, null, at.x, at.y, at.z, tune.crystalPower(), false,
                World.ExplosionSourceType.NONE);
        clearCrystal();
        crystalCooldown = tune.attackTicks() * 3;
    }

    private void clearCrystal() {
        if (crystal != null) {
            crystal.discard();
            crystal = null;
        }
        if (obsidian != null) {
            World world = bot.getEntityWorld();
            if (world.getBlockState(obsidian).isOf(Blocks.OBSIDIAN)) {
                world.setBlockState(obsidian, Blocks.AIR.getDefaultState());
            }
            obsidian = null;
        }
    }

    private static DamageSource hitSource(ServerWorld world, Vec3d from) {
        return new DamageSource(world.getRegistryManager().getOrThrow(RegistryKeys.DAMAGE_TYPE)
                .getOrThrow(DamageTypes.PLAYER_ATTACK), from) {
            @Override
            public Text getDeathMessage(LivingEntity killed) {
                // the vanilla message needs an attacker and would print a raw "%2$s" without one
                return Text.literal(killed.getName().getString() + " lost to the practice bot");
            }
        };
    }

    private void sound(ServerWorld world, SoundEvent event) {
        world.playSound(null, bot.getX(), bot.getY(), bot.getZ(), event, SoundCategory.PLAYERS, 1f, 1f);
    }

    private static ItemStack stack(String id) {
        return new ItemStack(Registries.ITEM.get(Identifier.ofVanilla(id)));
    }
}
