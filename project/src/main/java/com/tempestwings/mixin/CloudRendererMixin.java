package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.tempestwings.MixinProof;
import com.tempestwings.SkyFx;

import net.minecraft.client.render.CloudRenderer;

/** Tints the clouds (SkyFx.cloud). Does nothing unless the cloud colour is switched on. */
@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
    @ModifyVariable(method = "renderClouds(ILnet/minecraft/client/option/CloudRenderMode;FLnet/minecraft/util/math/Vec3d;JF)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int tempest$clouds(int color) {
        MixinProof.hit(MixinProof.CLOUD);
        return SkyFx.cloudActive() ? SkyFx.cloud(color) : color;
    }
}
