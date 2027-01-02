package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.tempestwings.MixinProof;
import com.tempestwings.WingConfig;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;

/** Hides rain and snow by reporting no rain or thunder to the client world only (the integrated server is untouched). */
@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "getRainGradient(F)F", at = @At("RETURN"), cancellable = true)
    private void tempest$noRain(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld) {
            MixinProof.hit(MixinProof.WEATHER);
            if (WingConfig.hideWeather) {
                cir.setReturnValue(0f);
            }
        }
    }

    @Inject(method = "getThunderGradient(F)F", at = @At("RETURN"), cancellable = true)
    private void tempest$noThunder(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if (WingConfig.hideWeather && (Object) this instanceof ClientWorld) {
            cir.setReturnValue(0f);
        }
    }
}
