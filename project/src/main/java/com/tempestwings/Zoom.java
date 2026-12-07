package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

/** Zoom key: narrows the field of view (hold or toggle). The FOV change itself is in GameRendererMixin. */
public final class Zoom {
    private Zoom() {}

    private static boolean toggled;
    private static float prev = 1f;
    private static float cur = 1f;

    public static void tick(MinecraftClient mc, KeyBinding key) {
        boolean want = false;
        if (WingConfig.zoomOn && mc.player != null && mc.currentScreen == null) {
            if (WingConfig.zoomMode == 1) {
                while (key.wasPressed()) {
                    toggled = !toggled;
                }
                want = toggled;
            } else {
                toggled = false;
                while (key.wasPressed()) {
                    // drain presses, hold mode only looks at the key state
                }
                want = key.isPressed();
            }
        } else {
            while (key.wasPressed()) {
                // drain
            }
            toggled = false;
        }
        prev = cur;
        float target = want ? WingConfig.zoomFactor : 1f;
        cur = WingConfig.zoomSmooth ? cur + (target - cur) * 0.35f : target;
    }

    /** 1 = no zoom; the vanilla FOV is divided by this. */
    public static float factor(float tickProgress) {
        return prev + (cur - prev) * tickProgress;
    }
}
