package com.tempestwings;

/**
 * Maps a wing's flat 2D design space (u = outwards, v = up, z = behind the wing root) onto model
 * space. Also handles the "emerge" animation: while emerging, the root sits inside the torso and the
 * wing slides out through the back.
 */
final class WingFrame {
    private static final float HINGE = 0.28f;
    private final int side;
    private final float ox;
    private final float oy;
    private final float oz;
    private final float cr;
    private final float sr;
    private final float phase;
    private final float dih;

    WingFrame(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float rho) {
        float em = WingGeometry.smooth(pose.emerge());
        this.side = side;
        this.ox = side * WingGeometry.ROOT_X * em;
        this.oy = WingGeometry.ROOT_Y + layer.rootDy() + (1f - em) * 0.30f;
        this.oz = WingGeometry.lerp(-0.07f, WingGeometry.ROOT_Z + layer.rootDz(), em);
        this.cr = (float) Math.cos(rho);
        this.sr = (float) Math.sin(rho);
        this.phase = pose.phase() + layer.phaseOffset();
        this.dih = pose.dihedral();
    }

    void put(float u, float v, float z, float[] out, int off) {
        float ru = u * cr - v * sr;
        float rv = u * sr + v * cr;
        out[off] = ox + side * ru;
        out[off + 1] = oy - rv;
        out[off + 2] = oz + z + lift(phase, dih, ru);
    }

    /**
     * The wing-beat while gliding. The body lies flat, so "up" in the world is +z in model space: the wing
     * rotates up and down about the body's long axis, the tips lagging behind the shoulder. A slight upward
     * bias (the 0.25) keeps the downstroke from dragging the wings through the player.
     */
    static float lift(float phase, float dih, float d) {
        if (dih < 1e-4f) {
            return 0f;
        }
        // the first stretch from the shoulder does not beat, so the wing stays on the back
        d = Math.max(0f, Math.abs(d) - HINGE);
        float a = dih * (0.25f + 0.9f * (float) Math.sin(phase - 0.45f * d));
        return d * (float) Math.sin(a);
    }

    /** The layer's tilt: the lower pair is rotated down, easing off as the wing folds or glides. */
    static float rho(WingGeometry.Layer layer, float s, float glide) {
        return WingGeometry.rad(layer.angleDeg()) * (1f - 0.5f * glide) * Math.min(s, 1f);
    }
}
