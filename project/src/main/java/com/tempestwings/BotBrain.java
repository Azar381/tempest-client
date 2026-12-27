package com.tempestwings;

import java.util.Random;

/**
 * The practice bot's decisions, free of Minecraft classes so every tier and mode can be checked offline. Once per
 * server tick {@link PracticeBot} describes what the bot sees ({@link Senses}) and gets back what to do
 * ({@link Action}). Based on the brain of the standalone PvP Bot mod, with per-mode combat added.
 */
public final class BotBrain {
    private static final int EAT_TICKS = 34;
    private static final int SHIELD_DISABLE_TICKS = 100;
    private static final int PEARLS = 4;

    public static final class Senses {
        public double distance;
        public boolean canSee = true;
        public boolean onGround = true;
        public boolean falling;
        /** The bot's aim is close enough to you to swing. */
        public boolean aimed = true;
        public double health = 1;
        public boolean justHurt;
        public boolean targetCharged;
        public boolean targetBlocking;
        public boolean hasShield;
        /** Vertical gap between the bot's eyes and your hitbox; 0 when you are level with them. */
        public double rise;
        /** The kit heals with splash potions (NethPot). */
        public boolean hasPots;
        /** The kit attacks with TNT minecarts (Minecart). */
        public boolean hasCarts;
        /** The kit carries an axe to break a raised shield with. */
        public boolean hasAxe;
        /** The kit carries ender pearls to close a long gap with. */
        public boolean hasPearls;
        /** The kit carries a bow or crossbow. */
        public boolean hasBow;
        /** The axe kit also carries a sword to follow up with. */
        public boolean hasSword;
        /** Elytra worn and rockets carried: the bot can really fly. */
        public boolean canGlide;
        /** The bot's feet minus yours; positive while it is above you. */
        public double height;
        /** Degrees your crosshair is off the bot; positive when the bot is to the right of where you look. */
        public double aimOff;
        /** You were just hit and cannot be hurt again yet. */
        public boolean targetImmune;
        /** You are drawing a bow or crossbow, or winding up a trident. */
        public boolean targetDrawing;
        public boolean targetGrounded = true;
    }

    public enum Swing { NONE, MELEE, SMASH, CHARGE }

    /** Movement values run from -1 to 1. */
    public static final class Action {
        public float forward;
        public float strafe;
        public boolean sprint;
        public boolean jump;
        public Swing swing = Swing.NONE;
        public boolean hit;
        /** The hit carries sprint knockback. */
        public boolean sprintHit;
        public boolean block;
        public boolean eating;
        public boolean leap;
        public boolean mace;
        /** Break your shield with the axe: instead of this hit, or just before a smash (stun slam). */
        public boolean axe;
        /** Throw an ender pearl at you. */
        public boolean pearl;
        /** The bow is being drawn; {@link #shoot} on the tick it is let go. */
        public boolean drawing;
        public boolean shoot;
        public boolean charging;
        public boolean placeCrystal;
        public boolean detonate;
        /** Take the sting out of the knockback just received. */
        public boolean jumpReset;
        /** Follow up with the sword (Axe + Shield). */
        public boolean sword;
        /** Keep the wings open this tick. */
        public boolean glide;
        /** Fire a rocket to boost the flight. */
        public boolean rocket;
        /** Where to look while gliding, in degrees; positive is down. Only meaningful with {@link #glide}. */
        public float pitch;
        /** The healing potion is in hand. */
        public boolean potting;
        /** It breaks on this tick. */
        public boolean pot;
    }

    /** The settings from the menu, read fresh every tick so changes apply at once. */
    public record Options(int mode, BotCommand.Tier tier, double reach, int reaction, boolean attack, boolean shield,
                          boolean strafe, boolean crits, boolean wtap, boolean jumpReset, boolean apples) {}

    private static final int CLIMB = 1;
    private static final int DIVE = 2;

