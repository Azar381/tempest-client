package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.ItemFx;
import com.tempestwings.MixinProof;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemStackEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.random.Random;

/** Size and height of items lying on the ground. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    @Inject(method = "renderStack", at = @At("HEAD"))
    private static void tempest$ground(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                       ItemStackEntityRenderState state, Random random, CallbackInfo ci) {
        MixinProof.hit(MixinProof.GROUND);
        if (ItemFx.groundActive()) {
            ItemFx.ground(matrices);
        }
    }
}
