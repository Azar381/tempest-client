package com.tempestwings;

import java.nio.ByteBuffer;
import java.util.Map;

import org.lwjgl.system.MemoryStack;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.tempestwings.mixin.PostEffectPassAccessor;
import com.tempestwings.mixin.PostEffectProcessorAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * Sun rays, bloom and motion blur. Each is a post effect with one vec4 uniform "Params" written every frame, run after
 * the world and before your hand and the HUD. No history buffers: nothing is carried from one frame to the next, so
 * there is nothing to ghost, flip or clear. A disabled effect (or a still camera, for blur) costs nothing.
 */
public final class PostFx {
    private PostFx() {}

    private static final Identifier SUN = Identifier.of(TempestWingsClient.MOD_ID, "sun_rays");
    private static final Identifier BLOOM = Identifier.of(TempestWingsClient.MOD_ID, "bloom");
    private static final Identifier BLUR = Identifier.of(TempestWingsClient.MOD_ID, "motion_blur");
    // texture samples (steps, or directions for bloom) at low, medium and high quality
    private static final int[] SUN_STEPS = {12, 24, 40};
    private static final int[] BLOOM_STEPS = {4, 8, 12};
    private static final int[] BLUR_STEPS = {6, 12, 20};

    /** Frames each effect has really drawn; the smoke test reads these. */
    public static int sunFrames;
    public static int bloomFrames;
    public static int blurFrames;

    private static float lastYaw;
    private static float lastPitch;
    private static long lastNanos;
    private static Object lastWorld;

    public static void render(MinecraftClient mc, ObjectAllocator allocator) {
        if (mc.world == null) {
            lastWorld = null;
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        float yaw = camera.getYaw();
        float pitch = camera.getPitch();
        long now = System.nanoTime();
        float seconds = (now - lastNanos) / 1.0e9f;
        float vfov = mc.options.getFov().getValue() / Math.max(1f, Zoom.factor(1f));
        float aspect = (float) mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight());

        if (WingConfig.lowLag) {
            lastYaw = yaw;
            lastPitch = pitch;
            lastNanos = now;
            lastWorld = mc.world;
            return; // no full-screen passes at all
        }
        if (WingConfig.sunRays && mc.world.getRegistryKey() == World.OVERWORLD && mc.world.getRainGradient(1f) < 0.5f
                && mc.world.isSkyVisible(camera.getBlockPos())) {
            float[] sun = BlurMath.sun(mc.world.getTimeOfDay(), yaw, pitch, vfov, aspect);
            if (sun != null && run(mc, allocator, SUN, sun[0], sun[1], WingConfig.sunRaysStrength * sun[2],
                    SUN_STEPS[WingConfig.sunQuality])) {
                sunFrames++;
            }
        }
        if (WingConfig.bloom && WingConfig.bloomStrength > 0.01f
                && run(mc, allocator, BLOOM, WingConfig.bloomStrength, 0f, 0f, BLOOM_STEPS[WingConfig.bloomQuality])) {
            bloomFrames++;
        }
        // a new world or a long hitch has no meaningful "previous view"
        if (WingConfig.motionBlur && mc.world == lastWorld && seconds < 0.25f) {
            float[] v = BlurMath.vector(yaw - lastYaw, pitch - lastPitch, seconds, WingConfig.blurStrength, vfov, aspect);
            if (v != null && run(mc, allocator, BLUR, v[0], v[1], 0f, BLUR_STEPS[WingConfig.blurQuality])) {
                blurFrames++;
            }
        }
        lastYaw = yaw;
        lastPitch = pitch;
        lastNanos = now;
        lastWorld = mc.world;
    }

    private static boolean run(MinecraftClient mc, ObjectAllocator allocator, Identifier id, float x, float y, float z,
                               int steps) {
        PostEffectProcessor processor = mc.getShaderLoader().loadPostEffect(id, DefaultFramebufferSet.MAIN_ONLY);
        if (processor == null) {
            return false;
        }
        for (PostEffectPass pass : ((PostEffectProcessorAccessor) processor).tempest$passes()) {
            Map<String, GpuBuffer> uniforms = ((PostEffectPassAccessor) pass).tempest$uniforms();
            GpuBuffer buffer = uniforms.get("Params");
            if (buffer == null) {
                continue;
            }
            // vanilla's buffer is write-once: swap in a writable one (the pass closes it with its other buffers)
            if ((buffer.usage() & GpuBuffer.USAGE_COPY_DST) == 0) {
                buffer.close();
                buffer = RenderSystem.getDevice().createBuffer(() -> "tempest params",
                        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
                uniforms.put("Params", buffer);
            }
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = stack.malloc(16);
                data.putFloat(x).putFloat(y).putFloat(z).putFloat(steps).flip();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
            }
        }
        processor.render(mc.getFramebuffer(), allocator);
        return true;
    }
}