    private final Random random;
    private final BotCommand.Tier tier;
    private int cooldown;
    private int inRange;
    private int ready;
    private boolean crit;
    private boolean critRolled;
    private int threat;
    private boolean threatRolled;
    private int blockTicks;
    private int blockRest;
    private int shieldDisabled;
    private boolean comboed;
    private boolean stepBack;
    private int pearls = PEARLS;
    private int pearlCooldown;
    private int drawTicks;
    private int shootCooldown;
    private int eatTicks;
    private int eatRest;
    private int lowTicks;
    private int apples;
    private int sprintPause;
    private boolean sprintCharged = true;
    private int strafeTicks;
    private int strafeDir = 1;
    private int spaceTicks;
    private double spaceError;
    private int retreat;
    private int hurtWindow;
    private int hurtStreak;
    private int leapCooldown;
    private int leapAge = -1;
    private int chargeTicks;
    private int chargeCooldown;
    private int fuse;
    private int crystalCooldown;
    private int pots;
    private int potTicks;
    private int potRest;
    private int potWait;
    private int flight;
    private int swordTicks;
    private double strafeNow;
    private int carts;
    private int held;

    public BotBrain(Random random, BotCommand.Tier tier) {
        this.random = random;
        this.tier = tier;
        this.apples = tier.apples();
        this.pots = 4 + tier.apples() * 4;
        this.carts = 6 + tier.apples() * 2;
        this.leapCooldown = tier.leapTicks() / 3;
    }

    /** A fresh round: timers, shield, apples and combo state go back to the start. Settings are read every tick. */
    public void reset() {
        cooldown = 0;
        inRange = 0;
        ready = 0;
        crit = false;
        critRolled = false;
        threat = 0;
        threatRolled = false;
        blockTicks = 0;
        blockRest = 0;
        shieldDisabled = 0;
        comboed = false;
        stepBack = false;
        pearls = PEARLS;
        pearlCooldown = 0;
        drawTicks = 0;
        shootCooldown = 0;
        eatTicks = 0;
        eatRest = 0;
        lowTicks = 0;
        apples = tier.apples();
        sprintPause = 0;
        sprintCharged = true;
        strafeTicks = 0;
        spaceTicks = 0;
        spaceError = 0;
        retreat = 0;
        hurtWindow = 0;
        hurtStreak = 0;
        leapCooldown = tier.leapTicks() / 3;
        leapAge = -1;
        chargeTicks = 0;
        chargeCooldown = 0;
        fuse = 0;
        crystalCooldown = 0;
        pots = 4 + tier.apples() * 4;
        potTicks = 0;
        potRest = 0;
        potWait = 0;
        flight = 0;
        swordTicks = 0;
        strafeNow = 0;
        carts = 6 + tier.apples() * 2;
        held = 0;
    }

    /** An axe hit the raised shield. */
    public void disableShield() {
        shieldDisabled = SHIELD_DISABLE_TICKS;
        blockTicks = 0;
    }

    /** The crystal could not be placed, or you broke it first. */
    public void crystalGone() {
        fuse = 0;
        // a good player changes the angle and goes again at once; a weak one stands there for a moment
        crystalCooldown = tier.adapts() ? 4 : 6 + tier.reaction() * 2;
        if (tier.adapts()) {
            retreat = 5;
            turnAround();
        }
    }

    /** Something is in the way of this strafe: go the other way. */
    public void turnAround() {
        strafeDir = strafeDir == 0 ? 1 : -strafeDir;
        strafeTicks = Math.max(strafeTicks, 10);
    }

    public boolean leaping() {
        return leapAge >= 0;
    }

    public Action tick(Senses s, Options o) {
        Action a = new Action();
        countDown();
        if (s.justHurt) {
            hurt(s, o, a);
        }
        if (fuse == 1 && s.targetImmune && o.tier().adapts() && held < 8) {
            held++; // wait until you can be hurt again, or the blast is wasted
        } else if (fuse > 0 && --fuse == 0) {
            held = 0;
            a.detonate = true;
            crystalCooldown = o.tier().crystalCycle() * (s.hasCarts ? 4 : 1); // carts are slower to lay
        }
        if (leapAge >= 0) {
            fly(s, o, a);
            return a;
        }
        if (pot(s, o, a)) {
            drawTicks = 0;
            return a;
        }
        if (eat(s, o)) {
            drawTicks = 0;
            a.eating = true;
            a.forward = -0.2f; // a player eating walks at a fifth of full speed
            return a;
        }
        if (drawTicks > 0 && s.distance < 4) {
            drawTicks = 0; // rushed: drop the shot and fight
        }
        if (drawTicks > 0) {
            a.drawing = true;
            a.forward = 0.2f;
            a.strafe = o.tier().strafe() * strafeDir * 0.5f;
            if (--drawTicks == 0) {
                a.shoot = true;
                shootCooldown = 20 + o.tier().reaction() * 6;
            }
            return a;
        }
        shield(s, o);
        a.block = blockTicks > 0;
        move(s, o, a);
        if (o.attack() && !a.block) {
            fight(s, o, a);
        }
        return a;
    }

