package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.tempestwings.CinematicCamera;
import com.tempestwings.MixinProof;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Lets {@link CinematicCamera} move the render camera after vanilla has placed it. Does nothing while no shot runs. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private Vec3d pos;

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    public abstract float getYaw();

    @Shadow
    public abstract float getPitch();

    @Inject(method = "update(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;ZZF)V", at = @At("TAIL"))
    private void tempestclient$cinematic(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView,
                                         float tickProgress, CallbackInfo ci) {
        MixinProof.hit(MixinProof.CAMERA);
        if (CinematicCamera.active()
                && CinematicCamera.apply(tickProgress, pos.x, pos.y, pos.z, getYaw(), getPitch())) {
            setPos(CinematicCamera.outX, CinematicCamera.outY, CinematicCamera.outZ);
            setRotation(CinematicCamera.outYaw, CinematicCamera.outPitch);
        }
    }
}
