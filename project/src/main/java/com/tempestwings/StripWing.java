package com.tempestwings;

/** The original flat strip-style wing (used for the insect-like Fairy wings). */
public final class StripWing implements WingModel {
    private final WingGeometry.Shape shape;

    public StripWing(WingGeometry.Shape shape) {
        this.shape = shape;
    }

    @Override
    public float reach() {
        return shape.span() * 0.9f;
    }

    @Override
    public void build(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate,
                      Part part, WingGeometry.QuadSink sink) {
        if (part != Part.MAIN) {
            return;
        }
        float dih = pose.dihedral();
        if (dih < 1e-4f) {
            WingGeometry.build(pose, shape, layer, side, scale, inflate, sink);
            return;
        }
        float ph = pose.phase() + layer.phaseOffset();
        WingGeometry.build(pose, shape, layer, side, scale, inflate, (p, uv, sd) -> {
            for (int i = 0; i < 4; i++) {
                p[i * 3 + 2] += WingFrame.lift(ph, dih, Math.abs(p[i * 3]) - WingGeometry.ROOT_X);
            }
            sink.quad(p, uv, sd);
        });
    }

    @Override
    public void point(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float u, float r,
                      float[] out) {
        WingGeometry.point(pose, shape, layer, side, scale, u, r, out);
        out[2] += WingFrame.lift(pose.phase() + layer.phaseOffset(), pose.dihedral(),
                Math.abs(out[0]) - WingGeometry.ROOT_X);
    }
}