    private void countDown() {
        cooldown = Math.max(0, cooldown - 1);
        blockRest = Math.max(0, blockRest - 1);
        shieldDisabled = Math.max(0, shieldDisabled - 1);
        eatRest = Math.max(0, eatRest - 1);
        retreat = Math.max(0, retreat - 1);
        hurtWindow = Math.max(0, hurtWindow - 1);
        leapCooldown = Math.max(0, leapCooldown - 1);
        chargeCooldown = Math.max(0, chargeCooldown - 1);
        crystalCooldown = Math.max(0, crystalCooldown - 1);
        potRest = Math.max(0, potRest - 1);
        pearlCooldown = Math.max(0, pearlCooldown - 1);
        swordTicks = Math.max(0, swordTicks - 1);
        shootCooldown = Math.max(0, shootCooldown - 1);
        if (sprintPause > 0 && --sprintPause == 0) {
            sprintCharged = true;
        }
    }

    private void hurt(Senses s, Options o, Action a) {
        // no ground check: the knockback has already lifted the bot by the time it is seen
        if (o.jumpReset() && random.nextFloat() < o.tier().jumpReset()) {
            a.jumpReset = true;
        }
        turnAround();
        hurtStreak = hurtWindow > 0 ? hurtStreak + 1 : 1;
        hurtWindow = 30;
        if (o.tier().adapts() && hurtStreak >= 3) {
            retreat = 10; // being comboed: get out and reset
            comboed = true; // and cover up with the shield on the way
            hurtStreak = 0;
        }
    }

    private boolean pot(Senses s, Options o, Action a) {
        if (potTicks == 0) {
            if (!s.hasPots || pots == 0 || potRest > 0 || eatTicks > 0 || s.health >= o.tier().healAt() + 0.15f) {
                potWait = 0;
                return false;
            }
            // make room first, unless it is an emergency
            if (o.tier().adapts() && s.distance < 3 && s.health > o.tier().healAt() * 0.6f && potWait++ < 12) {
                retreat = 2;
                return false;
            }
            potWait = 0;
            pots--;
            potTicks = 4 + o.reaction();
            chargeTicks = 0;
        }
        a.potting = true;
        a.forward = -0.2f;
        if (--potTicks == 0) {
            a.pot = true;
            // still badly hurt: a good player throws the second one straight away
            potRest = o.tier().adapts() && s.health < o.tier().healAt() * 0.6f ? 6 : 20;
        }
        return true;
    }

    private boolean wantsApple(Senses s, Options o) {
        return o.apples() && apples > 0 && eatRest == 0 && s.health < o.tier().healAt();
    }

    private boolean eat(Senses s, Options o) {
        if (eatTicks > 0) {
            eatTicks--;
            return true;
        }
        if (!wantsApple(s, o)) {
            lowTicks = 0;
            return false;
        }
        // make some space first; after a second of being chased, eat anyway
        if (++lowTicks <= 20 && s.distance < 3.5) {
            return false;
        }
        apples--;
        eatTicks = EAT_TICKS;
        eatRest = EAT_TICKS + 100;
        lowTicks = 0;
        blockTicks = 0;
        chargeTicks = 0;
        crit = false;
        critRolled = false;
        return true;
    }

