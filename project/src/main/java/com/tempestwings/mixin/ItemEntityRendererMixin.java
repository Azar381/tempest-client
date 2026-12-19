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
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;

/** Size and height of items lying on the ground. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    // renderStack is not on the path of a dropped item: both the entity renderer and the 5-argument render end up in this one
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
            + "ILnet/minecraft/client/render/entity/state/ItemStackEntityRenderState;Lnet/minecraft/util/math/random/Random;"
            + "Lnet/minecraft/util/math/Box;)V", at = @At("HEAD"))
    private static void tempest$ground(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                       ItemStackEntityRenderState state, Random random, Box box, CallbackInfo ci) {
        MixinProof.hit(MixinProof.GROUND);
        if (ItemFx.groundActive()) {
            ItemFx.ground(matrices);
        }
    }
}
