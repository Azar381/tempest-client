package com.tempestwings;

import java.util.ArrayList;
import java.util.List;

/**
 * A wing made of individual feathers on a three-bone arm (shoulder - elbow - wrist - hand).
 *
 * <p>Long primaries fan out from the hand, secondaries hang from the forearm and three rows of
 * shorter coverts overlap their roots. When the wing opens, the feathers fan out one after another
 * from the shoulder to the tip; in a flap they lag behind the arm and curl.
 *
 * <p>Design space: u = outwards, v = up (see {@link WingFrame}). Angles are measured from the
 * outward horizontal, counter-clockwise (so -90 deg points straight down).
 */
public final class FeatherWing implements WingModel {

    /** Silhouette parameters. Angles in degrees, lengths in blocks at scale 1. */
    public static final class Spec {
        final float arm, a1, a2, a3, l1, l2, flap;
        final int prim, sec;
        final int[] cov;
        final float primLen, secLen, width, outer, inner, bend, cup;

        public Spec(float arm, float a1, float a2, float a3, float l1, float l2, int prim, int sec, int[] cov,
                    float primLen, float secLen, float width, float outer, float inner, float bend, float cup,
                    float flap) {
            this.arm = arm;
            this.a1 = a1;
            this.a2 = a2;
            this.a3 = a3;
            this.l1 = l1;
            this.l2 = l2;
            this.prim = prim;
            this.sec = sec;
            this.cov = cov;
            this.primLen = primLen;
            this.secLen = secLen;
            this.width = width;
            this.outer = outer;
            this.inner = inner;
            this.bend = bend;
            this.cup = cup;
            this.flap = flap;
        }
    }

    public static final Spec CLASSIC = new Spec(1.75f, 74f, 52f, 26f, 0.36f, 0.40f, 11, 9, new int[]{13, 9, 6},
            1.95f, 1.30f, 0.30f, 24f, -96f, 0.30f, 0.10f, 1.0f);
    public static final Spec SWEPT = new Spec(1.80f, 74f, 46f, 18f, 0.36f, 0.40f, 9, 8, new int[]{11, 8, 5},
            2.15f, 1.30f, 0.25f, 14f, -100f, 0.22f, 0.08f, 1.0f);
    public static final Spec ANGEL = new Spec(1.90f, 76f, 58f, 30f, 0.36f, 0.40f, 12, 10, new int[]{14, 10, 7},
            2.20f, 1.50f, 0.27f, 28f, -96f, 0.22f, 0.10f, 0.9f);
    public static final Spec PHOENIX = new Spec(1.85f, 72f, 48f, 20f, 0.36f, 0.40f, 11, 9, new int[]{13, 9, 6},
            2.35f, 1.45f, 0.28f, 18f, -98f, 0.40f, 0.12f, 1.1f);
    public static final Spec FLAME = new Spec(1.75f, 72f, 50f, 24f, 0.36f, 0.40f, 11, 9, new int[]{13, 9, 6},
            2.00f, 1.30f, 0.30f, 22f, -98f, 0.34f, 0.10f, 1.0f);

    private static final float PRIM_T0 = 0.60f;
    private static final float SEC_T0 = 0.16f;
    private static final float[] COV_FRAC = {0.62f, 0.46f, 0.32f};

    private static final class Feather {
        final float t;       // where on the arm it grows (0 = shoulder, 1 = hand tip)
        final float angOpen; // radians
        final float angGlide;
        final float angFold;
        final float len;
        final float bend;
        final float z;
        final float wr;      // ribbon width / length
        final boolean wing;  // a primary or secondary (used to pick particle spots)

        Feather(float t, float angOpen, float angGlide, float len, float bend, float z, float wr, boolean wing) {
            this.t = t;
            this.angOpen = WingGeometry.rad(angOpen);
            this.angGlide = WingGeometry.rad(angGlide);
            this.angFold = WingGeometry.rad(-92f);
            this.len = len;
            this.bend = bend;
            this.z = z;
            this.wr = wr;
            this.wing = wing;
        }
    }

