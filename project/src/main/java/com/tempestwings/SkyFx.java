package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.world.World;

/**
 * Client-only sky and cloud colour for the overworld. The colour is scaled by how bright vanilla's own colour is, so
 * day, sunset, night and rain keep working by themselves and the change never pops: switching it on or off eases in
 * over about a second. The server and the world are untouched.
 */
public final class SkyFx {
    private SkyFx() {}

    private static final float STEP = 0.05f; // per tick: 20 ticks from off to on
    private static float skyT;
    private static float cloudT;
    private static boolean overworld;

    public static void tick(MinecraftClient mc) {
        overworld = mc.world != null && mc.world.getRegistryKey() == World.OVERWORLD;
        skyT = ease(skyT, overworld && WingConfig.skyOn);
        cloudT = ease(cloudT, overworld && WingConfig.cloudOn);
    }

    private static float ease(float t, boolean on) {
        float target = on ? 1f : 0f;
        return t < target ? Math.min(target, t + STEP) : Math.max(target, t - STEP);
    }

    /** True while the sky colour is (still fading) on: the mixins skip all work otherwise. */
    public static boolean skyActive() {
        return skyT > 0f;
    }

    public static boolean cloudActive() {
        return cloudT > 0f;
    }

    /** Vanilla sky colour (ARGB) in, tinted colour out. The alpha byte is kept. */
    public static int sky(int vanilla) {
        return FxMath.tint(vanilla, WingConfig.skyHue, WingConfig.skySat, skyT * WingConfig.skyStrength / 100f);
    }

    public static int cloud(int vanilla) {
        return FxMath.tint(vanilla, WingConfig.cloudHue, WingConfig.cloudSat, cloudT);
    }

    /** Fog (rgb 0..1, in place) follows the sky so the horizon does not stay vanilla blue. */
    public static void fog(org.joml.Vector4f fog) {
        if (skyT <= 0f) {
            return;
        }
        int rgb = FxMath.tint(((int) (fog.x * 255f) << 16) | ((int) (fog.y * 255f) << 8) | (int) (fog.z * 255f),
                WingConfig.skyHue, WingConfig.skySat, skyT * WingConfig.skyStrength / 100f);
        fog.set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, fog.w);
    }
}
