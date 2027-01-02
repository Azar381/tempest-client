package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.MixinProof;
import com.tempestwings.WingVisibility;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Skips the vanilla elytra layer while the wings are out (or folding away). The moment the wings
 * are dismissed the elytra renders exactly as in vanilla again - no resource pack override involved.
 */
@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraFeatureRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
            at = @At("HEAD"),
            cancellable = true)
    private void tempestwings$hideVanillaElytra(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                                BipedEntityRenderState state, float limbAngle, float limbDistance,
                                                CallbackInfo ci) {
        MixinProof.hit(MixinProof.ELYTRA);
        if (state instanceof PlayerEntityRenderState playerState && WingVisibility.showing(playerState.id)) {
            ci.cancel();
        }
    }
}
