package com.tempestwings;

/**
 * A bat / dragon wing with a real skeleton: upper arm, forearm, a thumb claw and 4-5 long finger
 * bones, with skin stretched between the fingers and down to the body. The skin edge between two
 * finger tips is scalloped (it sags towards the wrist), the skin billows in the middle, and the
 * fingers curl at their tips.
 *
 * <p>Opening: the arm swings up, the elbow straightens and the fingers fan out one by one. Folded,
 * the elbow is bent right back so the wing hangs down the back like a cloak.
 */
public final class MembraneWing implements WingModel {

    /** Skeleton parameters. Angles in degrees (droop in radians), lengths in blocks at scale 1. */
    public static final class Spec {
        final float l1, l2, a1, a2;
        final float[] ang, len, droop;
        final float bodyU, bodyV, scallop, billow, thumb, flap;
        final boolean claws, spikes;

        public Spec(float l1, float l2, float a1, float a2, float[] ang, float[] len, float[] droop,
                    float bodyU, float bodyV, float scallop, float billow, float thumb, float flap,
                    boolean claws, boolean spikes) {
            this.l1 = l1;
            this.l2 = l2;
            this.a1 = a1;
            this.a2 = a2;
            this.ang = ang;
            this.len = len;
            this.droop = droop;
            this.bodyU = bodyU;
            this.bodyV = bodyV;
            this.scallop = scallop;
            this.billow = billow;
            this.thumb = thumb;
            this.flap = flap;
            this.claws = claws;
            this.spikes = spikes;
        }
    }

    public static final Spec BAT = new Spec(0.60f, 0.80f, 78f, 34f,
            new float[]{40f, 8f, -22f, -52f}, new float[]{1.45f, 1.80f, 1.65f, 1.30f},
            new float[]{-0.15f, -0.20f, -0.18f, -0.10f}, 0.02f, -0.80f, 0.20f, 0.08f, 0.34f, 0.9f, true, true);
    public static final Spec DRAGON = new Spec(0.70f, 0.95f, 76f, 30f,
            new float[]{44f, 18f, -8f, -34f, -60f}, new float[]{1.40f, 1.95f, 2.05f, 1.80f, 1.40f},
            new float[]{-0.12f, -0.18f, -0.20f, -0.18f, -0.10f}, 0.02f, -0.82f, 0.14f, 0.10f, 0.42f, 0.7f,
            true, true);
    public static final Spec ENDER = new Spec(0.66f, 0.90f, 80f, 36f,
            new float[]{42f, 10f, -20f, -50f}, new float[]{1.50f, 2.10f, 2.00f, 1.50f},
            new float[]{-0.14f, -0.20f, -0.20f, -0.12f}, 0.02f, -0.80f, 0.24f, 0.09f, 0.30f, 0.8f, true, true);
    public static final Spec WITHER = new Spec(0.55f, 0.72f, 80f, 38f,
            new float[]{44f, 20f, -4f, -30f, -56f}, new float[]{1.20f, 1.50f, 1.55f, 1.40f, 1.10f},
            new float[]{-0.10f, -0.14f, -0.16f, -0.14f, -0.08f}, 0.02f, -0.78f, 0.18f, 0.07f, 0.24f, 1.0f,
            true, false);

    private static final int RING = 4;   // segments per finger = rows of skin
    private static final int COLS = 4;   // columns of skin per panel
    private static final float BONE_Z = 0.006f;

    private final Spec sp;
    private final int n;
    private final float reach;

    public MembraneWing(Spec spec) {
        this.sp = spec;
        this.n = spec.ang.length;
        float u = spec.l1 * (float) Math.cos(WingGeometry.rad(spec.a1))
                + spec.l2 * (float) Math.cos(WingGeometry.rad(spec.a2));
        float best = 0f;
        for (int i = 0; i < n; i++) {
            best = Math.max(best, u + spec.len[i] * (float) Math.cos(WingGeometry.rad(spec.ang[i])));
        }
        reach = best;
    }

    @Override
    public boolean hasBones() {
        return true;
    }

    @Override
    public float reach() {
        return reach;
    }

    // -------------------------------------------------------------------------------------------- per-frame

    private static final class Ctx {
        float s, g, open, over, size, amp, phase, billow, bone, dih;
        float a1, a2;
        float eu, ev, wu, wv, bu, bv;
        float[][] fu, fv;
        float[] fang;
        float[] bodyU = new float[RING + 1];
        float[] bodyV = new float[RING + 1];
        WingFrame fr;
    }

    private static float wave(Ctx c, float t) {
        return c.amp * (float) Math.sin(c.phase - 1.6f * t) * (0.35f + 0.9f * t);
    }

