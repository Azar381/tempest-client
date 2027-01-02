package com.tempestwings;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCursorPosCallback;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;

/**
 * Centres the mouse once when Minecraft opens an interactive screen.
 *
 * <p>The centre is calculated after the destination screen has run its
 * {@code init} method and its GUI-scaled width and height are known (the
 * {@code setScreen} tail). The position is sent with {@code glfwSetCursorPos}
 * and delivered to Minecraft's mouse handler through the registered cursor
 * position callback. On the Android GLFW stub {@code glfwSetCursorPos} only
 * stores the native cursor, so the callback is invoked explicitly; on desktop
 * GLFW the same coordinates are delivered twice and the second event has a
 * zero delta.
 */
public final class CursorCenter {
    private static final CursorRules RULES = new CursorRules();

    private CursorCenter() {
    }

    /** Called at the tail of {@code MinecraftClient.setScreen}. */
    public static void onScreenChanged(MinecraftClient client) {
        if (client == null) {
            return;
        }
        Screen screen = client.currentScreen;
        boolean interactive = screen != null && CursorRules.isInteractive(screen.getClass().getSimpleName());
        if (!RULES.onScreen(screen, interactive)) {
            return;
        }
        center(client, screen);
    }

    /**
     * Places the cursor at the centre of the active logical GUI viewport.
     *
     * @return true when the coordinates were sent to GLFW
     */
    public static boolean center(MinecraftClient client, Screen screen) {
        if (client == null || screen == null) {
            return false;
        }
        Window window = client.getWindow();
        if (window == null) {
            return false;
        }
        long handle = window.getHandle();
        int windowWidth = window.getWidth();
        int windowHeight = window.getHeight();
        if (handle == 0L || windowWidth <= 0 || windowHeight <= 0) {
            return false;
        }
        int scaledWidth = Math.max(1, window.getScaledWidth());
        int scaledHeight = Math.max(1, window.getScaledHeight());
        int guiWidth = screen.width > 0 ? screen.width : scaledWidth;
        int guiHeight = screen.height > 0 ? screen.height : scaledHeight;
        double x = CursorRules.centerCoordinate(guiWidth, scaledWidth, windowWidth);
        double y = CursorRules.centerCoordinate(guiHeight, scaledHeight, windowHeight);
        try {
            GLFW.glfwSetCursorPos(handle, x, y);
            deliverCursorPos(handle, x, y);
        } catch (Throwable t) {
            return false;
        }
        return true;
    }

    /**
     * On the Android LWJGL stub glfwSetCursorPos only changes the native
     * cursor and does not call the registered GLFW cursor position callback.
     * That stub exposes the callback in a public static field, so deliver the
     * new coordinates to Minecraft's mouse handler directly. Desktop LWJGL
     * has no such field and sends its own callback from the event loop.
     */
    private static void deliverCursorPos(long handle, double x, double y) {
        try {
            java.lang.reflect.Field field = GLFW.class.getField("mGLFWCursorPosCallback");
            Object callback = field.get(null);
            if (callback instanceof GLFWCursorPosCallback) {
                ((GLFWCursorPosCallback) callback).invoke(handle, x, y);
            }
        } catch (Throwable ignored) {
            // Standard desktop LWJGL: the callback arrives from the event loop.
        }
    }
}
