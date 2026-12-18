package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.tempestwings.MixinProof;
import com.tempestwings.SkyFx;

import net.minecraft.client.render.SkyRendering;

/** Tints the sky dome (SkyFx.sky). Does nothing unless the sky colour is switched on. */
@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
    @ModifyVariable(method = "renderTopSky(I)V", at = @At("HEAD"), argsOnly = true)
    private int tempest$sky(int color) {
        MixinProof.hit(MixinProof.SKY);
        return SkyFx.skyActive() ? SkyFx.sky(color) : color;
    }
}
