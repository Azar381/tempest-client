package com.tempestwings;

import com.tempestwings.mixin.ParticleManagerAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;

/**
 * Spawns Tempest's own particles. They are switched by Tempest's menu only, so the particle filters of Sodium Extra
 * (and the vanilla Particles option) keep applying to the game's particles without hiding these.
 */
public final class Fx {
    private Fx() {}

    /** Particles really created; the smoke test reads this. */
    public static int spawned;
    private static int budget;

    /** A new client tick: the particle limit counts from zero again. */
    static void newTick() {
        budget = WingConfig.particleLimit;
    }

    /** The particle made, or null when this tick's limit is used up or the game declined it. */
    static Particle particle(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz) {
        if (budget <= 0) {
            return null;
        }
        ParticleManager manager = MinecraftClient.getInstance().particleManager;
        Particle p = ((ParticleManagerAccessor) manager).tempest$create(effect, x, y, z, vx, vy, vz);
        if (p != null) {
            manager.addParticle(p);
            spawned++;
            budget--;
        }
        return p;
    }
}
