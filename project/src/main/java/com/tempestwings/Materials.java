package com.tempestwings;

/**
 * The menu materials, computed pixel by pixel into a small buffer that is stretched over the screen or the panel.
 * No Minecraft classes, so tools/SelfCheck can render every one of them.
 */
public final class Materials {
    private Materials() {}

    public static final String[] NAMES = {"Off", "Aurora", "Classic Mist", "Deep Mist", "Fog", "Glass", "Granite",
            "Liquid metal", "Portoro", "Starfield", "Water", "Fluid"};

    /** Everything that changes how a material looks. Amounts are 0..1; scale is the pattern size, 0.5..3. */
    public record Params(int rgb, float intensity, float scale, float distortion, float grain, float depth,
                         float specular, float chromatic, float glitch, float pixelate, float rainbow, float wave) {
        public static Params plain(int rgb) {
            return new Params(rgb, 0.7f, 1f, 0.4f, 0.1f, 0.4f, 0.4f, 0f, 0f, 0f, 0f, 0f);
        }
    }

    /** Whether the picture changes over time (granite is stone: it only moves when an effect moves it). */
    public static boolean moves(int material, Params p) {
        return material > 0 && (material != 6 || p.glitch() > 0f || p.rainbow() > 0f || p.wave() > 0f);
    }

