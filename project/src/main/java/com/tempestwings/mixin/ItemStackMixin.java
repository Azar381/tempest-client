package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.item.ItemStack;

/** The "Enchantment glint" switch: only the question "does this draw a glint" is answered differently. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "hasGlint", at = @At("HEAD"), cancellable = true)
    private void tempest$glint(CallbackInfoReturnable<Boolean> cir) {
        MixinProof.hit(MixinProof.GLINT);
        if (!WingConfig.glint) {
            cir.setReturnValue(false);
        }
    }
}