    private Ctx ctx(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate) {
        Ctx c = new Ctx();
        c.open = Math.max(0f, pose.open());
        c.s = WingGeometry.smooth(Math.min(c.open * 1.3f, 1f));
        c.over = Math.max(0f, c.open - 1f);
        c.g = WingGeometry.clamp01(pose.glide());
        c.size = scale * inflate * layer.scaleMul();
        c.amp = pose.amp() * sp.flap;
        c.dih = pose.dihedral();
        c.phase = pose.phase() + layer.phaseOffset();
        c.billow = sp.billow * c.size * (1f - 0.7f * c.g) * (0.3f + 0.7f * c.s);
        c.bone = (float) Math.sqrt(Math.max(0.2f, c.size));

        c.a1 = WingGeometry.lerp(WingGeometry.lerp(WingGeometry.rad(86f), WingGeometry.rad(sp.a1), c.s),
                WingGeometry.rad(18f), c.g) + wave(c, 0.3f) * 0.55f;
        c.a2 = WingGeometry.lerp(WingGeometry.lerp(WingGeometry.rad(-78f), WingGeometry.rad(sp.a2), c.s),
                WingGeometry.rad(2f), c.g) + wave(c, 0.7f) * 0.85f;
        float k = c.size * (0.35f + 0.65f * c.s + 0.4f * c.over);
        c.eu = (float) Math.cos(c.a1) * sp.l1 * k;
        c.ev = (float) Math.sin(c.a1) * sp.l1 * k;
        c.wu = c.eu + (float) Math.cos(c.a2) * sp.l2 * k;
        c.wv = c.ev + (float) Math.sin(c.a2) * sp.l2 * k;
        float bk = (0.35f + 0.65f * c.s) * c.size;
        c.bu = sp.bodyU * bk;
        c.bv = sp.bodyV * bk;

        c.fu = new float[n][RING + 1];
        c.fv = new float[n][RING + 1];
        c.fang = new float[n];
        float follow = wave(c, 0.9f) * 0.5f;
        for (int i = 0; i < n; i++) {
            float f = n == 1 ? 0f : i / (float) (n - 1);
            float si = WingGeometry.smooth(c.open * 1.7f - 0.25f - 0.7f * f);
            float angOpen = WingGeometry.rad(sp.ang[i]);
            float angFold = WingGeometry.rad(-84f - 3f * i);
            float angGlide = WingGeometry.rad(WingGeometry.lerp(-16f, -98f, f));
            float ang = WingGeometry.lerp(WingGeometry.lerp(angFold, angOpen, si), angGlide, c.g) + follow;
            c.fang[i] = ang;
            float len = sp.len[i] * c.size * (0.32f + 0.68f * si + 0.5f * c.over);
            float droop = sp.droop[i] * si * (1f - 0.7f * c.g);
            float x = c.wu;
            float y = c.wv;
            c.fu[i][0] = x;
            c.fv[i][0] = y;
            for (int r = 1; r <= RING; r++) {
                float tm = (r - 0.5f) / RING;
                float a = ang + droop * tm
                        + c.amp * 0.9f * (float) Math.sin(c.phase - 1.2f - 0.3f * i - 1.4f * tm) * (0.4f + 0.8f * tm);
                x += (float) Math.cos(a) * len / RING;
                y += (float) Math.sin(a) * len / RING;
                c.fu[i][r] = x;
                c.fv[i][r] = y;
            }
        }
        for (int r = 0; r <= RING; r++) {
            c.bodyU[r] = WingGeometry.lerp(c.wu, c.bu, r / (float) RING);
            c.bodyV[r] = WingGeometry.lerp(c.wv, c.bv, r / (float) RING);
        }
        c.fr = new WingFrame(pose, layer, side, WingFrame.rho(layer, c.s, c.g));
        return c;
    }

    private static void sample(float[] u, float[] v, float t, float[] out) {
        float f = WingGeometry.clamp01(t) * RING;
        int j = Math.min(RING - 1, (int) f);
        float k = f - j;
        out[0] = WingGeometry.lerp(u[j], u[j + 1], k);
        out[1] = WingGeometry.lerp(v[j], v[j + 1], k);
    }

