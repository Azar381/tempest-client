package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.WingConfig;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/** Makes the items you hold in first person smaller or bigger (settings: Visuals page). */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    private static final String METHOD =
            "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V";

    @Inject(method = METHOD, at = @At("HEAD"))
    private void tempestwings$scaleHead(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                        float swingProgress, ItemStack item, float equipProgress,
                                        MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                        CallbackInfo ci) {
        // always push, so the pop at RETURN is always balanced
        matrices.push();
        float k = 1f;
        if (item.isOf(Items.SHIELD)) {
            k = WingConfig.shieldPct / 100f;
        } else if (item.isOf(Items.TOTEM_OF_UNDYING)) {
            k = WingConfig.totemPct / 100f;
        } else if (!item.isEmpty()) {
            k = WingConfig.heldPct / 100f;
        }
        if (Math.abs(k - 1f) > 0.001f) {
            Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            float side = arm == Arm.RIGHT ? 1f : -1f;
            // scale around roughly where the hand is, so the item shrinks in place instead of sliding to the centre
            float px = 0.56f * side;
            float py = -0.52f;
            float pz = -0.72f;
            matrices.translate(px, py, pz);
            matrices.scale(k, k, k);
            matrices.translate(-px, -py, -pz);
        }
    }

    @Inject(method = METHOD, at = @At("RETURN"))
    private void tempestwings$scaleReturn(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                          float swingProgress, ItemStack item, float equipProgress,
                                          MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                          CallbackInfo ci) {
        matrices.pop();
    }
}
