package com.tempestwings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.tempestwings.mixin.EntityFlagAccessor;
import com.tempestwings.mixin.MannequinAccessor;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.decoration.MannequinEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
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
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import net.minecraft.world.explosion.ExplosionBehavior;

/**
 * The sparring partner: a vanilla mannequin (player model, equipment, health, knockback, totems) that this class
 * steers once per server tick. Mannequins have no AI of their own, so nothing fights the steering. Server thread only.
 *
 * <p>Decisions come from {@link BotBrain}, which is Minecraft-free and covered by the offline self-check; this class
 * only looks at the world, feeds the brain what the bot sees and turns the answer into movement, swings and items.
 *
 * <p>Its hits use the player-attack damage type with a position and no attacker: your armour, shield and knockback
 * apply as usual, and the world difficulty (including Peaceful) does not scale or cancel them.
 */
final class PracticeBot {
    /** Entity's shared "gliding" flag. */
    private static final int GLIDING_FLAG = 7;
    /** Ticks of "3, 2, 1" before the bot starts to fight. */
    static final int COUNTDOWN_TICKS = 60;
    private static final int RESPAWN_TICKS = 40;
    private static final double FOLLOW_RANGE = 64; // well inside the smallest simulation distance
    // vanilla player speed in blocks per tick
    private static final double WALK = 0.2159;
    private static final double SPRINT = 0.2806;
    private static final int STATS_EVERY = 20;

    private static PracticeBot current;
    private static Setup setup;
    private static BotCommand.Settings live;
    private static int wins;
    private static int losses;

    /**
     * What the round was started with, so a reset can start the same fight again. {@code own} (your gear or a saved kit,
     * else null) and {@code held} are captured once, at summon: later rounds do not look at your inventory again.
     */
    private record Setup(UUID owner, int tier, int mode, int gear, float health, Loadout own, ItemStack held) {
        Setup withTier(int next) {
            return new Setup(owner, next, mode, gear, health, own, held);
        }
    }

    // ---- round stats (shown in the action bar, and by PvpBot.stats) ----
    static int round = 1;
    /** Hits the bot landed on you. */
    static int hits;
    /** Hits the bot took from you. */
    static int hitsTaken;
    /** Damage the bot dealt to you. */
    static float dealt;
    /** Damage the bot took. */
    static float taken;
    static String result = "";
    // confirmed totals since the summon, for the client's statistics and exercises
    private static int session;
    private static int yourHits;
    private static int yourCrits;
    private static int botHits;
    private static int blocks;
    private static float yourDamage;
    private static float botDamage;
    private static int fightTicks;
    private static boolean scoreDirty;

    private final MannequinEntity bot;
    private final UUID owner;
    private final int tierIndex;
    /** The kit picked in the menu (an index of {@link BotCommand#MODES}); {@code mode} is how it fights. */
    private final int kit;
    private final int mode;
    private final String material;
    /** The weapon the bot was dressed with (your held item for "Copy my gear"), put back after eating or potting. */
    private final ItemStack weapon;
    /** The mace it jumps with: the kit's own Density mace, enchantments and all. */
    private final ItemStack mace;
    /** The kit's axe for breaking shields, or null. */
    private final ItemStack axe;
    private final ItemStack bow;
    /** The kit's sword, for the follow-up after an axe has opened a shield, or null. */
    private final ItemStack sword;
    private boolean gliding;
    /** Your movement per tick, smoothed, for aiming ahead. */
    private Vec3d velocity = Vec3d.ZERO;
    private final boolean hasPearls;
    private final boolean hasApples;
    private final boolean hasPots;
    private final boolean hasTotems;
    private final boolean hasWindCharges;
    private final boolean hasRockets;
    private boolean drawingBow;
    /** Dressed from your own gear: the off hand is exactly what was captured. */
    private final boolean copied;
    private final ItemStack offhand;
    private final BotCommand.Tier tier;
    private final BotBrain brain;
    private final ThreadLocalRandom random = ThreadLocalRandom.current();

    private int countdown = COUNTDOWN_TICKS;
    private int respawn;
    private int announce;
    private int totems;
    private int totemWait;
    /** You died and came back: the next round starts with a fresh countdown. */
    private boolean playerDown;
    private String label = "";
    private boolean eating;
    private boolean blocking;
    private double apexY;
    /** The live end crystal or TNT minecart, and the obsidian or rail under it. */
    private Entity bomb;
    private BlockPos base;
    /** Where you stood last tick: the server does not keep a velocity for players. */
    private Vec3d seen;
    /** Health plus absorption going into the hit being handled. */
    private float before;
    /** Your attack charge at the end of the last tick, and whether the hit being handled is a critical one. */
    private float charge;
    private boolean critical;

    private PracticeBot(MannequinEntity bot, Setup setup, int kit, int mode, String material, ItemStack weapon,
                         Loadout load) {
        this.bot = bot;
        this.kit = kit;
        this.weapon = weapon;
        this.copied = setup.gear() == BotCommand.COPY_GEAR;
        this.offhand = bot.getOffHandStack().copy();
        ItemStack smash = load.mace();
        this.mace = !smash.isEmpty() ? smash : setup.own() != null ? weapon : stack("mace");
        ItemStack chop = load.find(i -> Loadout.id(i).endsWith("_axe"));
        this.axe = chop.isEmpty() ? null : chop;
        ItemStack ranged = load.find(i -> i.isOf(Items.BOW) || i.isOf(Items.CROSSBOW));
        this.bow = ranged.isEmpty() ? null : ranged;
        ItemStack blade = load.find(i -> Loadout.id(i).endsWith("_sword"));
        this.sword = blade.isEmpty() ? null : blade;
        this.hasPearls = load.has("ender_pearl");
        this.hasApples = load.has("golden_apple") || load.has("enchanted_golden_apple");
        this.hasPots = load.hasHealingSplash();
        this.hasTotems = load.has("totem_of_undying");
        this.hasWindCharges = load.has("wind_charge");
        this.hasRockets = load.has("elytra") && load.has("firework_rocket");
        this.owner = setup.owner();
        this.tierIndex = BotCommand.clamp(setup.tier(), BotCommand.TIERS);
        this.mode = mode;
        this.material = material;
        this.tier = BotCommand.tier(tierIndex);
        this.brain = new BotBrain(random, tier);
        this.totems = tier.totems();
    }

