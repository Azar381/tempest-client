package com.tempestwings;

/**
 * Pure-math wing mesh builder (no Minecraft imports, so it can be unit-tested on its own).
 *
 * <p>Coordinates are the "model space" a {@code FeatureRenderer} draws in: 1 unit = 1 block,
 * origin at the shoulder line, +x/-x = the two sides, <b>+y points DOWN</b> and <b>+z points behind
 * the player</b> (the elytra is drawn at z = +0.125).
 *
 * <p>A wing is a grid of {@link #SEGMENTS} x {@link #ROWS} quads. The arm (leading edge) is a bent
 * chain of segments with an optional elbow; a travelling sine wave runs along it for the flap, and
 * the trailing edge flutters behind it. The wing lies in the x/y plane: when the player stands it is
 * a vertical "V"; when the body pitches forward to glide, that same plane becomes horizontal.
 */
public final class WingGeometry {
    private WingGeometry() {}

    /** Snapshot of the animation that the mesh needs. Angles are radians. */
    /**
     * {@code emerge} < 1 sinks the wing root into the back. {@code dihedral} (radians) is the strength of
     * the up-and-down wing-beat used while gliding: the whole wing rotates about the body's long axis.
     */
    public record Pose(float open, float glide, float phase, float amp, float emerge, float dihedral) {
        public Pose(float open, float glide, float phase, float amp, float emerge) {
            this(open, glide, phase, amp, emerge, 0f);
        }

        public Pose(float open, float glide, float phase, float amp) {
            this(open, glide, phase, amp, 1f, 0f);
        }
    }

    /**
     * The silhouette of a wing style.
     *
     * @param span      length of the arm in blocks
     * @param chord     depth of the wing (leading to trailing edge) in blocks
     * @param standDeg  arm angle above horizontal while standing (86 = straight up)
     * @param curlDeg   how much the arm curls towards its tip while standing (negative = outwards)
     * @param elbowAt   where along the arm (0..1) the elbow sits
     * @param elbowDeg  how far the arm bends at the elbow (negative = the forearm sweeps outwards)
     * @param sweepZ    how far the trailing edge sits behind the leading edge (blocks)
     * @param flapMul   multiplier for the flap amplitude
     */
    public record Shape(float span, float chord, float standDeg, float curlDeg,
                        float elbowAt, float elbowDeg, float sweepZ, float flapMul) {}

    /** One pair of wings. A style can have a main pair and a smaller, lower pair. */
    public record Layer(float scaleMul, float angleDeg, float rootDy, float rootDz, float phaseOffset) {
        public static final Layer MAIN = new Layer(1f, 0f, 0f, 0f, 0f);

        public static Layer lower(float scale) {
            return new Layer(scale, -46f, 0.32f, -0.03f, 1.3f);
        }
    }

    public static final Shape FEATHER = new Shape(2.00f, 1.10f, 58f, -26f, 0.50f, 0f, 0.10f, 1.0f);
    public static final Shape LONG_FEATHER = new Shape(2.25f, 1.15f, 60f, -24f, 0.50f, 0f, 0.10f, 1.0f);
    public static final Shape BAT = new Shape(2.30f, 1.45f, 74f, -8f, 0.34f, -50f, 0.12f, 0.9f);
    public static final Shape DRAGON = new Shape(2.55f, 1.55f, 70f, -6f, 0.38f, -44f, 0.14f, 0.7f);
    public static final Shape INSECT = new Shape(1.70f, 1.20f, 62f, -18f, 0.50f, 0f, 0.05f, 1.7f);

    /** Receives one quad at a time: 4 vertices (A,B,C,D) of xyz, and 4 of uv. */
    public interface QuadSink {
        /** @param side +1 for one wing, -1 for the mirrored one (winding order flips with it). */
        void quad(float[] p, float[] uv, int side);
    }

    public static final int SEGMENTS = 16;
    public static final int ROWS = 3;
    public static final float ROOT_X = 0.10f;
    public static final float ROOT_Y = 0.12f;
    public static final float ROOT_Z = 0.17f;

    /** The bent arm plus the chord direction at each node. */
    private static final class Spine {
        final float[] px = new float[SEGMENTS + 1];
        final float[] py = new float[SEGMENTS + 1];
        final float[] pz = new float[SEGMENTS + 1];
        final float[] ex = new float[SEGMENTS + 1];
        final float[] ey = new float[SEGMENTS + 1];
        float sweepZ;
        float flutter;
        float phase;

        void vertex(int j, float r, float[] out, int off) {
            float u = j / (float) SEGMENTS;
            out[off] = px[j] + ex[j] * r;
            out[off + 1] = py[j] + ey[j] * r;
            out[off + 2] = pz[j] + sweepZ * r
                    + flutter * r * r * (float) Math.sin(phase - 1.6f * u - 2.2f * r);
        }
    }