    private final Spec sp;
    private final Feather[] feathers;
    private final int[] wingIdx;
    private final float reach;

    public FeatherWing(Spec spec) {
        this.sp = spec;
        List<Feather> list = new ArrayList<>();
        int z = 0;
        for (int i = 0; i < sp.prim; i++) {
            float f = i / (float) (sp.prim - 1);
            list.add(new Feather(WingGeometry.lerp(PRIM_T0, 1f, f), primAng(f), primGlide(f), primLen(f),
                    -sp.bend * (0.25f + 0.75f * f), z++ * 0.0012f, sp.width, true));
        }
        for (int j = 0; j < sp.sec; j++) {
            float f = j / (float) (sp.sec - 1);
            list.add(new Feather(WingGeometry.lerp(SEC_T0, PRIM_T0, f), secAng(f), -93f, secLen(f),
                    -0.06f, z++ * 0.0012f, sp.width * 1.05f, true));
        }
        for (int r = 0; r < sp.cov.length; r++) {
            int n = sp.cov[r];
            for (int k = 0; k < n; k++) {
                float f = k / (float) (n - 1);
                // from the very shoulder: no bare gap between the back and the first feather
                float t = WingGeometry.lerp(0.01f, 0.98f, f);
                float ang;
                float under;
                float glide;
                if (t >= PRIM_T0) {
                    float pf = (t - PRIM_T0) / (1f - PRIM_T0);
                    ang = primAng(pf);
                    glide = primGlide(pf);
                    under = primLen(pf);
                } else {
                    float sf = WingGeometry.clamp01((t - SEC_T0) / (PRIM_T0 - SEC_T0));
                    ang = secAng(sf);
                    glide = -93f;
                    under = secLen(sf);
                }
                list.add(new Feather(t, ang, glide, under * COV_FRAC[Math.min(r, 2)], -0.10f,
                        z++ * 0.0012f, sp.width * 1.15f, false));
            }
        }
        feathers = list.toArray(new Feather[0]);
        int count = 0;
        for (Feather f : feathers) {
            if (f.wing) {
                count++;
            }
        }
        wingIdx = new int[count];
        int w = 0;
        for (int i = 0; i < feathers.length; i++) {
            if (feathers[i].wing) {
                wingIdx[w++] = i;
            }
        }
        // sort the particle candidates by where they grow, so u = 0..1 walks from the shoulder outwards
        for (int a = 1; a < wingIdx.length; a++) {
            int key = wingIdx[a];
            int b = a - 1;
            while (b >= 0 && feathers[wingIdx[b]].t > feathers[key].t) {
                wingIdx[b + 1] = wingIdx[b];
                b--;
            }
            wingIdx[b + 1] = key;
        }
        reach = sp.arm * 0.85f + sp.primLen * 0.9f;
    }

    private float primAng(float f) {
        return WingGeometry.lerp(sp.inner, sp.outer, (float) Math.pow(f, 0.85));
    }

    private static float primGlide(float f) {
        return WingGeometry.lerp(-98f, -72f, f);
    }

    private float primLen(float f) {
        float l = sp.primLen * (0.60f + 0.40f * (float) Math.sin(Math.PI / 2 * Math.min(1f, f * 1.2f + 0.05f)));
        return f > 0.99f ? l * 0.9f : l;
    }

    private static float secAng(float f) {
        return WingGeometry.lerp(-100f, -84f, f);
    }

    private float secLen(float f) {
        return sp.secLen * (0.50f + 0.50f * f);
    }

    @Override
    public float reach() {
        return reach;
    }

    // -------------------------------------------------------------------------------------------- per-frame

    private static final class Ctx {
        float s, g, open, over, size, amp, phase, rake, armLen, dih;
        final float[] nu = new float[4];
        final float[] nv = new float[4];
        final float[] ang = new float[3];
        float c1, c2;
        WingFrame fr;
    }

