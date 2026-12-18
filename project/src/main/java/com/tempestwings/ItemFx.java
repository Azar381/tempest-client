package com.tempestwings;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Client-only look of items: where the item in your hand sits and how it is tilted, how its swing feels, and the size
 * and height of dropped items. Only the matrices used for drawing change; at the default settings nothing is applied,
 * so vanilla rendering is exactly what you get.
 */
public final class ItemFx {
    private ItemFx() {}

    // where vanilla puts the held item in view space; scaling and tilting pivot here so the item stays in your hand
    private static final float PIVOT_X = 0.56f;
    private static final float PIVOT_Y = -0.52f;
    private static final float PIVOT_Z = -0.72f;

    /** The swing animation's progress, reshaped by "Swing feel" (100% leaves it alone). */
    public static float swing(float progress) {
        return WingConfig.swingPct == 100 ? progress : FxMath.swingCurve(progress, WingConfig.swingPct / 100f);
    }

    /** True if the held item needs a matrix change at all: a size other than 100% or any position or tilt. */
    public static boolean heldActive(float size, boolean item) {
        return Math.abs(size - 1f) > 0.001f
                || item && (WingConfig.heldX != 0 || WingConfig.heldY != 0 || WingConfig.heldZ != 0 || WingConfig.heldTilt != 0);
    }

    /** Called before vanilla draws the held item; the matrix already holds the camera. side is 1 right, -1 left. */
    public static void place(MatrixStack matrices, float side, float size, boolean item) {
        float dx = item ? WingConfig.heldX / 100f : 0f;
        float dy = item ? WingConfig.heldY / 100f : 0f;
        float dz = item ? WingConfig.heldZ / 100f : 0f;
        matrices.translate(side * PIVOT_X + dx, PIVOT_Y + dy, PIVOT_Z + dz);
        if (item && WingConfig.heldTilt != 0) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(WingConfig.heldTilt));
        }
        matrices.scale(size, size, size);
        matrices.translate(-side * PIVOT_X, -PIVOT_Y, -PIVOT_Z);
    }

    public static boolean groundActive() {
        return WingConfig.groundPct != 100 || WingConfig.groundLift != 0;
    }

    /** Called before a dropped item is drawn; the matrix is already at the item. */
    public static void ground(MatrixStack matrices) {
        float s = WingConfig.groundPct / 100f;
        matrices.translate(0f, WingConfig.groundLift / 100f, 0f);
        matrices.scale(s, s, s);
    }
}
