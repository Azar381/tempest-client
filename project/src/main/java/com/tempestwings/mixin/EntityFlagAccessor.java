package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.Entity;

/** Lets the practice bot open its Elytra: only players have a public way to start gliding. */
@Mixin(Entity.class)
public interface EntityFlagAccessor {
    @Invoker("setFlag")
    void tempest$setFlag(int index, boolean value);
}
