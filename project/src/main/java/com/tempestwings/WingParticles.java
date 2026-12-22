package com.tempestwings;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/**
 * Particles and sounds: ambient particles on the wing surface of every player whose wings are open,
 * plus the reveal effects (energy gathering during the charge, a radial burst and sounds when the
 * wings shoot out).
 */
public final class WingParticles {
    private WingParticles() {}

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        ClientPlayerEntity me = client.player;
        if (world == null || me == null || !WingConfig.enabled) {
            return;
        }
        WingStyle style = WingConfig.style;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float[] m = new float[3];

        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            WingAnimator.State s = WingAnimator.INSTANCE.peek(player.getId());
            if (s == null) {
                continue;
            }
            int events = s.takeEvents();
            // the animator only runs while the player model is drawn, so in first person its state can be stale
            if (!WingVisibility.wanted(player.getId())) {
                continue;
            }
            double dx = player.getX() - me.getX();
            double dz = player.getZ() - me.getZ();
            if (dx * dx + dz * dz > 40.0 * 40.0) {
                continue;
            }

            double yaw = Math.toRadians(player.getBodyYaw());
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            // facing = (-sin, cos); the player's right = (-cos, -sin); behind = (sin, -cos)
            double rightX = -cos;
            double rightZ = -sin;
            double backX = sin;
            double backZ = -cos;

            if (WingConfig.sounds) {
                if ((events & WingAnimator.EV_CHARGE) != 0 && WingConfig.soundCharge) {
                    sound(world, player, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.8f, 1.7f);
                }
                if ((events & WingAnimator.EV_BURST) != 0 && WingConfig.soundBurst) {
                    sound(world, player, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.6f, 0.6f);
                    sound(world, player, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 0.7f);
                }
                if ((events & WingAnimator.EV_FLAP) != 0 && WingConfig.soundFlap) {
                    sound(world, player, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.9f, 0.9f + rng.nextFloat() * 0.2f);
                }
            }
            if (!WingConfig.particles) {
                continue;
            }

            double cx = player.getX() + backX * 0.25;
            double cy = player.getY() + 1.05;
            double cz = player.getZ() + backZ * 0.25;
            if ((events & WingAnimator.EV_BURST) != 0) {
                burst(world, rng, style, cx, cy, cz, rightX, rightZ, backX, backZ);
            }
            if (s.stage == WingAnimator.STAGE_CHARGE) {
                gather(world, rng, style, cx, cy, cz);
            }

            if (s.open < 0.45f) {
                continue;
            }
            if (WingConfig.lowLag && (world.getTime() & 1) == 1) {
                continue; // half the trail particles
            }
            WingGeometry.Pose pose = s.pose();
            float g = s.glide;
            float open = Math.min(1f, s.open);
            boolean lower = WingConfig.secondPair && style.lowerScale > 0f;
            float scale = WingConfig.scale * s.grow;
            // the bigger the wings are during the reveal, the more they shed
            float boost = s.revealing() ? 3f : 1f;

            for (int side = -1; side <= 1; side += 2) {
                spawn(world, rng, player, style, style.particle, style.particleChance * open * boost * (1f + g * 0.6f),
                        pose, scale, g, side, lower, rightX, rightZ, backX, backZ, m);
                if (style.particle2 != null) {
                    spawn(world, rng, player, style, style.particle2, style.particleChance2 * open * boost,
                            pose, scale, g, side, lower, rightX, rightZ, backX, backZ, m);
                }
            }
        }
    }

    private static void sound(ClientWorld world, AbstractClientPlayerEntity player, SoundEvent event,
                              float volume, float pitch) {
        // the PLAYERS category keeps Minecraft's own Players and Master volume sliders in charge; this scales on top
        world.playSoundClient(player.getX(), player.getY() + 1.0, player.getZ(), event, SoundCategory.PLAYERS,
                volume * WingConfig.soundVolume, pitch, true);
    }

    /** Energy streaming into the back while the wings charge. */
    private static void gather(ClientWorld world, ThreadLocalRandom rng, WingStyle style,
                               double cx, double cy, double cz) {
        for (int i = 0; i < 3; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            double b = Math.acos(2 * rng.nextDouble() - 1);
            double r = 1.6 + rng.nextDouble() * 1.2;
            double ox = Math.sin(b) * Math.cos(a) * r;
            double oy = Math.cos(b) * r;
            double oz = Math.sin(b) * Math.sin(a) * r;
            ParticleEffect effect = i == 0 ? ParticleTypes.END_ROD : style.particle;
            double k = 0.045;
            Fx.particle(effect, cx + ox, cy + oy, cz + oz, -ox * k, -oy * k, -oz * k);
        }
    }

    /** The shockwave when the wings shoot out: a ring of particles flung outwards in the plane of the back. */
    private static void burst(ClientWorld world, ThreadLocalRandom rng, WingStyle style,
                              double cx, double cy, double cz,
                              double rightX, double rightZ, double backX, double backZ) {
        Fx.particle(ParticleTypes.GUST, cx, cy, cz, 0, 0, 0);
        for (int i = 0; i < 48; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            double speed = 0.18 + rng.nextDouble() * 0.38;
            double side = Math.cos(a) * speed;
            double up = Math.sin(a) * speed * 0.8;
            double vx = rightX * side + backX * (0.05 + rng.nextDouble() * 0.08);
            double vz = rightZ * side + backZ * (0.05 + rng.nextDouble() * 0.08);
            ParticleEffect effect;
            switch (i % 4) {
                case 0 -> effect = style.particle;
                case 1 -> effect = ParticleTypes.END_ROD;
                case 2 -> effect = ParticleTypes.CLOUD;
                default -> effect = style.particle2 != null ? style.particle2 : ParticleTypes.POOF;
            }
            Fx.particle(effect, cx, cy, cz, vx, up, vz);
        }
    }

    private static void spawn(ClientWorld world, ThreadLocalRandom rng, AbstractClientPlayerEntity player,
                              WingStyle style, ParticleEffect effect, float chance, WingGeometry.Pose pose,
                              float scale, float g, int side, boolean lower, double rightX, double rightZ,
                              double backX, double backZ, float[] m) {
        if (chance <= 0f || rng.nextFloat() > chance) {
            return;
        }
        WingGeometry.Layer layer = lower && rng.nextFloat() < 0.3f
                ? WingGeometry.Layer.lower(style.lowerScale) : WingGeometry.Layer.MAIN;
        // a random spot on the wing surface, biased towards the outer half
        float u = 0.25f + 0.75f * rng.nextFloat();
        float r = rng.nextFloat();
        style.model.point(pose, layer, side, scale, u, r, m);

        // model space -> world: standing, +y is down and +z is behind; gliding the body lies flat
        float up = WingGeometry.lerp(1.501f - m[1], 0.55f + (m[2] - 0.17f), g);
        float back = WingGeometry.lerp(m[2], 0.30f + (m[1] - 0.12f), g);

        double x = player.getX() + rightX * m[0] + backX * back + (rng.nextDouble() - 0.5) * 0.15;
        double y = player.getY() + up + (rng.nextDouble() - 0.5) * 0.15;
        double z = player.getZ() + rightZ * m[0] + backZ * back + (rng.nextDouble() - 0.5) * 0.15;
        Fx.particle(effect, x, y, z,
                (rng.nextDouble() - 0.5) * 0.02, 0.01 + rng.nextDouble() * 0.02, (rng.nextDouble() - 0.5) * 0.02);
    }
}
