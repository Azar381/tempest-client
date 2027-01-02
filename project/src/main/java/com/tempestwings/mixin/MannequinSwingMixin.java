package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.MannequinEntity;

/**
 * Vanilla never advances a mannequin's arm swing (only players and mobs do it), so the practice bot's hits landed
 * with its arm still. This ticks the swing for mannequins, on the client that draws it and on the server.
 */
@Mixin(LivingEntity.class)
public abstract class MannequinSwingMixin {
    @Shadow
    protected abstract void tickHandSwing();

    @Inject(method = "tickMovement", at = @At("TAIL"), require = 1)
    private void tempest$tickMannequinSwing(CallbackInfo ci) {
        if ((Object) this instanceof MannequinEntity) {
            tickHandSwing();
        }
    }
}
