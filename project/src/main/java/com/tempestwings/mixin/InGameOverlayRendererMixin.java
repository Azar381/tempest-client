package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;

/**
 * On-screen fire (move it down in texture pixels, make it smaller) and the size of the totem pop.
 * Everything is cosmetic and read from {@link WingConfig}.
 */
@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    private static final String FIRE =
            "renderFireOverlay(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/texture/Sprite;)V";
    private static final String FLOATING =
            "renderFloatingItem(Lnet/minecraft/client/util/math/MatrixStack;FLnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V";

    @Inject(method = FIRE, at = @At("HEAD"))
    private static void tempestwings$fireHead(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Sprite sprite,
                                              CallbackInfo ci) {
        matrices.push();
        MixinProof.hit(MixinProof.FIRE);
        // 1 texture pixel = 1/16 of the 1-block-tall fire quad
        float down = WingConfig.fireLowerPx / 16f;
        float size = WingConfig.fireSizePct / 100f;
        if (down > 0f) {
            matrices.translate(0f, -down, 0f);
        }
        if (size < 0.999f) {
            // x/y only: a uniform scale around the camera would not change how big it looks
            matrices.scale(size, size, 1f);
        }
    }

    @Inject(method = FIRE, at = @At("RETURN"))
    private static void tempestwings$fireReturn(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                                Sprite sprite, CallbackInfo ci) {
        matrices.pop();
    }

    /** The pop-up totem is scaled once by the vanilla code; we multiply that scale by our own factor. */
    @ModifyArgs(method = FLOATING,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;scale(FFF)V"))
    private void tempestwings$totemPop(Args args) {
        MixinProof.hit(MixinProof.TOTEM_POP);
        float k = WingConfig.totemPopPct / 100f;
        if (Math.abs(k - 1f) > 0.001f) {
            args.set(0, args.<Float>get(0) * k);
            args.set(1, args.<Float>get(1) * k);
            args.set(2, args.<Float>get(2) * k);
        }
    }
}
