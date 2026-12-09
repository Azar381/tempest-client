package com.tempestwings;

import java.util.Map;

import com.tempestwings.mixin.PostEffectProcessorAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.util.Identifier;

/**
 * Motion blur: each frame is mixed with the previous output, which lives in the persistent "history" target of a
 * post effect. Runs after the world and hand are drawn and before the HUD, so the HUD stays sharp. Minecraft
 * creates, clears and resizes the targets.
 */
public final class MotionBlur {
    private MotionBlur() {}

    private static final Identifier[] IDS = new Identifier[BlurMath.LEVELS + 1];

    static {
        for (int i = 1; i < IDS.length; i++) {
            IDS[i] = Identifier.of(TempestWingsClient.MOD_ID, "motion_blur_" + i);
        }
    }

    private static PostEffectProcessor last;
    private static int lastLevel;
    private static long lastNanos;
    private static float frameSeconds = 1f / 60f;

    public static void render(MinecraftClient mc, ObjectAllocator allocator) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L
                ? 1f / 60f
                : Math.max(0f, Math.min(0.1f, (now - lastNanos) / 1.0e9f));
        lastNanos = now;
        frameSeconds += (dt - frameSeconds) * 0.1f;

        int level = WingConfig.motionBlur && mc.world != null
                ? BlurMath.level(WingConfig.blurStrength, frameSeconds, lastLevel) : 0;
        PostEffectProcessor processor = level == 0 ? null : load(mc, level);
        if (processor == null) {
            historyValid = false;
            lastLevel = 0; // no hysteresis carried over from before the blur was off
            return;
        }

        Map<Identifier, Framebuffer> history = history(processor);
        if (processor != last && last != null && lastLevel > 0 && load(mc, lastLevel) == last) {
            // A strength change selects another post-effect processor. Transfer the existing
            // persistent targets instead of deleting them: clearing this internal map leaves
            // the post-effect graph with missing targets and can corrupt the main framebuffer.
            Map<Identifier, Framebuffer> previous = history(last);
            for (Map.Entry<Identifier, Framebuffer> entry : previous.entrySet()) {
                Framebuffer replaced = history.put(entry.getKey(), entry.getValue());
                if (replaced != null && replaced != entry.getValue()) {
                    replaced.delete();
                }
            }
            previous.clear();
        }
        processor.render(mc.getFramebuffer(), allocator);

        last = processor;
        lastLevel = level;
    }

    private static PostEffectProcessor load(MinecraftClient mc, int level) {
        return mc.getShaderLoader().loadPostEffect(IDS[level], DefaultFramebufferSet.MAIN_ONLY);
    }

    private static Map<Identifier, Framebuffer> history(PostEffectProcessor processor) {
        return ((PostEffectProcessorAccessor) processor).tempest$framebuffers();
    }
}