    /** Point on the skin panel between two boundary polylines: cc across (0..1), tau from wrist to edge. */
    private void panelPoint(Ctx c, float[] pu, float[] pv, float[] qu, float[] qv, float sc, float cc, float tau,
                            float[] out) {
        float tmax = 1f - sc * (float) Math.sin(Math.PI * cc);
        float t = tau * tmax;
        float[] a = new float[2];
        float[] b = new float[2];
        sample(pu, pv, t, a);
        sample(qu, qv, t, b);
        out[0] = WingGeometry.lerp(a[0], b[0], cc);
        out[1] = WingGeometry.lerp(a[1], b[1], cc);
        float edge = (float) Math.sin(Math.PI * cc);
        out[2] = c.billow * edge * (float) Math.sin(Math.PI * Math.min(1f, t * 1.15f))
                + c.amp * c.size * 0.15f * (float) Math.sin(c.phase - 2.2f * t - 1.5f * cc) * t * edge
                + c.dih * c.size * 0.45f * (float) Math.sin(c.phase - 2.2f * t - 1.5f * cc - 0.8f) * t * t * edge;
    }

    /** Point on a triangular skin fan: apex to a straight edge. */
    private static void fanPoint(Ctx c, float au, float av, float e0u, float e0v, float e1u, float e1v,
                                 float cc, float tau, float[] out) {
        float eu = WingGeometry.lerp(e0u, e1u, cc);
        float ev = WingGeometry.lerp(e0v, e1v, cc);
        out[0] = au + tau * (eu - au);
        out[1] = av + tau * (ev - av);
        out[2] = 0.35f * c.billow * (float) Math.sin(Math.PI * cc) * (float) Math.sin(Math.PI * tau);
    }

    private interface Surf {
        void at(float cc, float tau, float[] out);
    }

    private static void grid(Ctx c, Surf surf, int side, WingGeometry.QuadSink sink, float[] p, float[] uv) {
        float[] a = new float[3];
        for (int i = 0; i < COLS; i++) {
            for (int j = 0; j < RING; j++) {
                float c0 = i / (float) COLS;
                float c1 = (i + 1) / (float) COLS;
                float t0 = j / (float) RING;
                float t1 = (j + 1) / (float) RING;
                float[][] cs = {{c0, t0}, {c1, t0}, {c1, t1}, {c0, t1}};
                for (int k = 0; k < 4; k++) {
                    surf.at(cs[k][0], cs[k][1], a);
                    c.fr.put(a[0], a[1], a[2], p, k * 3);
                    uv[k * 2] = cs[k][0];
                    uv[k * 2 + 1] = cs[k][1];
                }
                sink.quad(p, uv, side);
            }
        }
    }

    private void skin(Ctx c, int side, WingGeometry.QuadSink sink) {
        float[] p = new float[12];
        float[] uv = new float[8];
        // arm skin: (shoulder, elbow, wrist) and (shoulder, wrist, body)
        grid(c, (cc, tau, o) -> fanPoint(c, c.wu, c.wv, 0f, 0f, c.eu, c.ev, cc, tau, o), side, sink, p, uv);
        grid(c, (cc, tau, o) -> fanPoint(c, c.wu, c.wv, 0f, 0f, c.bu, c.bv, cc, tau, o), side, sink, p, uv);
        for (int i = 0; i < n; i++) {
            final float[] pu = c.fu[i];
            final float[] pv = c.fv[i];
            final boolean last = i == n - 1;
            final float[] qu = last ? c.bodyU : c.fu[i + 1];
            final float[] qv = last ? c.bodyV : c.fv[i + 1];
            final float sc = last ? sp.scallop * 0.6f : sp.scallop;
            grid(c, (cc, tau, o) -> panelPoint(c, pu, pv, qu, qv, sc, cc, tau, o), side, sink, p, uv);
        }
    }

    // ------------------------------------------------------------------------------------------------ bones

    /** A bone segment: a flat ribbon in the wing plane crossed with one standing in z, so it reads as round. */
    private void ribbon(Ctx c, float u0, float v0, float u1, float v1, float r0, float r1, float d0, float d1,
                        int side, WingGeometry.QuadSink sink, float[] p, float[] uv) {
        float dx = u1 - u0;
        float dy = v1 - v0;
        float inv = 1f / Math.max(1e-5f, (float) Math.sqrt(dx * dx + dy * dy));
        float nx = -dy * inv;
        float ny = dx * inv;
        uv[0] = d0; uv[1] = 0f;
        uv[2] = d0; uv[3] = 1f;
        uv[4] = d1; uv[5] = 1f;
        uv[6] = d1; uv[7] = 0f;
        c.fr.put(u0 - nx * r0, v0 - ny * r0, BONE_Z, p, 0);
        c.fr.put(u0 + nx * r0, v0 + ny * r0, BONE_Z, p, 3);
        c.fr.put(u1 + nx * r1, v1 + ny * r1, BONE_Z, p, 6);
        c.fr.put(u1 - nx * r1, v1 - ny * r1, BONE_Z, p, 9);
        sink.quad(p, uv, side);
        c.fr.put(u0, v0, BONE_Z - r0, p, 0);
        c.fr.put(u0, v0, BONE_Z + r0, p, 3);
        c.fr.put(u1, v1, BONE_Z + r1, p, 6);
        c.fr.put(u1, v1, BONE_Z - r1, p, 9);
        sink.quad(p, uv, side);
    }