    private Ctx ctx(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate) {
        Ctx c = new Ctx();
        c.open = Math.max(0f, pose.open());
        c.s = WingGeometry.smooth(Math.min(c.open, 1f));
        c.over = Math.max(0f, c.open - 1f);
        c.g = WingGeometry.clamp01(pose.glide());
        c.size = scale * inflate * layer.scaleMul();
        c.amp = pose.amp() * sp.flap;
        c.dih = pose.dihedral();
        c.phase = pose.phase() + layer.phaseOffset();
        c.rake = 0.30f * c.g * c.size;
        c.armLen = sp.arm * c.size * (0.30f + 0.70f * c.s + 0.45f * c.over);
        c.c1 = sp.l1;
        c.c2 = sp.l1 + sp.l2;
        float[] stand = {sp.a1, sp.a2, sp.a3};
        float[] fold = {86f, 80f, 60f};
        float[] glide = {22f, 8f, -6f};
        float[] tm = {c.c1 * 0.5f, (c.c1 + c.c2) * 0.5f, (c.c2 + 1f) * 0.5f};
        float[] frac = {sp.l1, sp.l2, 1f - sp.l1 - sp.l2};
        float u = 0f;
        float v = 0f;
        c.nu[0] = 0f;
        c.nv[0] = 0f;
        for (int j = 0; j < 3; j++) {
            float a = WingGeometry.lerp(WingGeometry.lerp(fold[j], stand[j], c.s), glide[j], c.g);
            c.ang[j] = WingGeometry.rad(a) + wave(c, tm[j]);
            u += (float) Math.cos(c.ang[j]) * c.armLen * frac[j];
            v += (float) Math.sin(c.ang[j]) * c.armLen * frac[j];
            c.nu[j + 1] = u;
            c.nv[j + 1] = v;
        }
        c.fr = new WingFrame(pose, layer, side, WingFrame.rho(layer, c.s, c.g));
        return c;
    }

    private static float wave(Ctx c, float t) {
        return c.amp * (float) Math.sin(c.phase - 1.6f * t) * (0.35f + 0.9f * t);
    }

    /** Position on the arm for t = 0..1 (shoulder to hand), including the glide rake. Writes u, v. */
    private void armPoint(Ctx c, float t, float[] out) {
        int j;
        float local;
        if (t < c.c1) {
            j = 0;
            local = t / c.c1;
        } else if (t < c.c2) {
            j = 1;
            local = (t - c.c1) / (c.c2 - c.c1);
        } else {
            j = 2;
            local = (t - c.c2) / (1f - c.c2);
        }
        out[0] = WingGeometry.lerp(c.nu[j], c.nu[j + 1], local);
        out[1] = WingGeometry.lerp(c.nv[j], c.nv[j + 1], local) - c.rake * t;
    }

    /** Fills nodes with 4 points (u, v, z) from the feather's root to its tip. */
    private void featherNodes(Ctx c, Feather f, float[] out) {
        float s = WingGeometry.smooth(c.open * 1.6f - 0.6f * f.t);
        float len = f.len * c.size * (0.28f + 0.72f * s + 0.55f * c.over);
        float[] ap = new float[2];
        armPoint(c, f.t, ap);
        float ang = WingGeometry.lerp(WingGeometry.lerp(f.angFold, f.angOpen, s), f.angGlide, c.g) + wave(c, f.t);
        float bend = f.bend * s * (1f - 0.5f * c.g);
        float lag = c.amp * 0.45f;
        float cup = sp.cup * len * (1f - 0.7f * c.g);
        float x = ap[0];
        float y = ap[1];
        out[0] = x;
        out[1] = y;
        out[2] = f.z;
        for (int j = 0; j < 3; j++) {
            float tm = (j + 0.5f) / 3f;
            float a = ang + bend * tm + lag * (float) Math.sin(c.phase - 1.3f * f.t - 1.5f * tm) * tm;
            x += (float) Math.cos(a) * len / 3f;
            y += (float) Math.sin(a) * len / 3f;
            float tau = (j + 1) / 3f;
            out[(j + 1) * 3] = x;
            out[(j + 1) * 3 + 1] = y;
            out[(j + 1) * 3 + 2] = f.z + cup * tau * tau * (0.7f + 0.3f * (float) Math.sin(c.phase - 1.3f * f.t - tau))
                    + c.dih * len * 0.30f * tau * tau * (float) Math.sin(c.phase - 1.3f * f.t - 1.5f * tau - 0.7f);
        }
    }

