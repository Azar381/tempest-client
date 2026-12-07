package com.tempestwings.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.decoration.MannequinEntity;

/** Lets the practice bot drop the "NPC" line vanilla shows under a mannequin's name. */
@Mixin(MannequinEntity.class)
public interface MannequinAccessor {
    @Invoker("setHideDescription")
    void tempest$setHideDescription(boolean hide);
}