    private void bones(Ctx c, int side, WingGeometry.QuadSink sink) {
        float[] p = new float[12];
        float[] uv = new float[8];
        float b = c.bone;
        ribbon(c, 0f, 0f, c.eu, c.ev, 0.075f * b, 0.062f * b, 0f, 1f, side, sink, p, uv);
        ribbon(c, c.eu, c.ev, c.wu, c.wv, 0.062f * b, 0.047f * b, 0f, 1f, side, sink, p, uv);
        for (int i = 0; i < n; i++) {
            for (int r = 0; r < RING; r++) {
                float r0 = (0.040f - 0.028f * r / RING) * b;
                float r1 = (0.040f - 0.028f * (r + 1) / RING) * b;
                ribbon(c, c.fu[i][r], c.fv[i][r], c.fu[i][r + 1], c.fv[i][r + 1], r0, r1,
                        r / (float) RING, (r + 1) / (float) RING, side, sink, p, uv);
            }
            if (sp.claws) {
                float du = c.fu[i][RING] - c.fu[i][RING - 1];
                float dv = c.fv[i][RING] - c.fv[i][RING - 1];
                float inv = 0.16f * c.size / Math.max(1e-5f, (float) Math.sqrt(du * du + dv * dv));
                ribbon(c, c.fu[i][RING], c.fv[i][RING], c.fu[i][RING] + du * inv, c.fv[i][RING] + dv * inv + 0.02f * c.size,
                        0.022f * b, 0f, 0f, 1f, side, sink, p, uv);
            }
        }
        if (sp.thumb > 0f) {
            float th = c.a2 + WingGeometry.rad(75f);
            float len = sp.thumb * c.size * (0.4f + 0.6f * c.s);
            float mu = c.wu + (float) Math.cos(th) * len * 0.55f;
            float mv = c.wv + (float) Math.sin(th) * len * 0.55f;
            float th2 = th - 0.55f;
            ribbon(c, c.wu, c.wv, mu, mv, 0.055f * b, 0.04f * b, 0f, 0.5f, side, sink, p, uv);
            ribbon(c, mu, mv, mu + (float) Math.cos(th2) * len * 0.45f, mv + (float) Math.sin(th2) * len * 0.45f,
                    0.04f * b, 0f, 0.5f, 1f, side, sink, p, uv);
        }
        if (sp.spikes) {
            float[] at = {0.30f, 0.55f, 0.80f};
            float[] ln = {0.15f, 0.20f, 0.15f};
            float th = c.a2 + WingGeometry.rad(80f);
            for (int k = 0; k < 3; k++) {
                float su = WingGeometry.lerp(c.eu, c.wu, at[k]);
                float sv = WingGeometry.lerp(c.ev, c.wv, at[k]);
                float l = ln[k] * c.size * (0.3f + 0.7f * c.s);
                ribbon(c, su, sv, su + (float) Math.cos(th) * l, sv + (float) Math.sin(th) * l,
                        0.030f * b, 0f, 0f, 1f, side, sink, p, uv);
            }
        }
    }

    @Override
    public void build(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate,
                      Part part, WingGeometry.QuadSink sink) {
        Ctx c = ctx(pose, layer, side, scale, inflate);
        if (part == Part.MAIN) {
            skin(c, side, sink);
        } else {
            bones(c, side, sink);
        }
    }

    @Override
    public void point(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float u, float r,
                      float[] out) {
        Ctx c = ctx(pose, layer, side, scale, 1f);
        float x = WingGeometry.clamp01(r) * n;
        int i = Math.min(n - 1, (int) x);
        float cc = x - i;
        boolean last = i == n - 1;
        float[] qu = last ? c.bodyU : c.fu[i + 1];
        float[] qv = last ? c.bodyV : c.fv[i + 1];
        float[] a = new float[3];
        panelPoint(c, c.fu[i], c.fv[i], qu, qv, last ? sp.scallop * 0.6f : sp.scallop, cc, 0.3f + 0.7f * WingGeometry.clamp01(u), a);
        c.fr.put(a[0], a[1], a[2], out, 0);
    }
}
