package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.HudOverlay;
import com.tempestwings.MixinProof;

import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;

/** Feeds physical mouse buttons to the HUD, so it counts clicks and not the state of the attack key. */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton(JLnet/minecraft/client/input/MouseInput;I)V", at = @At("HEAD"))
    private void tempest$click(long window, MouseInput input, int action, CallbackInfo ci) {
        MixinProof.hit(MixinProof.MOUSE);
        if (action == 1 || action == 0) {
            HudOverlay.mouse(input.button(), action == 1);
        }
    }
}