    private void shield(Senses s, Options o) {
        if (!o.shield() || !s.hasShield || shieldDisabled > 0) {
            blockTicks = 0;
            return;
        }
        if (comboed) {
            comboed = false;
            blockTicks = 15;
            return;
        }
        if (blockTicks > 0) {
            blockTicks--;
            if (cooldown == 0 && !s.targetCharged && !s.targetDrawing) {
                blockTicks = 0; // lower it to punish
            }
            if (blockTicks == 0) {
                blockRest = 15;
            }
            return;
        }
        // a drawn bow is a threat at any range, a charged swing only up close
        if (!s.targetDrawing && (s.distance > 4 || !s.targetCharged)) {
            threat = 0;
            threatRolled = false;
            return;
        }
        // one decision per incoming attack, made after the reaction delay
        if (++threat > o.reaction() && !threatRolled && blockRest == 0) {
            threatRolled = true;
            if (random.nextFloat() < o.tier().block()) {
                blockTicks = 14 + random.nextInt(12);
            }
        }
    }

    private double preferred(Options o) {
        boolean recharging = o.tier().adapts() && cooldown > 5;
        return switch (o.mode()) {
            case BotCommand.AXE -> o.tier().adapts() && cooldown > 8 ? o.reach() + 0.5 : o.reach() - 0.3;
            case BotCommand.MACE -> o.reach() - 0.6;
            // a good spear fighter backs off after a hit to charge again
            case BotCommand.SPEAR -> o.tier().adapts() && cooldown > 10 ? 7.0 : o.reach() + 0.6;
            case BotCommand.CRYSTAL -> o.reach() - 0.2;
            // hit, step out while the sword recharges, step back in
            default -> recharging ? o.reach() + 0.4 : o.reach() - 0.5;
        };
    }

    private void move(Senses s, Options o, Action a) {
        if (--spaceTicks <= 0) {
            spaceTicks = 20;
            spaceError = (random.nextFloat() * 2 - 1) * o.tier().spacing();
        }
        double want = preferred(o) + spaceError;
        if (retreat > 0 || wantsApple(s, o)) {
            a.forward = -1;
        } else if (!o.attack()) {
            a.forward = s.distance > 3.5 ? 0.6f : 0;
        } else if (s.distance > want + 0.4) {
            a.forward = 1;
            a.sprint = true;
        } else if (s.distance < want - 0.6) {
            a.forward = -0.6f;
        } else {
            a.forward = 0.2f;
        }
        if (sprintPause > 0) {
            a.forward = stepBack ? -1 : 0; // W-tap or S-tap: break the sprint so the next hit knocks back again
            a.sprint = false;
        }
        if (s.distance > 6) {
            sprintCharged = true;
        }
        // you standing over its head: step out to get an angle
        if (o.tier().adapts() && s.rise > 0.4 && s.distance < 3 && o.mode() != BotCommand.MACE) {
            a.forward = -0.6f;
        }
        double wantStrafe = 0;
        if (o.strafe() && s.distance < 6) {
            if (--strafeTicks <= 0) {
                newStrafe(s, o);
            }
            wantStrafe = o.tier().strafe() * strafeDir;
        }
        // the side step builds up and dies down over a few ticks, never flipping at once
        double rate = 0.15 + 0.2 * o.tier().lead();
        strafeNow += Math.max(-rate, Math.min(rate, wantStrafe - strafeNow));
        a.strafe = (float) strafeNow;
        if (a.block) {
            a.forward *= 0.3f;
            a.strafe *= 0.3f;
            a.sprint = false;
        }
    }

    /** Mixes long circles, quick jiggles and short stops; the best tiers circle away from your crosshair. */
    private void newStrafe(Senses s, Options o) {
        float roll = random.nextFloat();
        if (roll < 0.12f) {
            strafeDir = 0;
            strafeTicks = 4 + random.nextInt(5);
            return;
        }
        strafeDir = random.nextBoolean() ? 1 : -1;
        strafeTicks = roll < 0.35f ? 5 + random.nextInt(5) : 10 + random.nextInt(22);
        if (o.tier().adapts() && Math.abs(s.aimOff) > 6) {
            strafeDir = s.aimOff > 0 ? -1 : 1;
        }
    }

