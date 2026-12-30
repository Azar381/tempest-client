package com.tempestwings;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;

/**
 * Hit effect, kill effect, jump circle and drift. All of it is vanilla particles spawned on your own
 * client, so nothing is sent to a server. Only the Dust style takes a colour; the other styles use
 * their vanilla look.
 */
public final class VisualFx {
    private VisualFx() {}

    public static final String[] COLORS = {"Crimson", "Violet", "Cyan", "Gold", "Mint", "White", "Rose"};
    private static final int[] RGB = {0xC1121F, 0x8B7CFF, 0x5CC8FF, 0xFFD166, 0x3DDC97, 0xFFFFFF, 0xFF6B9A};
    public static final String[] STYLES = {"Dust (colored)", "Crit", "Magic hit", "Flame", "Soul fire", "End rod"};

    /** How long after a swing a death still counts as your kill. */
    private static final int KILL_WINDOW_TICKS = 40;

    private static Entity target;
    private static int targetTicks;
    private static ClientWorld targetWorld;
    private static boolean wasOnGround = true;
    private static int driftClock;

    public static int rgb(int color) {
        return RGB[Math.max(0, Math.min(RGB.length - 1, color))];
    }

    private static ParticleEffect effect(int style, int color) {
        return switch (style) {
            case 1 -> ParticleTypes.CRIT;
            case 2 -> ParticleTypes.ENCHANTED_HIT;
            case 3 -> ParticleTypes.FLAME;
            case 4 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 5 -> ParticleTypes.END_ROD;
            default -> new DustParticleEffect(rgb(color), 1.0f);
        };
    }

    /** Called when you swing at an entity (Fabric AttackEntityCallback, client side only). */
    public static void onAttack(Entity entity) {
        if (!(entity instanceof LivingEntity)) {
            return;
        }
        target = entity;
        targetWorld = MinecraftClient.getInstance().world;
        targetTicks = KILL_WINDOW_TICKS;
        if (WingConfig.hitFx) {
            burst(entity, effect(WingConfig.hitStyle, WingConfig.hitColor), WingConfig.hitAmount, 0.12);
        }
    }

    public static void tick(MinecraftClient mc) {
        ClientWorld world = mc.world;
        ClientPlayerEntity me = mc.player;
        if (world == null || me == null) {
            target = null;
            targetWorld = null;
            return;
        }
        if (target != null && targetWorld != world) {
            target = null; // changed dimension or world: that fight is over
        }
        if (target != null) {
            // isDead (no health left), not !isAlive: a mob that merely despawned or unloaded is not a kill
            if (target instanceof LivingEntity living && living.isDead()) {
                if (WingConfig.killFx) {
                    burst(target, effect(WingConfig.killStyle, WingConfig.killColor), WingConfig.killAmount, 0.22);
                }
                target = null;
            } else if (--targetTicks <= 0) {
                target = null;
            }
        }

        boolean ground = me.isOnGround();
        if (WingConfig.jumpFx && wasOnGround && !ground && me.getVelocity().y > 0.1) {
            ring(world, me.getX(), me.getY() + 0.05, me.getZ(), effect(0, WingConfig.jumpColor), WingConfig.jumpSize);
        }
        wasOnGround = ground;

        ItemStack held = me.getMainHandStack();
        if (WingConfig.bladeFx && me.handSwinging && me.handSwingTicks == 0
                && (held.isIn(ItemTags.SWORDS) || held.isIn(ItemTags.AXES))) {
            blade(me);
        }

        if (WingConfig.driftFx && (++driftClock & 1) == 0) {
            drift(world, me);
        }

        if (WingConfig.auraOn && !WingConfig.lowLag) {
            aura(me);
        }
    }

    static final String[] AURA_STYLES = {"Bloom", "Spark", "Mist", "Smoke", "Streak"};
    private static float auraDue;

