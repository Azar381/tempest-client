package com.tempestwings.mixin;

import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tempestwings.MixinProof;
import com.tempestwings.SkyFx;

import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;

/** Lets the horizon follow a custom sky colour. Water, lava and powder snow fog are left alone. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Inject(method = "getFogColor(Lnet/minecraft/client/render/Camera;FLnet/minecraft/client/world/ClientWorld;IF)Lorg/joml/Vector4f;",
            at = @At("RETURN"))
    private void tempest$fog(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness,
                             CallbackInfoReturnable<Vector4f> cir) {
        MixinProof.hit(MixinProof.FOG);
        if (SkyFx.skyActive() && camera.getSubmersionType() == CameraSubmersionType.NONE) {
            SkyFx.fog(cir.getReturnValue());
        }
    }
}
