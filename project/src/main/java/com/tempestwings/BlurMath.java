package com.tempestwings;

/** Screen-space math for the post effects. No Minecraft classes; covered by tools/SelfCheck.java. */
public final class BlurMath {
    private BlurMath() {}

    /** Longest smear, as a fraction of the screen. */
    public static final float MAX_BLUR = 0.08f;

    /**
     * Blur vector in texture coordinates for a camera turn of (dYaw, dPitch) degrees over {@code seconds}, or null when
     * it is too small to see or too big to be a real turn (teleport, view snap). The length follows turn speed, not
     * frame rate: full strength is a 1/24 s shutter.
     */
    public static float[] vector(float dYaw, float dPitch, float seconds, float strength, float vfov, float aspect) {
        float yaw = ((dYaw % 360f) + 540f) % 360f - 180f;
        if (!(strength > 0.01f) || !(seconds > 0f) || !(Math.abs(yaw) <= 90f) || !(Math.abs(dPitch) <= 90f)) {
            return null;
        }
        float shutter = Math.min(1f, strength) / 24f / Math.max(1f / 500f, seconds);
        double half = Math.tan(Math.toRadians(Math.max(1f, vfov)) / 2);
        double hfov = Math.toDegrees(2 * Math.atan(half * aspect));
        // turning right moves the picture left, looking down moves it up: the two axes have opposite signs
        float x = (float) (yaw * shutter / hfov);
        float y = (float) (-dPitch * shutter / Math.max(1f, vfov));
        float length = (float) Math.hypot(x, y);
        if (!(length >= 0.0015f)) {
            return null;
        }
        float k = Math.min(1f, MAX_BLUR / length);
        return new float[] {x * k, y * k};
    }

    /** {u, v, visibility 0..1} of the sun on screen, or null when it is down or behind you. */
    public static float[] sun(long timeOfDay, float yaw, float pitch, float vfov, float aspect) {
        double a = 2 * Math.PI * (Math.floorMod(timeOfDay, 24000L) - 6000L) / 24000.0;
        double sx = -Math.sin(a); // the sun travels east (+x) to west in the x/y plane
        double sy = Math.cos(a);
        if (sy <= 0.01) {
            return null;
        }
        double ya = Math.toRadians(yaw);
        double pa = Math.toRadians(pitch);
        double fx = -Math.sin(ya) * Math.cos(pa);
        double fy = -Math.sin(pa);
        double fz = Math.cos(ya) * Math.cos(pa);
        double rx = -Math.cos(ya);
        double rz = -Math.sin(ya);
        double z = sx * fx + sy * fy;
        if (z <= 0.1) {
            return null;
        }
        double x = sx * rx;
        double y = sx * (-rz * fy) + sy * (rz * fx - rx * fz);
        double half = Math.tan(Math.toRadians(vfov) / 2);
        double u = 0.5 + x / z / (2 * half * aspect);
        double v = 0.5 + y / z / (2 * half);
        double off = Math.max(Math.abs(u - 0.5), Math.abs(v - 0.5));
        double visibility = Math.max(0, Math.min(1, (1.0 - off) * 2)) * Math.min(1, sy * 5);
        return visibility <= 0.01 ? null : new float[] {(float) u, (float) v, (float) visibility};
    }
}