    private void fight(Senses s, Options o, Action a) {
        BotCommand.Tier t = o.tier();
        int mode = o.mode();
        boolean maceMode = mode == BotCommand.MACE || mode == BotCommand.SPEAR;
        double leapFrom = mode == BotCommand.SPEAR ? 6 : 9;
        if (s.hasPearls && pearls > 0 && pearlCooldown == 0 && chargeTicks == 0 && s.canSee && s.aimed
                && s.distance >= (mode == BotCommand.CRYSTAL ? 7 : 9) && s.distance < 40) {
            pearls--;
            pearlCooldown = t.adapts() ? 100 : 220;
            a.pearl = true;
            return;
        }
        boolean flies = mode == BotCommand.MACE && s.canGlide;
        // flying reaches further, and follows you into the air
        boolean leapRange = flies ? s.distance < 30 && (s.distance > 3 || s.height < -3)
                : s.distance > 1.2 && s.distance < leapFrom;
        // a smash into a raised shield is wasted without an axe to open it first
        boolean wasted = t.adapts() && s.targetBlocking && !s.hasAxe;
        if (maceMode && leapCooldown == 0 && s.onGround && s.canSee && leapRange && !wasted) {
            leapAge = 0;
            chargeTicks = 0;
            a.leap = true;
            a.mace = true;
            if (flies) {
                flight = CLIMB;
                a.glide = true;
                a.pitch = -50;
            }
            return;
        }
        if (mode == BotCommand.SPEAR && chargeTicks == 0 && chargeCooldown == 0 && s.canSee
                && s.distance > 6 && s.distance < 16) {
            chargeTicks = 40;
        }
        if (chargeTicks > 0) {
            charge(s, o, a);
            return;
        }
        if (s.hasBow && !maceMode && shootCooldown == 0 && s.canSee && s.aimed && s.distance >= 7 && s.distance < 30) {
            drawTicks = 20;
            return;
        }
        if ((mode == BotCommand.CRYSTAL || s.hasCarts) && fuse == 0 && crystalCooldown == 0 && s.canSee && s.aimed
                && s.distance > 1.8 && s.distance < 5.5) {
            // carts need you on the ground and are limited: good players do not waste them
            if (!s.hasCarts || (carts > 0 && (s.targetGrounded || !t.adapts()))) {
                a.placeCrystal = true;
                fuse = Math.max(2, t.crystalDelay()) + (s.hasCarts ? 10 : 0);
                if (s.hasCarts) {
                    carts--;
                    retreat = t.adapts() ? 6 : 0;
                }
            }
        }

        // a spear cannot hit point blank: swap to the mace when rushed
        boolean close = mode == BotCommand.SPEAR && s.distance < 2;
        a.mace = close;
        double reach = mode == BotCommand.SPEAR && !close ? o.reach() + 1.5 : o.reach();
        boolean in = s.canSee && Math.hypot(s.distance, s.rise) <= reach;
        inRange = in ? inRange + 1 : 0;

        boolean soon = cooldown <= 6 && s.distance <= reach + 0.8;
        if (o.crits() && mode != BotCommand.SPEAR && !critRolled && soon) {
            critRolled = true;
            crit = random.nextFloat() < t.crit();
        }
        if (crit && s.onGround && soon) {
            a.jump = true;
            a.sprint = false;
        }
        if (cooldown > 0 || !in || !s.aimed || inRange <= o.reaction() / 3) {
            ready = 0;
            return;
        }
        ready++;
        boolean breakShield = s.targetBlocking && (mode == BotCommand.AXE || (s.hasAxe && remembersAxe(t)));
        // wait for the fall that makes a crit, but never longer than a jump takes
        if (crit && !s.falling && ready < 14 && !breakShield) {
            return;
        }
        if (s.targetBlocking && !breakShield && t.adapts() && ready < 20) {
            return;
        }
        if (s.targetImmune && t.adapts() && ready < 12) {
            return; // a hit now would do nothing
        }
        a.swing = Swing.MELEE;
        a.sword = mode == BotCommand.AXE && swordTicks > 0 && !s.targetBlocking;
        a.axe = breakShield && mode != BotCommand.AXE;
        a.hit = random.nextFloat() < t.accuracy();
        a.sprintHit = a.hit && sprintCharged && !s.falling;
        if (a.sprintHit) {
            sprintCharged = false;
        }
        if (a.hit && o.wtap() && random.nextFloat() < t.wtap()) {
            sprintPause = 3;
            stepBack = t.adapts() && random.nextBoolean();
        }
        cooldown = (close ? 33 : BotCommand.weaponTicks(a.sword ? BotCommand.SWORD : mode)) + (t.slop() > 0 ? random.nextInt(t.slop() + 1) : 0);
        if (a.axe && a.hit) {
            cooldown = 3; // the shield is down: follow up with the weapon at once
        } else if (mode == BotCommand.AXE && breakShield && a.hit && s.hasSword && t.adapts()) {
            swordTicks = 60; // the shield is down for a while: the faster sword does more in that time
            cooldown = 3;
        } else if (o.shield() && s.hasShield && shieldDisabled == 0 && s.distance < 4 && random.nextFloat() < t.block()) {
            blockTicks = cooldown - 2; // shield up while the weapon recharges, down again in time to swing
        }
        crit = false;
        critRolled = false;
        ready = 0;
        if (mode == BotCommand.AXE && a.hit && t.adapts()) {
            retreat = 5;
        }
    }