    static void summon(MinecraftServer server, ServerPlayerEntity player, BotCommand.Settings s) {
        flushScore(server); // the old session's last hits, before its counters are reset
        removeAll(server);
        live = s;
        Loadout own = null;
        ItemStack held = ItemStack.EMPTY;
        int slot = BotCommand.savedSlot(s.gear());
        if (slot >= 0) {
            String why = "is empty";
            try {
                own = Loadout.read(player, slot);
            } catch (java.io.IOException e) {
                why = "is unreadable (" + e.getMessage() + ")";
            }
            if (own == null) {
                TrainingServer.tell(player, "Saved kit " + (slot + 1) + " " + why + ": the bot uses the mode's kit");
            }
        } else if (s.gear() == BotCommand.COPY_GEAR) {
            own = Loadout.of(player);
            held = player.getMainHandStack().copy();
        }
        setup = new Setup(player.getUuid(), s.tier(), s.mode(), s.gear(), s.health(), own, held);
        wins = 0;
        losses = 0;
        round = 1;
        hits = 0;
        hitsTaken = 0;
        dealt = 0f;
        taken = 0f;
        result = "";
        session++;
        yourHits = 0;
        yourCrits = 0;
        botHits = 0;
        blocks = 0;
        yourDamage = 0f;
        botDamage = 0f;
        fightTicks = 0;
        scoreDirty = true;
        spawn(server, player);
        player.sendMessage(Text.literal("Practice bot ready"), true);
        sendStatus(player);
    }

    /** Starts the same fight again: same tier, mode, gear and health, round counter plus one. */
    static void resetRound(MinecraftServer server) {
        Setup s = setup;
        if (s == null) {
            return;
        }
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(s.owner());
        if (player == null) {
            return;
        }
        removeAll(server);
        round++;
        hits = 0;
        hitsTaken = 0;
        dealt = 0f;
        taken = 0f;
        result = "";
        spawn(server, player);
        player.sendMessage(Text.literal("Round " + round), true);
        sendStatus(player);
    }

    private static void spawn(MinecraftServer server, ServerPlayerEntity player) {
        Setup s = setup;
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        MannequinEntity bot = (MannequinEntity) EntityType.MANNEQUIN.create(world, SpawnReason.COMMAND);
        if (bot == null) {
            return;
        }
        Loadout own = s.own();
        // your gear or a saved kit says for itself how it fights
        int kit = own != null ? own.detect(s.held()) : BotCommand.clamp(s.mode(), BotCommand.MODES);
        int m = BotCommand.behaviour(kit);
        Loadout load = own != null ? own : fromKit(world, kit, BotCommand.material(s.gear(), kit));

        double yaw = Math.toRadians(player.getYaw());
        bot.refreshPositionAndAngles(player.getX() - Math.sin(yaw) * 3, player.getY(),
                player.getZ() + Math.cos(yaw) * 3, player.getYaw() + 180f, 0f);
        if (!world.isSpaceEmpty(bot)) {
            bot.refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(), player.getYaw() + 180f, 0f);
        }
        // head and body start at south by themselves: turn them to you as well
        bot.setHeadYaw(bot.getYaw());
        bot.setBodyYaw(bot.getYaw());

