package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.render.LightmapTextureManager;

/** Fullbright: the lightmap reads a huge gamma. Your saved brightness setting is never changed. */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapMixin {
    @Redirect(method = "update(F)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;"))
    private Object tempest$fullbright(SimpleOption<?> option) {
        MixinProof.hit(MixinProof.LIGHT);
        if (WingConfig.fullbright && option == MinecraftClient.getInstance().options.getGamma()) {
            return switch (WingConfig.fullbrightMode) {
                case 0 -> 16.0; // adaptive: maximum gamma plus the hidden night-vision fallback
                case 1 -> (double) WingConfig.fullbrightGamma;
                default -> option.getValue(); // night-vision-only mode
            };
        }
        return option.getValue();
    }
}
