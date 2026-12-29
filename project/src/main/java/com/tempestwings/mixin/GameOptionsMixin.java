package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.client.option.GameOptions;

/** The menu blur amount: our own radius while a TEMPEST menu is open, the player's game setting everywhere else. */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Inject(method = "getMenuBackgroundBlurrinessValue()I", at = @At("HEAD"), cancellable = true)
    private void tempest$blur(CallbackInfoReturnable<Integer> cir) {
        int own = WingConfig.menuBlur();
        if (own >= 0) {
            MixinProof.hit(MixinProof.MENU_BLUR);
            cir.setReturnValue(own);
        }
    }
}
