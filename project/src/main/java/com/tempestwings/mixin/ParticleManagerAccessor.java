package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;

/** Builds a particle without going through addParticle(effect, ...), which Sodium Extra cancels per type. */
@Mixin(ParticleManager.class)
public interface ParticleManagerAccessor {
    @Invoker("createParticle")
    <T extends ParticleEffect> Particle tempest$create(T effect, double x, double y, double z,
                                                       double velocityX, double velocityY, double velocityZ);
}