    private static Spine spine(Pose pose, Shape shape, Layer layer, int side, float scale, float inflate) {
        float open = Math.max(0f, pose.open());
        // ease 0..1, but let a spring overshoot (open > 1) stretch the wing a little further
        float s = smooth(Math.min(open, 1f)) + Math.max(0f, open - 1f);
        float g = clamp01(pose.glide());
        float size = scale * inflate * layer.scaleMul();

        float segLen = shape.span() * size * (0.10f + 0.90f * s) / SEGMENTS;
        float chord = shape.chord() * size * (0.30f + 0.70f * s);

        // angle of the arm above the horizontal: 86 deg = folded spike, standDeg = V, 6 deg = flat glide
        float theta0 = lerp(rad(86f), rad(shape.standDeg()), s);
        theta0 = lerp(theta0, rad(6f), g);
        theta0 += rad(layer.angleDeg()) * (1f - 0.5f * g) * Math.min(s, 1f);
        float curl = lerp(rad(18f), rad(shape.curlDeg()), s);
        curl = lerp(curl, rad(-14f), g);
        float elbow = rad(shape.elbowDeg()) * Math.min(s, 1f) * (1f - 0.65f * g);
        float sweep = 0.30f * g * size; // rake the wing back towards the feet when gliding
        float amp = pose.amp() * shape.flapMul();
        float phase = pose.phase() + layer.phaseOffset();

        Spine sp = new Spine();
        sp.sweepZ = shape.sweepZ() * size;
        sp.flutter = 0.9f * amp * chord * (1f - 0.6f * g);
        sp.phase = phase;

        float x = side * ROOT_X;
        float y = ROOT_Y + layer.rootDy();
        for (int j = 0; j <= SEGMENTS; j++) {
            float u = j / (float) SEGMENTS;
            float wave = amp * (float) Math.sin(phase - 1.6f * u) * (0.35f + 0.90f * u);
            float elbowStep = smooth((u - (shape.elbowAt() - 0.11f)) / 0.22f);
            float th = theta0 + curl * (float) Math.pow(u, 1.4) + elbow * elbowStep + wave;
            sp.px[j] = x;
            sp.py[j] = y + sweep * u;
            sp.pz[j] = lerp(-0.06f, ROOT_Z, clamp01(pose.emerge())) + layer.rootDz() + 0.08f * u
                    + 0.05f * u * (float) Math.sin(phase - 1.6f * u + 1.0f) * (1f - g);
            sp.ex[j] = side * (float) Math.sin(th) * chord;
            sp.ey[j] = (float) Math.cos(th) * chord;
            x += side * (float) Math.cos(th) * segLen;
            y -= (float) Math.sin(th) * segLen;
        }
        return sp;
    }

    /** Emits every quad of one wing (one side) of one layer. */
    public static void build(Pose pose, Shape shape, Layer layer, int side, float scale, float inflate, QuadSink sink) {
        Spine sp = spine(pose, shape, layer, side, scale, inflate);
        float[] p = new float[12];
        float[] uv = new float[8];
        for (int j = 0; j < SEGMENTS; j++) {
            float u0 = j / (float) SEGMENTS;
            float u1 = (j + 1) / (float) SEGMENTS;
            for (int i = 0; i < ROWS; i++) {
                float r0 = i / (float) ROWS;
                float r1 = (i + 1) / (float) ROWS;
                // A: leading edge, near root   B: trailing edge, near root
                // C: trailing edge, near tip   D: leading edge, near tip
                sp.vertex(j, r0, p, 0);
                sp.vertex(j, r1, p, 3);
                sp.vertex(j + 1, r1, p, 6);
                sp.vertex(j + 1, r0, p, 9);
                uv[0] = u0; uv[1] = r0;
                uv[2] = u0; uv[3] = r1;
                uv[4] = u1; uv[5] = r1;
                uv[6] = u1; uv[7] = r0;
                sink.quad(p, uv, side);
            }
        }
    }

    /**
     * A point on the wing in model space: u = 0..1 from root to tip, r = 0..1 from leading to trailing
     * edge. Used to spawn particles on the wing. Writes x, y, z into out[0..2].
     */
    public static void point(Pose pose, Shape shape, Layer layer, int side, float scale, float u, float r, float[] out) {
        Spine sp = spine(pose, shape, layer, side, scale, 1f);
        float f = clamp01(u) * SEGMENTS;
        int j = Math.min((int) f, SEGMENTS - 1);
        float t = f - j;
        float[] a = new float[3];
        float[] b = new float[3];
        sp.vertex(j, r, a, 0);
        sp.vertex(j + 1, r, b, 0);
        for (int k = 0; k < 3; k++) {
            out[k] = lerp(a[k], b[k], t);
        }
    }

    static float smooth(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
    }

    static float clamp01(float t) {
        return t < 0f ? 0f : Math.min(t, 1f);
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }
}