    private void charge(Senses s, Options o, Action a) {
        chargeTicks--;
        a.charging = true;
        a.forward = 1;
        a.strafe = 0;
        a.sprint = true;
        if (Math.hypot(s.distance, s.rise) <= o.reach() + 0.8 && s.aimed) {
            a.swing = Swing.CHARGE;
            a.hit = random.nextFloat() < o.tier().accuracy();
            cooldown = BotCommand.weaponTicks(o.mode());
            chargeTicks = 0;
        }
        if (chargeTicks == 0) {
            chargeCooldown = o.tier().leapTicks() * 3;
        }
    }

    private void fly(Senses s, Options o, Action a) {
        leapAge++;
        a.mace = true;
        a.forward = 1;
        if (flight != 0) {
            glide(s, o, a);
            return;
        }
        if (o.attack() && s.falling && s.canSee && Math.hypot(s.distance, s.rise) <= 3.4) {
            a.swing = Swing.SMASH;
            a.axe = s.targetBlocking && s.hasAxe && remembersAxe(o.tier());
            a.hit = random.nextFloat() < o.tier().accuracy();
            land(o);
            if (a.hit && o.tier().adapts()) {
                leapCooldown /= 3; // bounce straight into the next one
            }
        } else if (leapAge > 5 && s.onGround) {
            land(o);
            if (o.tier().adapts()) {
                retreat = 10; // missed: cover up and get out before you punish the landing
                comboed = true;
            }
        }
    }

    /** Elytra: climb on rockets, dive at you, fold the wings above you and fall into the smash. */
    private void glide(Senses s, Options o, Action a) {
        if (leapAge > 140 || (leapAge > 8 && s.onGround)) {
            flight = 0;
            land(o);
            return;
        }
        a.glide = true;
        if (flight == CLIMB) {
            a.pitch = -50;
            a.rocket = leapAge % 20 == 2;
            if (s.height >= 6 + 4 * o.tier().lead() || leapAge > 40) {
                flight = DIVE;
            }
            return;
        }
        a.pitch = (float) Math.toDegrees(Math.atan2(s.height - 4, Math.max(1, s.distance)));
        // weak tiers fold early and drift past; the best wait until they are over your head
        if (s.height > 2 && s.distance <= (o.tier().adapts() ? 2.5 : 4.5)) {
            flight = 0;
            a.glide = false;
            return;
        }
        if (s.height < 2 && s.distance > 6 && leapAge < 90) {
            flight = CLIMB; // came in too low: boost and go round again
            a.rocket = true;
            leapAge = 21; // climbs for up to another second
        }
    }

    /** High tiers always reach for the axe against a shield; low ones only sometimes. */
    private boolean remembersAxe(BotCommand.Tier t) {
        return t.adapts() || random.nextFloat() < t.block() + 0.2f;
    }

    private void land(Options o) {
        flight = 0;
        leapAge = -1;
        leapCooldown = o.tier().leapTicks();
    }
}
