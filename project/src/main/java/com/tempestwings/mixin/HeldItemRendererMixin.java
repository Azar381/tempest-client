package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.ItemFx;
import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/** Size, position, tilt and swing feel of the items you hold in first person (settings: Visuals page). */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    private static final String METHOD =
            "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V";

    // the floats, in order: tickProgress 0, pitch 1, swingProgress 2, equipProgress 3
    @ModifyVariable(method = METHOD, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float tempestwings$swing(float swingProgress) {
        return ItemFx.swing(swingProgress);
    }

    @Inject(method = METHOD, at = @At("HEAD"))
    private void tempestwings$scaleHead(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                        float swingProgress, ItemStack item, float equipProgress,
                                        MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                        CallbackInfo ci) {
        MixinProof.hit(MixinProof.HELD);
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
        if (ItemFx.heldActive(k, !item.isEmpty())) {
            Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            // scales and tilts around roughly where the hand is, so the item changes in place instead of sliding
            ItemFx.place(matrices, arm == Arm.RIGHT ? 1f : -1f, k, !item.isEmpty());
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