    /**
     * Fills {@code out} (w * h opaque ARGB) with a material at time {@code t} seconds; {@code scratch} is a second
     * buffer of the same size that the effects write through, so a redraw allocates nothing.
     */
    public static void render(int[] out, int[] scratch, int w, int h, int material, float t, float effectTime,
            Params p) {
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / h;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / h; // same unit both ways, so patterns are not stretched
                out[y * w + x] = pixel(material, u, v, x, y, t, p);
            }
        }
        effects(out, scratch, w, h, effectTime, p);
    }

    private static int pixel(int material, float u, float v, int x, int y, float t, Params p) {
        float s = p.scale() <= 0f ? 1f : 1f / p.scale();
        float a = u * s;
        float b = v * s;
        if (p.distortion() > 0f && material != 6 && material != 9) {
            float wx = fbm(a * 2.1f + 7f, b * 2.1f + t * 0.05f) - 0.5f;
            float wy = fbm(a * 2.1f - t * 0.04f, b * 2.1f + 3f) - 0.5f;
            a += wx * p.distortion() * 0.8f;
            b += wy * p.distortion() * 0.8f;
        }
        int main = p.rgb() & 0xFFFFFF;
        int second = hue(main, 45f);
        float k = p.intensity();
        float spec = 0f;
        int rgb;
        switch (material) {
            case 1 -> { // aurora: hanging curtains of light over a night sky
                rgb = mix(0x04060E, 0x0B1220, v);
                for (int i = 0; i < 3; i++) {
                    float mid = 0.3f + 0.13f * i + 0.14f * (fbm(a * 1.6f + i * 4f + t * 0.07f, t * 0.05f + i) - 0.5f) * 2f;
                    float d = v - mid;
                    float band = (float) Math.exp(d < 0f ? d * 6f : -d * 22f);
                    float fold = 0.55f + 0.45f * fbm(a * 9f + i * 9f, t * 0.12f);
                    rgb = add(rgb, i == 1 ? second : main, band * fold * k);
                }
                spec = Math.max(0f, fbm(a * 14f, b * 3f + t * 0.1f) - 0.6f) * (1f - v);
            }
            case 2 -> { // classic mist
                float n = fbm(a * 2.4f + t * 0.06f, b * 2.4f);
                rgb = mix(0x101218, mix(0x8A92A6, main, 0.35f), smooth(n) * k);
                spec = Math.max(0f, n - 0.65f);
            }
            case 3 -> { // deep mist: two layers drifting at different speeds
                float far = fbm(a * 1.7f - t * 0.03f, b * 1.7f + 5f);
                float near = fbm(a * 3.6f + t * 0.09f, b * 3.6f);
                rgb = mix(0x04050A, mix(main, 0x202634, 0.55f), smooth(far) * k);
                rgb = mix(rgb, mix(main, 0xC8D0E0, 0.5f), smooth(near * 1.25f - 0.35f) * k * 0.55f);
                spec = Math.max(0f, near - 0.68f);
            }
            case 4 -> { // fog: thickest along the ground
                float n = fbm(a * 1.3f + t * 0.04f, b * 2.2f + t * 0.01f);
                float thick = smooth((v - 0.15f) * 1.2f) * (0.55f + 0.45f * n);
                rgb = mix(0x171A20, mix(0xAAB0BC, main, 0.25f), thick * k);
                spec = Math.max(0f, n - 0.7f) * v;
            }
            case 5 -> { // glass: a tinted pane with slanting reflections
                rgb = mix(mix(0x0C0F16, main, 0.30f * k), mix(0x1A1F2B, second, 0.24f * k), (a * 0.5f + b) % 1f);
                float streak = (float) Math.pow(Math.max(0.0, Math.sin((a + b * 0.8f) * 5.0f + t * 0.35f)), 14.0);
                spec = streak * (0.3f + 0.7f * fbm(a * 3f, b * 3f));
                rgb = add(rgb, 0xFFFFFF, Math.max(0f, 0.12f - v) * p.specular() * 2f);
            }
            case 6 -> { // granite: speckled stone
                float n = fbm(a * 9f, b * 9f);
                float fleck = hash((int) (a * 120f), (int) (b * 120f));
                rgb = mix(0x17161A, mix(0x6E6A70, main, 0.30f), smooth(n) * (0.4f + 0.6f * k));
                if (fleck > 0.86f) {
                    rgb = mix(rgb, 0xD8D4DC, (fleck - 0.86f) * 4f * k);
                } else if (fleck < 0.12f) {
                    rgb = mix(rgb, 0x050506, k);
                }
                spec = fleck > 0.985f ? 0.8f : 0f;
            }
            case 7 -> { // liquid metal: a warped surface reflecting a striped room
                float warp = fbm(a * 2.2f + t * 0.08f, b * 2.2f - t * 0.06f);
                float wave = 0.5f + 0.5f * (float) Math.sin(warp * 16f + a * 2f + t * 0.3f);
                rgb = mix(0x08090C, mix(0x8F97A8, main, 0.45f), wave * wave * (0.35f + 0.65f * k));
                spec = (float) Math.pow(wave, 12.0);
            }
            case 8 -> { // portoro: black marble with veins
                float n = fbm(a * 3f + t * 0.01f, b * 3f);
                float vein = 1f - Math.abs((float) Math.sin((a * 1.6f + b * 0.9f) * 3.2f + n * 7f));
                float thin = 1f - Math.abs((float) Math.sin((a * 0.7f - b * 2.1f) * 4.1f + n * 11f));
                float gold = (float) Math.pow(vein, 9.0) + 0.6f * (float) Math.pow(thin, 24.0);
                rgb = mix(0x060507, 0x171318, n);
                rgb = mix(rgb, main, Math.min(1f, gold * (0.4f + k)));
                spec = gold * 0.5f;
            }
            case 9 -> { // starfield: three depths of stars
                rgb = mix(0x02030A, mix(0x0A0E22, main, 0.18f), fbm(a * 2f, b * 2f));
                for (int layer = 1; layer <= 3; layer++) {
                    float gx = a * 14f * layer + t * 0.12f * layer;
                    float gy = b * 14f * layer;
                    int cx = (int) Math.floor(gx);
                    int cy = (int) Math.floor(gy);
                    float r = hash(cx + layer * 101, cy);
                    if (r > 0.9f) {
                        float dx = gx - cx - 0.2f - 0.6f * hash(cx, cy + 7);
                        float dy = gy - cy - 0.2f - 0.6f * hash(cx + 13, cy);
                        float glow = Math.max(0f, 1f - (float) Math.sqrt(dx * dx + dy * dy) * (7f - layer));
                        float twinkle = 0.65f + 0.35f * (float) Math.sin(t * 2f + r * 90f);
                        rgb = add(rgb, mix(0xFFFFFF, main, hash(cy, cx) * 0.6f), glow * twinkle * (0.4f + k));
                    }
                }
            }
            case 10 -> { // water: caustic net on a deep colour
                float c = 0f;
                c += Math.abs(fbm(a * 4f + t * 0.14f, b * 4f) - 0.5f);
                c += Math.abs(fbm(a * 4f - t * 0.11f, b * 4f + 9f) - 0.5f);
                float net = (float) Math.pow(Math.max(0f, 1f - c * 2.6f), 3.0);
                rgb = mix(mix(0x041520, main, 0.30f), 0x02070D, v * 0.7f);
                rgb = add(rgb, mix(0x9FE8FF, main, 0.3f), net * k);
                spec = net * net;
            }
            case 11 -> { // fluid: two colours folding into each other
                float q = fbm(a * 2f + t * 0.05f, b * 2f);
                float r = fbm(a * 2f + q * 3f, b * 2f + q * 3f - t * 0.07f);
                rgb = mix(0x07070C, main, smooth(r * 1.6f - 0.3f) * k);
                rgb = mix(rgb, second, smooth(q * 1.8f - 0.6f) * k);
                spec = Math.max(0f, r - 0.62f) * 2f;
            }
            default -> rgb = 0x0B0B0F;
        }
        if (spec > 0f && p.specular() > 0f) {
            rgb = add(rgb, 0xFFFFFF, Math.min(1f, spec) * p.specular());
        }
        if (p.depth() > 0f) { // darker toward the corners
            float cx = u * 0.5625f - 0.5f;
            float cy = v - 0.5f;
            rgb = mix(rgb, 0x000000, Math.min(1f, (cx * cx + cy * cy) * 1.8f) * p.depth());
        }
        if (p.grain() > 0f) {
            float g = (hash(x * 3 + 11, y * 5 + 7) - 0.5f) * p.grain() * 0.3f;
            rgb = g > 0f ? add(rgb, 0xFFFFFF, g) : mix(rgb, 0x000000, -g);
        }
        return 0xFF000000 | rgb;
    }

    /** Pixelate, wave, glitch, colour fringes and rainbow, applied to the finished picture. */
    static void effects(int[] out, int[] tmp, int w, int h, float t, Params p) {
        if (p.pixelate() > 0f) {
            int block = 1 + Math.round(p.pixelate() * 9f);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out[y * w + x] = out[(y - y % block) * w + (x - x % block)];
                }
            }
        }
        if (p.wave() > 0f || p.glitch() > 0f || p.chromatic() > 0f) {
            System.arraycopy(out, 0, tmp, 0, w * h);
            int fringe = Math.round(p.chromatic() * w * 0.03f);
            int tick = (int) (t * 8f);
            for (int y = 0; y < h; y++) {
                int shift = Math.round((float) Math.sin(y * 0.11f + t * 2.2f) * p.wave() * w * 0.03f);
                int band = y / 4;
                if (p.glitch() > 0f && hash(band, tick) > 1f - p.glitch() * 0.25f) {
                    shift += Math.round((hash(tick, band) - 0.5f) * w * 0.3f);
                }
                for (int x = 0; x < w; x++) {
                    int red = tmp[y * w + clamp(x + shift + fringe, w)];
                    int green = tmp[y * w + clamp(x + shift, w)];
                    int blue = tmp[y * w + clamp(x + shift - fringe, w)];
                    out[y * w + x] = 0xFF000000 | (red & 0xFF0000) | (green & 0x00FF00) | (blue & 0x0000FF);
                }
            }
        }
        if (p.rainbow() > 0f) {
            for (int x = 0; x < w; x++) {
                float turn = (t * 40f + x * 360f / w) % 360f;
                for (int y = 0; y < h; y++) {
                    int c = out[y * w + x] & 0xFFFFFF;
                    out[y * w + x] = 0xFF000000 | mix(c, hue(c, turn), p.rainbow());
                }
            }
        }
    }

    private static int clamp(int x, int w) {
        return x < 0 ? 0 : x >= w ? w - 1 : x;
    }

    /** Turns a colour round the wheel, keeping grey grey. */
    static int hue(int rgb, float degrees) {
        double a = Math.toRadians(degrees);
        float cos = (float) Math.cos(a);
        float sin = (float) Math.sin(a) * 0.57735f;
        float same = cos + (1f - cos) / 3f;
        float left = (1f - cos) / 3f - sin;
        float right = (1f - cos) / 3f + sin;
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        return byteOf(r * same + g * left + b * right) << 16 | byteOf(r * right + g * same + b * left) << 8
                | byteOf(r * left + g * right + b * same);
    }

    private static int byteOf(float v) {
        return v <= 0f ? 0 : v >= 255f ? 255 : (int) (v + 0.5f);
    }

    static int mix(int from, int to, float k) {
        if (k <= 0f) {
            return from;
        }
        if (k >= 1f) {
            return to & 0xFFFFFF;
        }
        int f = (int) (k * 256f);
        int r = (from >> 16 & 255) * (256 - f) + (to >> 16 & 255) * f >> 8;
        int g = (from >> 8 & 255) * (256 - f) + (to >> 8 & 255) * f >> 8;
        int b = (from & 255) * (256 - f) + (to & 255) * f >> 8;
        return r << 16 | g << 8 | b;
    }

    private static int add(int base, int light, float k) {
        if (k <= 0f) {
            return base;
        }
        int r = Math.min(255, (base >> 16 & 255) + (int) ((light >> 16 & 255) * k));
        int g = Math.min(255, (base >> 8 & 255) + (int) ((light >> 8 & 255) * k));
        int b = Math.min(255, (base & 255) + (int) ((light & 255) * k));
        return r << 16 | g << 8 | b;
    }

    private static float smooth(float x) {
        x = x <= 0f ? 0f : x >= 1f ? 1f : x;
        return x * x * (3f - 2f * x);
    }

    private static float hash(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) >>> 1) / (float) Integer.MAX_VALUE;
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        float fx = smooth(x - ix);
        float fy = smooth(y - iy);
        float top = hash(ix, iy) + (hash(ix + 1, iy) - hash(ix, iy)) * fx;
        float low = hash(ix, iy + 1) + (hash(ix + 1, iy + 1) - hash(ix, iy + 1)) * fx;
        return top + (low - top) * fy;
    }

    private static float fbm(float x, float y) {
        return 0.55f * noise(x, y) + 0.3f * noise(x * 2.03f + 17f, y * 2.03f) + 0.15f * noise(x * 4.1f, y * 4.1f + 29f);
    }
}