        bot.setCustomNameVisible(true);
        ((MannequinAccessor) bot).tempest$setHideDescription(true);
        bot.addCommandTag(BotCommand.TAG);
        bot.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(s.health());
        bot.setHealth(s.health());
        ItemStack weapon = dress(bot, s, m, load);
        String held = Loadout.id(weapon);
        // wood, stone, gold and copper hit like iron, the weakest material the damage table has
        String material = held.startsWith("netherite") ? "netherite" : held.startsWith("diamond") ? "diamond"
                : s.gear() == BotCommand.COPY_GEAR ? "iron" : held.startsWith("iron") ? "iron" : "diamond";
        PracticeBot practice = new PracticeBot(bot, s, kit, m, material, weapon, load);
        world.spawnEntity(bot);
        current = practice;
        practice.updateLabel();
    }

    /** A built-in kit as a loadout. */
    private static Loadout fromKit(ServerWorld world, int kit, String material) {
        Loadout load = new Loadout();
        for (Kits.Piece p : Kits.kit(kit)) {
            String[] slot = p.slot().split("\\.");
            String key = slot[0].equals("hotbar") ? slot[1]
                    : slot[0].equals("inventory") ? Integer.toString(9 + Integer.parseInt(slot[1])) : slot[1];
            ItemStack stack = build(world, p, material);
            if (p.components().contains("strong_healing")) {
                stack.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Potions.STRONG_HEALING));
            }
            load.put(key, stack);
        }
        return load;
    }

    /** Puts the loadout on the bot and returns what it holds between attacks. */
    private static ItemStack dress(MannequinEntity bot, Setup s, int mode, Loadout load) {
        EquipmentSlot[] armour = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        if (s.gear() != BotCommand.NO_ARMOR) {
            for (int i = 0; i < armour.length; i++) {
                bot.equipStack(armour[i], load.get(Loadout.WORN.get(i)));
            }
        }
        ItemStack off = load.get("offhand");
        // a copy of your gear keeps an empty off hand empty
        if (off.isEmpty() && s.gear() != BotCommand.COPY_GEAR) {
            off = load.find(i -> i.isOf(Items.TOTEM_OF_UNDYING));
            if (off.isEmpty()) {
                off = load.find(i -> i.isOf(Items.SHIELD));
            }
        }
        bot.equipStack(EquipmentSlot.OFFHAND, off);
        ItemStack weapon;
        if (s.own() != null) {
            weapon = load.copiedWeapon(s.held(), mode); // may be nothing: then it fights bare-handed
        } else {
            weapon = load.weapon(mode);
            if (weapon.isEmpty()) {
                weapon = stack(BotCommand.weapon(mode, "diamond"));
            }
        }
        bot.equipStack(EquipmentSlot.MAINHAND, weapon.copy());
        return weapon;
    }

    /** A stack of the kit piece in this material (netherite, iron...) with the kit's enchantments on it. */
    private static ItemStack build(ServerWorld world, Kits.Piece piece, String material) {
        ItemStack stack = stack(piece.itemIn(material));
        var enchantments = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        piece.enchants().forEach((id, level) -> stack.addEnchantment(
                enchantments.getOrThrow(RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla(id))), level));
        return stack;
    }

    /** New switches and sliders for the running session; tier, mode, gear and health wait for the next summon. */
    static void update(UUID player, BotCommand.Settings s) {
        if (hasSetup(player)) {
            live = s;
        }
    }

    /** The running or finished session belongs to somebody else. */
    static boolean ownedByOther(UUID player) {
        return setup != null && !setup.owner().equals(player);
    }

    static boolean busyFor(UUID player) {
        return current != null && ownedByOther(player);
    }

    static void sendStatus(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, Training.Status.ID)) {
            // someone else's numbers are never reported as yours; tier -1 means "you have no session"
            boolean mine = hasSetup(player.getUuid());
            ServerPlayNetworking.send(player, new Training.Status(mine && current != null,
                    mine ? setup.tier() : -1, round, mine ? wins : 0, mine ? losses : 0, dealt, taken));
        }
    }

    private static void flushScore(MinecraftServer server) {
        if (scoreDirty && setup != null) {
            sendScore(server);
        }
    }

    private static void sendScore(MinecraftServer server) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(setup.owner());
        scoreDirty = false;
        if (player != null && ServerPlayNetworking.canSend(player, Training.Score.ID)) {
            ServerPlayNetworking.send(player, new Training.Score(session, setup.tier(), setup.mode(), yourHits,
                    yourCrits, botHits, blocks, yourDamage, botDamage, fightTicks, wins, losses));
        }
    }

    /** Counts a finished round; the adaptive personality changes tier for the next bot. */
    private static void roundOver(ServerPlayerEntity player, boolean youWon, float winnerHealth) {
        if (setup == null || player == null) {
            return;
        }
        if (youWon) {
            wins++;
        } else {
            losses++;
        }
        if (live.adaptive()) {
            int next = BotCommand.adapt(setup.tier(), youWon, winnerHealth);
            if (next != setup.tier()) {
                setup = setup.withTier(next);
                player.sendMessage(Text.literal("Adaptive: next bot is " + BotCommand.TIERS.get(next)), false);
            }
        }
        sendScore(player.getEntityWorld().getServer()); // before the status, so a finished session is complete
        sendStatus(player);
    }

    /** Removes the bots and forgets the setup, so Reset round has nothing to restart. */
    static void clear(MinecraftServer server) {
        flushScore(server);
        removeAll(server);
        setup = null;
    }

    static boolean hasSetup(UUID owner) {
        return setup != null && setup.owner().equals(owner);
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
        if (server.isDedicated() && setup != null && server.getPlayerManager().getPlayer(setup.owner()) == null) {
            clear(server); // the trainee left
        }
        PracticeBot p = current;
        flushScore(server);
        if (p == null) {
            return;
        }
        ServerPlayerEntity target = server.getPlayerManager().getPlayer(p.owner);
        if (!server.isDedicated() && server.getPlayerManager().getCurrentPlayerCount() > 1) {
            // singleplayer practice is for you alone: the bot goes as soon as anyone joins the world
            clear(server);
            if (target != null) {
                target.sendMessage(Text.literal("Practice bot removed: another player joined"), true);
            }
            return;
        }
        if (target == null) {
            p.clearCrystal();
            return;
        }
        if (target.getEntityWorld() != p.bot.getEntityWorld()) {
            p.clearCrystal();
            // you changed dimension or respawned in another one: once you stand again, the bot comes to you
            if (target.isAlive() && target.isOnGround()) {
                p.bot.discard();
                spawn(server, target);
            }
            return;
        }
        p.charge = target.getAttackCooldownProgress(1.5f);
        ServerWorld world = (ServerWorld) p.bot.getEntityWorld();
        if (p.respawn > 0) {
            if (--p.respawn == 0) {
                spawn(server, target);
            }
            return;
        }
        if (p.bot.isDead()) {
            p.clearCrystal();
            if (result.isEmpty()) {
                result = "You won round " + round;
            }
            target.sendMessage(Text.literal(result), false);
            roundOver(target, true, target.getHealth() / target.getMaxHealth());
            if (live.has(BotCommand.AUTO_RESET)) {
                round++;
                resetCounters();
                p.respawn = RESPAWN_TICKS;
                target.sendMessage(Text.literal("Next round in 2 seconds"), true);
            } else {
                current = null;
                sendStatus(target);
            }
            return;
        }
        if (!p.bot.isRemoved()) {
            p.think(world, target);
        }
        // respawning or travelling out of range is not a win: the bot comes to you once you are standing again
        if (current == p && target.isAlive() && target.isOnGround()
                && (p.bot.isRemoved() || p.bot.squaredDistanceTo(target) > FOLLOW_RANGE * FOLLOW_RANGE)) {
            p.clearCrystal();
            p.bot.discard();
            spawn(server, target);
        }
    }

    private int reachTenths() {
        return live.reach() >= 0 ? live.reach() : tier.reach();
    }

    private int reactionTicks() {
        return live.reaction() >= 0 ? live.reaction() : tier.reaction();
    }

    private int speedPct() {
        return live.speed() >= 0 ? live.speed() : tier.speed();
    }

    private boolean usesTotems() {
        return copied ? offhand.isOf(Items.TOTEM_OF_UNDYING) : hasTotems;
    }

    private void think(ServerWorld world, ServerPlayerEntity target) {
        refillTotem();
        if (bomb != null) {
            tickBomb();
        }
        updateLabel();
        if (!target.isAlive() || target.isSpectator()) {
            if (!playerDown && !target.isAlive()) {
                if (countdown == 0) {
                    roundOver(target, false, bot.getHealth() / bot.getMaxHealth());
                }
                if (!live.has(BotCommand.AUTO_RESET)) {
                    // no next round by itself: the bot leaves until you press Reset round
                    clearCrystal();
                    bot.discard();
                    current = null;
                    sendStatus(target);
                    return;
                }
            }
            playerDown = true;
            idle();
            return;
        }
        if (playerDown) {
            // you respawned: a fresh round, with the bot back at full health
            playerDown = false;
            // a round still in its countdown is already counted: you and the bot can go down together
            if (countdown == 0) {
                round++;
                resetCounters();
            }
            countdown = COUNTDOWN_TICKS;
            brain.reset();
            stopGliding();
            clearCrystal();
            bot.setHealth(bot.getMaxHealth());
            restoreTotems();
            return;
        }
        boolean fighting = live.has(BotCommand.MOVES);
        if (!fighting) {
            face(target, Vec3d.ZERO); // standing still, it still watches you
            idle();
            return;
        }
        if (countdown > 0 && setup.tier() != tierIndex) {
            // adaptive changed the tier while this bot lived on: the next round needs a new one
            clearCrystal();
            bot.discard();
            spawn(world.getServer(), target);
            return;
        }
        if (countdown > 0) {
            face(target, Vec3d.ZERO);
            tickCountdown(target);
            return;
        }
        announceStats(target);
        if (++fightTicks % 20 == 0) {
            scoreDirty = true;
        }

        double dx = target.getX() - bot.getX();
        double dz = target.getZ() - bot.getZ();
        double dist = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        // aim where you will be after the tier's delay: bad bots always aim behind you
        Vec3d moved = seen == null ? Vec3d.ZERO : target.getEntityPos().subtract(seen);
        seen = target.getEntityPos();
        if (moved.lengthSquared() > 4) {
            moved = Vec3d.ZERO; // a teleport, not movement
        }
        velocity = velocity.multiply(0.5).add(moved.multiply(0.5)); // one jittery tick does not swing the aim
        face(target, velocity.multiply(tier.lead() * 8.0 * (reactionTicks() / 10.0)));
        // an axe on a raised shield disables it, exactly as it does for a player
        if (bot.hurtTime == 9 && bot.isBlocking() && target.getMainHandStack().getItem() instanceof AxeItem) {
            brain.disableShield();
        }

        BotBrain.Action a = brain.tick(senses(target, dist), options());
        if (brain.leaping()) {
            apexY = Math.max(apexY, bot.getY());
            bot.fallDistance = 0; // mace users take no fall damage on a leap
        }
        act(world, target, a, dx / dist, dz / dist, dist);
    }

    private BotBrain.Senses senses(ServerPlayerEntity target, double dist) {
        BotBrain.Senses s = new BotBrain.Senses();
        s.distance = dist;
        s.canSee = bot.canSee(target);
        s.onGround = bot.isOnGround();
        // a standing entity still carries gravity's small downward velocity
        s.falling = !bot.isOnGround() && bot.getVelocity().y < 0;
        double eye = bot.getEyeY();
        s.rise = Math.max(0, Math.max(target.getY() - eye, eye - target.getY() - target.getHeight()));
        s.hasPots = hasPots;
        s.hasBow = bow != null;
        s.hasCarts = kit == BotCommand.CART;
        s.hasAxe = axe != null;
        s.hasPearls = hasPearls;
        s.aimed = aimed(target);
        s.health = bot.getHealth() / Math.max(1f, bot.getMaxHealth());
        s.justHurt = bot.hurtTime == 9;
        s.targetCharged = target.isSprinting() || target.handSwingProgress > 0f;
        s.targetBlocking = target.isBlocking();
        s.hasShield = hasShield();
        s.hasSword = sword != null;
        s.canGlide = hasRockets && bot.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        s.height = bot.getY() - target.getY();
        float toBot = (float) Math.toDegrees(Math.atan2(-(bot.getX() - target.getX()), bot.getZ() - target.getZ()));
        s.aimOff = MathHelper.wrapDegrees(toBot - target.getYaw());
        s.targetImmune = target.timeUntilRegen > 10;
        Item using = target.isUsingItem() ? target.getActiveItem().getItem() : Items.AIR;
        s.targetDrawing = using == Items.BOW || using == Items.CROSSBOW || using == Items.TRIDENT;
        s.targetGrounded = target.isOnGround();
        return s;
    }

    private BotBrain.Options options() {
        return new BotBrain.Options(mode, tier, reachTenths() / 10f, reactionTicks(),
                live.has(BotCommand.ATTACK), live.has(BotCommand.SHIELD), live.has(BotCommand.STRAFE),
                live.has(BotCommand.CRITS), live.has(BotCommand.WTAP), live.has(BotCommand.JUMP_RESET),
                live.has(BotCommand.APPLES) && hasApples);
    }

    /** Puts the next totem in the empty off hand after the tier's delay; the count comes from the tier. */
    private void refillTotem() {
        if (!usesTotems() || totems <= 1 || !bot.getOffHandStack().isEmpty()) {
            totemWait = 0;
        } else if (++totemWait >= tier.totemDelay()) {
            totems--;
            totemWait = 0;
            bot.equipStack(EquipmentSlot.OFFHAND, stack("totem_of_undying"));
        }
    }

    private void restoreTotems() {
        totems = tier.totems();
        totemWait = 0;
        if (copied) {
            bot.equipStack(EquipmentSlot.OFFHAND, offhand.copy());
        } else if (usesTotems()) {
            bot.equipStack(EquipmentSlot.OFFHAND, stack("totem_of_undying"));
        }
    }

    private boolean hasShield() {
        return bot.getOffHandStack().isOf(Registries.ITEM.get(Identifier.ofVanilla("shield")));
    }

    private boolean aimed(ServerPlayerEntity target) {
        float want = (float) Math.toDegrees(Math.atan2(-(target.getX() - bot.getX()), target.getZ() - bot.getZ()));
        return Math.abs(MathHelper.wrapDegrees(want - bot.getYaw())) < 14f;
    }

    /** Turns towards the target, but no faster than the tier allows. */
    private void face(ServerPlayerEntity target, Vec3d lead) {
        Vec3d aim = target.getEntityPos().add(lead);
        double dx = aim.x - bot.getX();
        double dz = aim.z - bot.getZ();
        double dy = target.getEyeY() - bot.getEyeY();
        double flat = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        float wantYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, flat));
        float turn = Math.max(1f, tier.turn());
        bot.setYaw(stepAngle(bot.getYaw(), wantYaw, turn));
        bot.setHeadYaw(bot.getYaw());
        bot.setBodyYaw(bot.getYaw());
        bot.setPitch(stepAngle(bot.getPitch(), wantPitch, turn));
    }

    private static float stepAngle(float from, float to, float maxStep) {
        float delta = MathHelper.wrapDegrees(to - from);
        float size = Math.abs(delta);
        // slows into the last few degrees instead of stopping dead on the target
        float step = size <= 2f ? size : Math.min(maxStep, Math.max(2f, size * 0.7f));
        return from + Math.copySign(step, delta);
    }

    private void tickCountdown(ServerPlayerEntity target) {
        target.extinguish(); // Fire Aspect from the last round must not burn into the next one
        if (countdown % 20 == 0) {
            target.sendMessage(Text.literal("Bot ready in " + countdown / 20), true);
        }
        if (--countdown == 0) {
            target.sendMessage(Text.literal("Fight!"), true);
            announce = STATS_EVERY; // or the stats line replaces it on the next tick
        }
    }

    private void announceStats(ServerPlayerEntity target) {
        if (--announce > 0) {
            return;
        }
        announce = STATS_EVERY;
        target.sendMessage(Text.literal("Round " + round + "  bot " + Math.round(bot.getHealth()) + "/"
                + Math.round(bot.getMaxHealth()) + "  hits " + hits + "  taken " + Math.round(taken)), true);
    }

    private void updateLabel() {
        String text = "PvP Bot [" + BotCommand.TIERS.get(tierIndex) + " " + BotCommand.MODES.get(kit) + "] "
                + Math.max(0, Math.round(bot.getHealth())) + "/" + Math.round(bot.getMaxHealth());
        if (!text.equals(label)) {
            label = text;
            bot.setCustomName(Text.literal(text));
        }
    }

    /** Stops the crystal and the bot when the practice switch is off, so it is a standing target. */
    private void idle() {
        stopGliding();
        clearCrystal();
        blocking = false;
        eating = false;
        bot.stopUsingItem();
        holdWeapon(false);
        bot.setVelocity(0, bot.getVelocity().y, 0);
    }

    private void act(ServerWorld world, ServerPlayerEntity target, BotBrain.Action a, double fx, double fz, double dist) {
        if (a.detonate) {
            detonate(world, target); // the brain fires this once: eating or a leap this tick must not drop it
        }
        if (a.leap) {
            startLeap(world, fx, fz, dist, a.glide);
            return;
        }
        if (a.glide) {
            glide(world, a);
        } else if (gliding) {
            stopGliding();
            apexY = bot.getY(); // the smash counts the fall from where the wings folded, as for a player
        }
        if (a.potting) {
            holdPotion();
        } else if (!a.eating && !a.drawing) {
            holdWeapon(a.mace); // never while eating: swapping the hand would cancel the apple
            if (a.sword && sword != null && !bot.getMainHandStack().isOf(sword.getItem())) {
                bot.equipStack(EquipmentSlot.MAINHAND, sword.copy());
            }
        }
        if (a.axe && a.swing == BotBrain.Swing.MELEE) {
            bot.equipStack(EquipmentSlot.MAINHAND, axe.copy()); // the next tick swaps the weapon back
        }
        if (a.pot) {
            splash(world);
        }
        draw(world, target, a); // before eating, which starts using the other item
        setBlocking(a.block);
        setEating(a.eating);
        if (a.jump && bot.isOnGround()) {
            Vec3d v = bot.getVelocity();
            bot.setVelocity(v.x, 0.42, v.z);
        }
        if (a.jumpReset) {
            Vec3d v = bot.getVelocity();
            bot.setVelocity(v.x * 0.6, v.y, v.z * 0.6);
        }
        if (brain.leaping() && !a.glide && !bot.isOnGround() && bot.getVelocity().y < 0) {
            steerDown(fx, fz, dist);
        }
        move(a);
        bot.setSprinting(a.sprint && a.forward > 0 && bot.isOnGround()); // the sprint pose and dust, as on a player
        if (a.eating || a.potting) {
            return; // healing: back off, but do not swing
        }
        if (a.pearl) {
            throwPearl(world, target);
        }
        if (a.placeCrystal) {
            placeBomb(world, target, fx, fz);
        }
        if (a.swing != BotBrain.Swing.NONE) {
            swing(world, target, a, fx, fz);
        }
    }

    private void move(BotBrain.Action a) {
        // quicker reactions get control back sooner after being hit
        int recover = MathHelper.clamp(8 - reactionTicks() / 2, 3, 8);
        if (!bot.isOnGround() || bot.hurtTime > recover) {
            return; // keep momentum in the air, and the knockback of a fresh hit
        }
        double yaw = Math.toRadians(bot.getYaw());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -fz;
        double rz = fx;
        double x = fx * a.forward + rx * a.strafe;
        double z = fz * a.forward + rz * a.strafe;
        double len = Math.sqrt(x * x + z * z);
        double speed = (a.sprint ? SPRINT : WALK) * (speedPct() / 100.0);
        if (len > 1e-4) {
            double scale = Math.min(1.0, len) * speed / len;
            x *= scale;
            z *= scale;
        } else {
            x = 0;
            z = 0;
        }
        Vec3d now = bot.getVelocity();
        x = BotCommand.ease(now.x, x);
        z = BotCommand.ease(now.z, z);
        double top = Math.max(speed, 1e-4);
        double over = Math.hypot(x, z) / top;
        if (over > 1) {
            x /= over; // never faster than the tier's own speed, whatever the game left in the velocity
            z /= over;
        }
        double vy = bot.horizontalCollision && len > 0.1 ? 0.42 : now.y; // hop up one block
        if (len > 0.1 && blocked(x, z)) {
            brain.turnAround();
            x = 0;
            z = 0;
        }
        bot.setVelocity(x, vy, z);
    }

    /** Lava, fire, a drop of more than three blocks or a wall too tall to hop, one step ahead. */
    private boolean blocked(double x, double z) {
        double len = Math.max(1e-4, Math.hypot(x, z));
        World world = bot.getEntityWorld();
        BlockPos at = BlockPos.ofFloored(bot.getX() + x / len * 0.8, bot.getY() + 0.1, bot.getZ() + z / len * 0.8);
        if (bot.horizontalCollision && solid(world, at) && solid(world, at.up())) {
            return true;
        }
        for (int down = 0; down <= 4; down++) {
            BlockPos p = at.down(down);
            if (world.getBlockState(p).getFluidState().isIn(FluidTags.LAVA)
                    || world.getBlockState(p).isIn(BlockTags.FIRE)) {
                return true;
            }
            if (solid(world, p)) {
                return false;
            }
        }
        return true;
    }

    private static boolean solid(World world, BlockPos p) {
        return !world.getBlockState(p).getCollisionShape(world, p).isEmpty();
    }

    /** Real Elytra flight: vanilla physics does the gliding, this only points the bot and fires the rockets. */
    private void glide(ServerWorld world, BotBrain.Action a) {
        bot.setPitch(a.pitch);
        bot.fallDistance = 0;
        if (!gliding && !bot.isOnGround()) {
            setGliding(true);
        }
        if (a.rocket && bot.isGliding()) {
            rocket(world);
        }
    }

    private void rocket(ServerWorld world) {
        ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
        FireworkRocketEntity firework = new FireworkRocketEntity(world, stack, bot);
        firework.addCommandTag(BotCommand.TAG);
        world.spawnEntity(firework);
        use(Items.FIREWORK_ROCKET);
    }

    private void setGliding(boolean on) {
        gliding = on;
        ((EntityFlagAccessor) bot).tempest$setFlag(GLIDING_FLAG, on);
        bot.setPose(on ? EntityPose.GLIDING : EntityPose.STANDING);
    }

    private void stopGliding() {
        if (gliding) {
            setGliding(false);
        }
    }

    private void swing(ServerWorld world, ServerPlayerEntity target, BotBrain.Action a, double fx, double fz) {
        bot.swingHand(Hand.MAIN_HAND);
        if (!a.hit) {
            return;
        }
        float damage = switch (a.swing) {
            case SMASH -> BotCommand.smashDamage(Math.max(0, apexY - bot.getY()));
            case CHARGE -> BotCommand.meleeDamage(mode, material) * 1.5f;
            default -> a.sword ? BotCommand.meleeDamage(BotCommand.SWORD, material)
                    : a.axe ? BotCommand.meleeDamage(BotCommand.AXE, material)
                    : a.mace ? BotCommand.smashDamage(0) : BotCommand.meleeDamage(mode, material);
        };
        if (weapon.isEmpty() && !a.axe && !a.mace) {
            damage = 1f; // a copied loadout with no weapon punches
        }
        if (a.swing == BotBrain.Swing.MELEE && !bot.isOnGround() && bot.getVelocity().y < 0) {
            damage *= 1.5f; // falling hit: a critical
            sound(world, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT);
        }
        // the enchantments on what it holds count: Sharpness, Density, Fire Aspect, Knockback
        java.util.Map<String, Integer> enchants = Loadout.enchants(bot.getMainHandStack());
        boolean smash = a.swing == BotBrain.Swing.SMASH || a.mace;
        damage += BotCommand.enchantDamage(enchants, smash, smash ? Math.max(0, apexY - bot.getY()) : 0);
        if ((mode == BotCommand.AXE && !a.sword || a.axe) && target.isBlocking()) {
            target.getItemCooldownManager().set(target.getActiveItem(), 100); // axes disable shields
            target.stopUsingItem();
        }
        float had = pool(target);
        target.damage(world, hitSource(world, bot.getEntityPos()), damage);
        if (!countHit(had, target) && target.isBlocking()) {
            blocks++;
            scoreDirty = true;
        }
        int fire = enchants.getOrDefault("fire_aspect", 0);
        if (fire > 0) {
            target.setOnFireFor(4f * fire);
        }
        int kb = enchants.getOrDefault("knockback", 0);
        if (kb > 0) {
            target.takeKnockback(0.5 * kb, -fx, -fz);
        }
        if (a.sprintHit) {
            target.takeKnockback(0.6, -fx, -fz); // the direction points back at the attacker: this pushes you away
        }
        if (a.swing == BotBrain.Swing.SMASH) {
            sound(world, SoundEvents.ITEM_MACE_SMASH_GROUND);
        }
    }

    private void setBlocking(boolean on) {
        if (on == blocking) {
            return;
        }
        blocking = on;
        if (on) {
            bot.setCurrentHand(Hand.OFF_HAND);
        } else if (bot.isUsingItem() && !eating) {
            bot.stopUsingItem();
        }
    }

    private void setEating(boolean on) {
        if (on == eating) {
            return;
        }
        eating = on;
        if (on) {
            blocking = false;
            bot.equipStack(EquipmentSlot.MAINHAND, stack("golden_apple"));
            bot.setCurrentHand(Hand.MAIN_HAND); // vanilla eating: animation, time and effects
        } else if (bot.isUsingItem() && !blocking) {
            bot.stopUsingItem();
        }
        if (!on) {
            holdWeapon(false);
        }
    }

    private void holdWeapon(boolean mace) {
        ItemStack want = mace ? this.mace : weapon;
        if (!bot.getMainHandStack().isOf(want.getItem())) {
            bot.equipStack(EquipmentSlot.MAINHAND, want.copy());
        }
    }

    private void holdPotion() {
        if (!bot.getMainHandStack().isOf(Items.SPLASH_POTION)) {
            ItemStack potion = new ItemStack(Items.SPLASH_POTION);
            potion.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Potions.STRONG_HEALING));
            bot.equipStack(EquipmentSlot.MAINHAND, potion);
        }
    }

    /** A real ender pearl lobbed at you; vanilla teleports whoever threw it to where it lands. */
    private void throwPearl(ServerWorld world, ServerPlayerEntity target) {
        ItemStack pearl = new ItemStack(Items.ENDER_PEARL);
        bot.equipStack(EquipmentSlot.MAINHAND, pearl.copy()); // the next tick swaps the weapon back
        bot.swingHand(Hand.MAIN_HAND);
        double dx = target.getX() - bot.getX();
        double dz = target.getZ() - bot.getZ();
        double ticks = Math.hypot(dx, dz) / 1.5;
        EnderPearlEntity thrown = new EnderPearlEntity(world, bot, pearl);
        // aim above you by what gravity takes on the way
        thrown.setVelocity(dx, target.getY() - bot.getY() + 0.017 * ticks * ticks, dz, 1.5f, 0.5f);
        thrown.addCommandTag(BotCommand.TAG);
        world.spawnEntity(thrown);
        sound(world, SoundEvents.ENTITY_ENDER_PEARL_THROW);
    }

    /** A healing II potion broken at the bot's own feet. Only the bot is healed. */
    private void splash(ServerWorld world) {
        bot.swingHand(Hand.MAIN_HAND);
        bot.heal(8f);
        world.syncWorldEvent(2007, bot.getBlockPos(), 0xF82423); // instant splash potion: glass and particles
    }

    /** A mace jump, as high as the kit allows: rocket with elytra, wind charge, or legs alone. */
    private void startLeap(ServerWorld world, double fx, double fz, double dist, boolean fly) {
        if (fly) {
            // jump off; the wings open next tick and the rockets carry it from there
            bot.setVelocity(fx * 0.2, 0.62, fz * 0.2);
            apexY = bot.getY();
            return;
        }
        // carry is how many times its starting speed the jump covers; aim to come down just short of you
        double up = 0.62;
        double carry = 5.6;
        if (hasRockets) {
            up = 1.25;
            carry = 6.6;
            use(Items.FIREWORK_ROCKET);
            world.spawnParticles(ParticleTypes.FIREWORK, bot.getX(), bot.getY() + 0.2, bot.getZ(), 30, 0.2, 0.2, 0.2, 0.1);
            sound(world, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH);
        } else if (hasWindCharges) {
            up = 0.95;
            carry = 6.3;
            use(Items.WIND_CHARGE);
            world.spawnParticles(ParticleTypes.GUST, bot.getX(), bot.getY() + 0.2, bot.getZ(), 3, 0.2, 0.1, 0.2, 0.0);
        }
        double push = MathHelper.clamp((dist - 1.5) / carry, 0, 1.0);
        bot.setVelocity(fx * push, up, fz * push);
        apexY = bot.getY();
    }

    /** Shows the item in hand for the tick it is used; the next tick swaps the weapon back. */
    private void use(Item item) {
        bot.equipStack(EquipmentSlot.MAINHAND, new ItemStack(item));
        bot.swingHand(Hand.MAIN_HAND);
    }

    /** Air control on the way down: towards you, braking once above you. Better tiers correct harder. */
    private void steerDown(double fx, double fz, double dist) {
        Vec3d v = bot.getVelocity();
        double steer = 0.02 + 0.06 * tier.lead();
        if (dist > 1) {
            bot.setVelocity(v.x + fx * steer, v.y, v.z + fz * steer);
        } else {
            bot.setVelocity(v.x * 0.7, v.y, v.z * 0.7);
        }
    }

    /** Draws the bow where you can see it, then looses a real arrow. */
    private void draw(ServerWorld world, ServerPlayerEntity target, BotBrain.Action a) {
        if (a.drawing && !a.shoot) {
            if (!drawingBow) {
                drawingBow = true;
                bot.equipStack(EquipmentSlot.MAINHAND, bow.copy());
                bot.setCurrentHand(Hand.MAIN_HAND);
            }
        } else if (drawingBow) {
            drawingBow = false;
            bot.stopUsingItem();
            if (a.shoot) {
                loose(world, target);
            }
        }
    }

    private void loose(ServerWorld world, ServerPlayerEntity target) {
        double dx = target.getX() - bot.getX();
        double dz = target.getZ() - bot.getZ();
        double flat = Math.max(0.1, Math.hypot(dx, dz));
        double ticks = flat / 2.8;
        double dy = target.getBodyY(0.5) - (bot.getEyeY() - 0.1) + 0.025 * ticks * ticks;
        // no owner: an arrow owned by a mannequin does no damage on Peaceful
        ArrowEntity arrow = new ArrowEntity(world, bot.getX() + dx / flat * 0.8, bot.getEyeY() - 0.1,
                bot.getZ() + dz / flat * 0.8, new ItemStack(Items.ARROW), bow.copy());
        arrow.setVelocity(dx, dy, dz, 2.8f, (1f - tier.accuracy()) * 10f);
        arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        arrow.addCommandTag(BotCommand.TAG);
        world.spawnEntity(arrow);
        sound(world, SoundEvents.ENTITY_ARROW_SHOOT);
    }

    /**
     * Where the next obsidian or rail goes: in front of you, then beside you, then behind you, on solid ground with
     * room above and nobody standing in it. The bot fights at melee range, so the first spot is often taken.
     */
    private BlockPos bombSpot(ServerWorld world, ServerPlayerEntity target, double fx, double fz) {
        double[][] tries = {{1.6, 0}, {2.4, 0}, {1.2, 1.3}, {1.2, -1.3}, {-1.6, 0}};
        for (double[] t : tries) {
            BlockPos p = BlockPos.ofFloored(target.getX() - fx * t[0] - fz * t[1], target.getY(),
                    target.getZ() - fz * t[0] + fx * t[1]);
            if (world.getBlockState(p).isAir() && world.getBlockState(p.up()).isAir()
                    && world.getBlockState(p.down()).isSideSolidFullSquare(world, p.down(), Direction.UP)
                    && bot.getEyePos().squaredDistanceTo(Vec3d.ofCenter(p)) <= 30
                    && world.getOtherEntities(null, new Box(p).stretch(0, 1, 0)).isEmpty()) {
                return p;
            }
        }
        return null;
    }

    private Block baseBlock() {
        return kit == BotCommand.CART ? Blocks.RAIL : Blocks.OBSIDIAN;
    }

    /**
     * Obsidian plus crystal, or rail plus TNT minecart, near you. The same obsidian is reused while you stay next to
     * it; once you move away it is removed and a new spot is picked.
     */
    private void placeBomb(ServerWorld world, ServerPlayerEntity target, double fx, double fz) {
        if (base != null && (!world.getBlockState(base).isOf(baseBlock()) || !world.getBlockState(base.up()).isAir()
                || target.squaredDistanceTo(Vec3d.ofCenter(base)) > 12)) {
            removeBase();
        }
        boolean cart = kit == BotCommand.CART;
        if (base == null) {
            base = bombSpot(world, target, fx, fz);
            if (base == null) {
                brain.crystalGone();
                return;
            }
            world.setBlockState(base, baseBlock().getDefaultState());
        }
        BlockPos at = cart ? base : base.up();
        if (!world.getOtherEntities(null, new Box(at)).isEmpty()) {
            brain.crystalGone();
            return;
        }
        if (cart) {
            bomb = EntityType.TNT_MINECART.create(world, SpawnReason.COMMAND);
            if (bomb == null) {
                return;
            }
            bomb.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
            bomb.setInvulnerable(true); // a vanilla cart explosion would break blocks and hit bystanders
        } else {
            EndCrystalEntity crystal = new EndCrystalEntity(world, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            crystal.setShowBottom(false);
            bomb = crystal;
        }
        bomb.addCommandTag(BotCommand.TAG);
        world.spawnEntity(bomb);
        bot.swingHand(Hand.MAIN_HAND);
    }

    private void tickBomb() {
        if (bomb.isRemoved()) {
            // you broke it first: keep the base and put a new one on it next time
            bomb = null;
            brain.crystalGone();
        }
    }

    private void detonate(ServerWorld world, ServerPlayerEntity target) {
        if (bomb == null) {
            return;
        }
        Vec3d at = bomb.getEntityPos();
        bomb.discard();
        bomb = null;
        if (kit == BotCommand.CART) {
            removeBase(); // the next rail goes wherever you are by then
        }
        bot.swingHand(Hand.MAIN_HAND);
        // the blast touches only the trainee: no bystanders, pets, villagers or dropped items
        ExplosionBehavior onlyTrainee = new ExplosionBehavior() {
            @Override
            public boolean shouldDamage(Explosion explosion, Entity entity) {
                return entity == target;
            }

            @Override
            public float getKnockbackModifier(Entity entity) {
                return entity == target ? super.getKnockbackModifier(entity) : 0f;
            }
        };
        float had = pool(target);
        // ExplosionSourceType.NONE: hurts and knocks back, but never breaks your blocks. The bot itself is immune.
        DamageSource source = world.getDifficulty() == Difficulty.PEACEFUL ? hitSource(world, at) : null;
        world.createExplosion(bot, source, onlyTrainee, at.x, at.y, at.z, tier.crystalPower(), false,
                World.ExplosionSourceType.NONE);
        countHit(had, target);
    }

    private void removeBase() {
        if (base != null) {
            World world = bot.getEntityWorld();
            if (world.getBlockState(base).isOf(baseBlock())) {
                world.setBlockState(base, Blocks.AIR.getDefaultState());
            }
            base = null;
        }
    }

    private void clearCrystal() {
        if (bomb != null) {
            bomb.discard();
            bomb = null;
        }
        removeBase();
    }

    private static float pool(LivingEntity entity) {
        return entity.getHealth() + entity.getAbsorptionAmount();
    }

    /** What a hit took. More health afterwards means a totem or "nobody dies" stepped in: it took all you had. */
    private static float lost(float had, LivingEntity entity) {
        float now = pool(entity);
        return now > had ? had : had - now;
    }

    private static boolean countHit(float had, LivingEntity target) {
        float lost = lost(had, target);
        if (lost > 0f) {
            hits++;
            dealt += lost;
            botHits++;
            botDamage += lost;
            scoreDirty = true;
        }
        return lost > 0f;
    }

    /** Your hit, once it has been applied: a blocked one took nothing and is not counted. */
    static void afterDamage(LivingEntity entity) {
        PracticeBot p = current;
        if (p == null || entity != p.bot) {
            return;
        }
        float lost = lost(p.before, p.bot);
        if (lost > 0f) {
            taken += lost;
            hitsTaken++;
            yourHits++;
            yourDamage += lost;
            if (p.critical) {
                yourCrits++;
            }
            scoreDirty = true;
        }
    }

    /** Before a hit on the bot: notes its health and disables its shield for an axe. Only strangers are refused. */
    static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        PracticeBot p = current;
        // the bot's arrows are for the trainee alone, not for anyone who walks into them
        if (source.getSource() instanceof PersistentProjectileEntity arrow
                && arrow.getCommandTags().contains(BotCommand.TAG)
                && (p == null || !entity.getUuid().equals(p.owner))) {
            return false;
        }
        if (p == null || entity != p.bot) {
            return true;
        }
        // only the trainee fights this bot: nobody else can hurt it or change the trainee's results
        if (source.getAttacker() instanceof ServerPlayerEntity other && !other.getUuid().equals(p.owner)) {
            return false;
        }
        p.before = pool(p.bot);
        // the vanilla rule for a critical hit; attacking resets the charge, so it was read one tick ahead at the last tick
        p.critical = source.getAttacker() instanceof ServerPlayerEntity you && source.getSource() == you
                && p.charge > 0.9f && you.fallDistance > 0 && !you.isOnGround() && !you.isClimbing()
                && !you.isTouchingWater() && !you.hasVehicle() && !you.isSprinting();
        if (source.getAttacker() instanceof ServerPlayerEntity attacker
                && p.bot.isBlocking() && attacker.getMainHandStack().getItem() instanceof AxeItem) {
            p.brain.disableShield();
            attacker.sendMessage(Text.literal("Shield disabled"), true);
        }
        return true;
    }

    /**
     * "Nobody dies". Called only when a hit is still fatal after armour. A held totem pops as usual; without one you
     * are left on 1 HP, or the bot goes back to full health and totems. Void damage and /kill still work.
     */
    static boolean allowDeath(LivingEntity entity, DamageSource source) {
        PracticeBot p = current;
        if (p == null || (live == null || !live.has(BotCommand.NOBODY_DIES)) || holdsTotem(entity)
                || source.isOf(DamageTypes.OUT_OF_WORLD) || source.isOf(DamageTypes.GENERIC_KILL)) {
            return true;
        }
        if (entity == p.bot) {
            p.bot.setHealth(p.bot.getMaxHealth());
            p.restoreTotems();
            p.clearCrystal();
            if (source.getAttacker() instanceof ServerPlayerEntity attacker) {
                attacker.sendMessage(Text.literal("Round saved: nobody dies"), true);
                if (p.countdown == 0 || !live.has(BotCommand.MOVES)) {
                    roundOver(attacker, true, attacker.getHealth() / attacker.getMaxHealth());
                }
                p.restart();
            }
            return false;
        }
        if (entity instanceof ServerPlayerEntity owner && owner.getUuid().equals(p.owner)) {
            owner.setHealth(1f);
            if (p.countdown == 0 || !live.has(BotCommand.MOVES)) {
                roundOver(owner, false, p.bot.getHealth() / p.bot.getMaxHealth());
            }
            p.restart(); // or every later hit on 1 HP would count as another lost round
            return false;
        }
        return true;
    }

    private void restart() {
        stopGliding();
        countdown = COUNTDOWN_TICKS;
        brain.reset();
        clearCrystal();
        bot.stopUsingItem();
        blocking = false;
        eating = false;
        drawingBow = false;
    }

    private static boolean holdsTotem(LivingEntity entity) {
        return entity.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)
                || entity.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
    }

    /** After-death hook: keeps the round result for the stats line. */
    static void onDeath(LivingEntity entity) {
        PracticeBot p = current;
        if (p != null && entity == p.bot) {
            afterDamage(entity); // not sent for a hit that kills
            result = "You won round " + round;
        }
    }

    private static void resetCounters() {
        hits = 0;
        hitsTaken = 0;
        dealt = 0f;
        taken = 0f;
        result = "";
    }

    static String statsLine() {
        return "Round " + round + ": bot " + Math.round(dealt) + " dmg to you, " + Math.round(taken)
                + " dmg taken, hits " + hits + "/" + hitsTaken;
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
