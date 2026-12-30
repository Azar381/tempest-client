package com.tempestwings.mixin;

import com.tempestwings.OutlineFx;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.OutlineRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;

/** Lets Tempest recolour the box around the targeted block. */
@Mixin(WorldRenderer.class)
public class BlockOutlineMixin {
    @Inject(method = "drawBlockOutline", at = @At("HEAD"), cancellable = true)
    private void tempest$outline(MatrixStack matrices, VertexConsumer lines, double cameraX, double cameraY,
            double cameraZ, OutlineRenderState state, int color, float lineWidth, CallbackInfo ci) {
        if (OutlineFx.draw(matrices, lines, cameraX, cameraY, cameraZ, state, lineWidth)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderTargetBlockOutline", at = @At("TAIL"))
    private void tempest$fill(VertexConsumerProvider.Immediate immediate, MatrixStack matrices, boolean translucent,
            WorldRenderState states, CallbackInfo ci) {
        OutlineFx.fill(immediate);
    }
}
