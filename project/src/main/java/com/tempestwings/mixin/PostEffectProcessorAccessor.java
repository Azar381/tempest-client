package com.tempestwings.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.util.Identifier;

/** The persistent targets of a post effect, so motion blur can drop or hand over its previous frame. */
@Mixin(PostEffectProcessor.class)
public interface PostEffectProcessorAccessor {
    @Accessor("framebuffers")
    Map<Identifier, Framebuffer> tempest$framebuffers();
}