    /** Your own particles around you, with every knob the menu offers. */
    private static void aura(ClientPlayerEntity me) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        ParticleEffect fx = switch (WingConfig.auraStyle) {
            case 1 -> ParticleTypes.ELECTRIC_SPARK;
            case 2 -> ParticleTypes.CLOUD;
            case 3 -> ParticleTypes.SMOKE;
            case 4 -> ParticleTypes.FIREWORK;
            default -> ParticleTypes.GLOW;
        };
        double speed = WingConfig.auraSpeed / 100.0 * 0.12;
        double spread = WingConfig.auraSpread / 100.0;
        float light = WingConfig.auraGlow / 100f / 255f;
        for (auraDue += WingConfig.auraCount / 20f; auraDue >= 1f; auraDue -= 1f) {
            double a = r.nextDouble(Math.PI * 2.0);
            double d = r.nextDouble(0.6, 0.9) * spread + 0.2;
            boolean streak = WingConfig.auraStyle == 4; // circles you; the rest drift any way
            Particle p = Fx.particle(fx, me.getX() + Math.cos(a) * d, me.getY() + r.nextDouble(0.0, 1.5),
                    me.getZ() + Math.sin(a) * d,
                    streak ? -Math.sin(a) * speed * 2.5 : r.nextDouble(-speed, speed + 1e-9),
                    streak ? 0.0 : r.nextDouble(-speed, speed + 1e-9) + speed * 0.3,
                    streak ? Math.cos(a) * speed * 2.5 : r.nextDouble(-speed, speed + 1e-9));
            if (p == null) {
                continue;
            }
            p.setMaxAge(WingConfig.auraLife);
            p.scale(WingConfig.auraSize / 100f);
            if (p instanceof BillboardParticle b) {
                int c = WingConfig.auraRgb;
                b.setColor((c >> 16 & 255) * light, (c >> 8 & 255) * light, (c & 255) * light);
            }
        }
    }

    private static void burst(Entity e, ParticleEffect fx, int amount, double speed) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null) {
            return;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double x = e.getX();
        double y = e.getBodyY(0.5);
        double z = e.getZ();
        for (int i = 0; i < amount; i++) {
            Fx.particle(fx, x + r.nextDouble(-0.3, 0.3), y + r.nextDouble(-0.3, 0.3), z + r.nextDouble(-0.3, 0.3),
                    r.nextDouble(-speed, speed), r.nextDouble(0, speed), r.nextDouble(-speed, speed));
        }
    }

    /** A flat ring on the ground that spreads out a little. */
    private static void ring(ClientWorld world, double x, double y, double z, ParticleEffect fx, float radius) {
        int n = 28;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2.0 * i / n;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            Fx.particle(fx, x + cos * radius, y, z + sin * radius, cos * 0.04, 0.0, sin * 0.04);
        }
    }

    /** A short arc in front of you, sweeping with the swing. */
    private static void blade(ClientPlayerEntity me) {
        ParticleEffect fx = effect(0, WingConfig.bladeColor);
        for (int i = 0; i < 13; i++) {
            double a = Math.toRadians(me.getYaw() - 60 + i * 10);
            Fx.particle(fx, me.getX() - Math.sin(a) * 1.6, me.getEyeY() - 0.55 + i * 0.03,
                    me.getZ() + Math.cos(a) * 1.6, 0, 0, 0);
        }
    }

    /** Slow particles floating around you. */
    private static void drift(ClientWorld world, ClientPlayerEntity me) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        ParticleEffect fx = effect(0, WingConfig.driftColor);
        for (int i = 0; i < WingConfig.driftAmount; i++) {
            double a = r.nextDouble(Math.PI * 2.0);
            double d = r.nextDouble(0.7, 1.4);
            Fx.particle(fx, me.getX() + Math.cos(a) * d, me.getY() + r.nextDouble(0.0, 1.9),
                    me.getZ() + Math.sin(a) * d, -Math.sin(a) * 0.01, r.nextDouble(0.0, 0.02), Math.cos(a) * 0.01);
        }
    }
}
