package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.CursorCenter;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/**
 * Watches the real Minecraft screen lifecycle. The destination screen has
 * already run {@code init} and has its GUI-scaled size when the injection at
 * the tail of {@code setScreen} runs, so the cursor is centred once for that
 * transition. Closing a screen, repeated calls with the same screen and
 * loading overlays do not centre.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "setScreen", at = @At("TAIL"))
    private void tempest$centerCursorOnScreen(Screen screen, CallbackInfo ci) {
        CursorCenter.onScreenChanged((MinecraftClient) (Object) this);
    }
}