    @Override
    public void build(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float inflate,
                      Part part, WingGeometry.QuadSink sink) {
        if (part != Part.MAIN) {
            return;
        }
        Ctx c = ctx(pose, layer, side, scale, inflate);
        float[] n = new float[12];
        float[] p = new float[12];
        float[] uv = new float[8];
        float[] l = new float[8];
        float[] r = new float[8];
        for (Feather f : feathers) {
            featherNodes(c, f, n);
            float s = WingGeometry.smooth(c.open * 1.6f - 0.6f * f.t);
            float len = f.len * c.size * (0.28f + 0.72f * s + 0.55f * c.over);
            float hw = 0.5f * f.wr * len;
            // left/right edge of the ribbon at every node (2D normal of the local direction)
            for (int j = 0; j < 4; j++) {
                int a = Math.max(0, j - 1);
                int b = Math.min(3, j + 1);
                float tx = n[b * 3] - n[a * 3];
                float ty = n[b * 3 + 1] - n[a * 3 + 1];
                float inv = 1f / Math.max(1e-5f, (float) Math.sqrt(tx * tx + ty * ty));
                float nx = -ty * inv;
                float ny = tx * inv;
                l[j * 2] = n[j * 3] - nx * hw;
                l[j * 2 + 1] = n[j * 3 + 1] - ny * hw;
                r[j * 2] = n[j * 3] + nx * hw;
                r[j * 2 + 1] = n[j * 3 + 1] + ny * hw;
            }
            for (int j = 0; j < 3; j++) {
                c.fr.put(l[j * 2], l[j * 2 + 1], n[j * 3 + 2], p, 0);
                c.fr.put(r[j * 2], r[j * 2 + 1], n[j * 3 + 2], p, 3);
                c.fr.put(r[(j + 1) * 2], r[(j + 1) * 2 + 1], n[(j + 1) * 3 + 2], p, 6);
                c.fr.put(l[(j + 1) * 2], l[(j + 1) * 2 + 1], n[(j + 1) * 3 + 2], p, 9);
                float v0 = j / 3f;
                float v1 = (j + 1) / 3f;
                uv[0] = 0f; uv[1] = v0;
                uv[2] = 1f; uv[3] = v0;
                uv[4] = 1f; uv[5] = v1;
                uv[6] = 0f; uv[7] = v1;
                sink.quad(p, uv, side);
            }
        }
    }

    @Override
    public void point(WingGeometry.Pose pose, WingGeometry.Layer layer, int side, float scale, float u, float rr,
                      float[] out) {
        Ctx c = ctx(pose, layer, side, scale, 1f);
        Feather f = feathers[wingIdx[Math.min(wingIdx.length - 1, (int) (WingGeometry.clamp01(u) * wingIdx.length))]];
        float[] n = new float[12];
        featherNodes(c, f, n);
        float fpos = WingGeometry.clamp01(rr) * 3f;
        int j = Math.min(2, (int) fpos);
        float t = fpos - j;
        float pu = WingGeometry.lerp(n[j * 3], n[(j + 1) * 3], t);
        float pv = WingGeometry.lerp(n[j * 3 + 1], n[(j + 1) * 3 + 1], t);
        float pz = WingGeometry.lerp(n[j * 3 + 2], n[(j + 1) * 3 + 2], t);
        c.fr.put(pu, pv, pz, out, 0);
    }
}
