package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tempestwings.MixinProof;
import com.tempestwings.PostFx;
import com.tempestwings.Recorder;
import com.tempestwings.Zoom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.Pool;

/** Zoom (divides the field of view while the zoom key is active) and post effects (after the world, before the hand), and the recorder (after everything). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Shadow
    @Final
    private Pool pool;

    @Inject(method = "renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
    private void tempest$postEffects(RenderTickCounter tickCounter, CallbackInfo ci) {
        MixinProof.hit(MixinProof.POST);
        PostFx.render(client, pool);
    }

    @Inject(method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V", at = @At("TAIL"))
    private void tempest$record(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MixinProof.hit(MixinProof.RECORD);
        Recorder.frame(client);
    }

    @Inject(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)F", at = @At("RETURN"), cancellable = true)
    private void tempest$zoom(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        MixinProof.hit(MixinProof.ZOOM);
        if (!changingFov) {
            return; // the fixed-FOV pass draws your hand; leave it alone
        }
        float f = Zoom.factor(tickProgress);
        if (f > 1.001f) {
            cir.setReturnValue(cir.getReturnValue() / f);
        }
    }
}
