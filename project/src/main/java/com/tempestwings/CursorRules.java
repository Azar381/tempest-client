package com.tempestwings;

/**
 * Pure rules for virtual cursor centring on Minecraft screen transitions.
 *
 * <p>The launcher-side grab state only tells us that the game left gameplay.
 * It cannot tell the difference between opening a chest with a right click,
 * clicking a button that opens another screen, or a loading overlay taking
 * over. Minecraft itself calls {@code MinecraftClient.setScreen} for every
 * screen change, so the client mod tracks that lifecycle instead.
 */
public final class CursorRules {
    private Object lastScreen;
    private boolean hasLast;

    /**
     * Records a screen transition.
     *
     * @param screen the new current screen (may be null when the screen closes)
     * @param interactive true when the new screen takes mouse input
     * @return true only for a transition into a different interactive screen
     */
    public boolean onScreen(Object screen, boolean interactive) {
        boolean changed = !hasLast || lastScreen != screen;
        lastScreen = screen;
        hasLast = true;
        if (screen == null || !changed || !interactive) {
            return false;
        }
        return true;
    }

    /** True after the first screen transition has been seen. */
    public boolean hasSeenScreen() {
        return hasLast;
    }

    public void reset() {
        lastScreen = null;
        hasLast = false;
    }

    /**
     * Screens that are not interactive game interfaces. Loading, connecting
     * and splash overlays keep the game busy and must not move the cursor.
     */
    public static boolean isInteractive(String simpleClassName) {
        if (simpleClassName == null) {
            return true;
        }
        switch (simpleClassName) {
            case "LevelLoadingScreen":
            case "DownloadingTerrainScreen":
            case "ConnectScreen":
            case "SplashOverlay":
            case "OverlayScreen":
            case "ReconfiguringScreen":
            case "DisconnectedScreen":
                return false;
            default:
                return true;
        }
    }

    /**
     * Maps the centre of Minecraft's logical GUI viewport to window pixels.
     *
     * <p>{@code logicalViewportSize} is {@code Screen.width} or
     * {@code Screen.height} in GUI-scaled units. {@code windowScaledSize} is
     * {@code Window.getScaledWidth()} or {@code getScaledHeight()}, and
     * {@code windowPixelSize} is {@code Window.getWidth()} or
     * {@code getHeight()} (the real Minecraft window, not Android display
     * pixels). The mapping is linear about the origin, so the centre is the
     * same for every GUI scale, landscape size and renderer offset. When the
     * GUI viewport does not fill the whole window, only the active viewport
     * centre is returned.
     */
    public static double centerCoordinate(int logicalViewportSize, int windowScaledSize, int windowPixelSize) {
        if (windowPixelSize <= 0) {
            return 0.0;
        }
        if (logicalViewportSize <= 0 || windowScaledSize <= 0) {
            return windowPixelSize / 2.0;
        }
        return (logicalViewportSize / 2.0) * ((double) windowPixelSize / (double) windowScaledSize);
    }
}
