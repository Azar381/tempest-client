"""End crystal, respawn anchor and fire textures."""
import math
import random
from common import Canvas, rgb, mix, lighten, darken

# ------------------------------------------------------------------ end crystal (64x32)
CRYSTALS = {
    #            glass,     glass bright, core dark, core,     core bright, base,     base accent
    'amethyst': ('#B25CFF', '#E9C8FF', '#5B1FA8', '#A855F7', '#F3DBFF', '#241A33', '#C084FC'),
    'ruby':     ('#FF4D5E', '#FFC2C8', '#8F1024', '#F0324B', '#FFD6DA', '#2E1217', '#FF6B7D'),
    'aqua':     ('#43E6F5', '#D2FBFF', '#0C6C86', '#2CC4DE', '#E4FEFF', '#10252E', '#5BF0FF'),
}
BOX = lambda ox, oy, s: dict(top=(ox + s, oy, s, s), bottom=(ox + 2 * s, oy, s, s), right=(ox, oy + s, s, s),
                             front=(ox + s, oy + s, s, s), left=(ox + 2 * s, oy + s, s, s), back=(ox + 3 * s, oy + s, s, s))


def crystal(kind):
    gl, glb, cd, cm, cb, base, acc = CRYSTALS[kind]
    cv = Canvas(64, 32)
    rnd = random.Random(7)
    # outer glass: translucent pane with bright frame and glare
    for name, (x0, y0, w, h) in BOX(0, 0, 8).items():
        for ly in range(h):
            for lx in range(w):
                edge = lx in (0, w - 1) or ly in (0, h - 1)
                glare = (lx + ly) % 8 in (2, 3) and lx < 6
                if edge:
                    cv.set(x0 + lx, y0 + ly, glb, 230)
                elif glare:
                    cv.set(x0 + lx, y0 + ly, glb, 190)
                else:
                    cv.set(x0 + lx, y0 + ly, mix(gl, '#FFFFFF', 0.1 * rnd.random()), 120)
    # inner core: bright faceted cube, glowing towards the centre
    for name, (x0, y0, w, h) in BOX(32, 0, 8).items():
        for ly in range(h):
            for lx in range(w):
                d = math.hypot(lx - 3.5, ly - 3.5) / 5.0
                c = mix(cb, cd, min(1.0, d))
                if (lx + ly) % 4 == 0:
                    c = mix(c, cm, 0.4)
                if lx in (0, w - 1) or ly in (0, h - 1):
                    c = mix(c, cd, 0.35)
                cv.set(x0 + lx, y0 + ly, c)
    # base: dark slab with glowing rune lines
    for name, (x0, y0, w, h) in BOX2().items():
        for ly in range(h):
            for lx in range(w):
                c = mix(base, '#000000', 0.15 * ((lx * 7 + ly * 13) % 5) / 4)
                if lx in (0, w - 1) or ly in (0, h - 1):
                    c = lighten(base, 0.12)
                cv.set(x0 + lx, y0 + ly, c)
        if name == 'top':
            for i in range(2, 10):
                cv.set(x0 + i, y0 + 2, acc)
                cv.set(x0 + i, y0 + 9, acc)
                cv.set(x0 + 2, y0 + i, acc)
                cv.set(x0 + 9, y0 + i, acc)
            for (a, b) in ((5, 5), (6, 5), (5, 6), (6, 6)):
                cv.set(x0 + a, y0 + b, lighten(acc, 0.5))
        elif name in ('front', 'back', 'left', 'right'):
            for i in range(1, w - 1, 3):
                cv.set(x0 + i, y0 + 1, acc)
                cv.set(x0 + i, y0 + 2, mix(acc, base, 0.5))
    return cv


def BOX2():
    # 12 x 4 x 12 base: width 12, height 4, depth 12 at (0,16)
    return dict(top=(12, 16, 12, 12), bottom=(24, 16, 12, 12), right=(0, 28, 12, 4), front=(12, 28, 12, 4),
                left=(24, 28, 12, 4), back=(36, 28, 12, 4))


# ------------------------------------------------------------------ respawn anchor (16x16 x 8)
ANCHORS = {
    #           obsidian dark, obsidian, vein,     glow,      glow bright
    'void':  ('#0E0A18', '#1B1230', '#7C3AED', '#B06BFF', '#F0DBFF'),
    'ember': ('#140A08', '#2A140E', '#C2410C', '#FF8A1F', '#FFE3A0'),
    'frost': ('#08121A', '#102433', '#0EA5C6', '#5EE6FF', '#E4FDFF'),
}


def _obs(P, seed, w=16, h=16):
    dk, ob, vein, glow, bright = P
    cv = Canvas(w, h)
    rnd = random.Random(seed)
    for y in range(h):
        for x in range(w):
            t = rnd.random()
            c = mix(dk, ob, 0.35 + 0.65 * t)
            cv.set(x, y, c)
    for _ in range(5):          # crying-obsidian style veins
        x, y = rnd.randrange(1, w - 1), rnd.randrange(1, h - 1)
        for k in range(rnd.randrange(2, 5)):
            cv.set(x, y + k, mix(vein, ob, 0.35))
        cv.set(x, y, vein)
    return cv


def anchor(kind):
    P = ANCHORS[kind]
    dk, ob, vein, glow, bright = P
    out = {}
    out['bottom'] = _obs(P, 1)
    for ch, name in ((True, 'top'), (False, 'top_off')):
        cv = _obs(P, 2)
        for i in range(16):                       # rim
            for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
                cv.set(x, y, mix(vein, dk, 0.55))
            for (x, y) in ((i, 1), (i, 14), (1, i), (14, i)):
                cv.set(x, y, mix(ob, vein, 0.2))
        for y in range(3, 13):
            for x in range(3, 13):
                d = math.hypot(x - 7.5, y - 7.5)
                if d < 5.2:
                    if ch:
                        c = mix(bright, glow, min(1.0, d / 4.2))
                        c = mix(c, vein, max(0.0, (d - 3.6) / 2.0))
                        cv.set(x, y, c)
                    else:
                        cv.set(x, y, mix(dk, '#000000', 0.5))
        out[name] = cv
    for level in range(5):
        cv = _obs(P, 3 + level)
        for i in range(16):
            cv.set(i, 0, mix(vein, dk, 0.5)); cv.set(i, 15, mix(vein, dk, 0.5))
            cv.set(0, i, mix(vein, dk, 0.5)); cv.set(15, i, mix(vein, dk, 0.5))
        # 4 glow cells in a window, lit from the left according to the charge
        for cell in range(4):
            x0 = 2 + cell * 3 + (1 if cell else 0)
            lit = cell < level
            for y in range(5, 11):
                for x in range(x0, x0 + 3):
                    if lit:
                        cv.set(x, y, mix(bright, glow, (y - 5) / 5.0))
                    else:
                        cv.set(x, y, mix(dk, vein, 0.18))
            cv.set(x0, 5, glow if lit else mix(dk, vein, 0.3))
        out[f'side{level}'] = cv
    return out


# ------------------------------------------------------------------ fire (animated strip)
FIRES = {
    # name: (height in px, palette tip->core, seed)
    'low4':   (4,  ['#8B1A0A', '#E8481A', '#FF9A1F', '#FFE066'], 1),
    'low8':   (8,  ['#8B1A0A', '#E8481A', '#FF9A1F', '#FFE066'], 2),
    'low12':  (12, ['#8B1A0A', '#E8481A', '#FF9A1F', '#FFE066'], 3),
    'soul':   (16, ['#0B3C8C', '#1E7BE8', '#4FD0FF', '#D8F8FF'], 4),
    'violet': (16, ['#4A1486', '#8A3CE0', '#C98BFF', '#F4E3FF'], 5),
}
FRAMES = 16


def fire_strip(name, variant):
    """16 x (16*FRAMES) PNG strip. variant (0/1) picks a different flame pattern for the two crossing planes."""
    H, colors, seed = FIRES[name]
    rnd = random.Random(seed * 10 + variant)
    ph = [rnd.random() * 6.283 for _ in range(16)]
    k1 = [rnd.choice((1, 2, 3)) for _ in range(16)]
    k2 = [rnd.choice((2, 3, 4)) for _ in range(16)]
    strip = Canvas(16, 16 * FRAMES)
    for f in range(FRAMES):
        t = f / FRAMES * 6.283185
        heights = []
        for x in range(16):
            n = 0.5 * math.sin(k1[x] * t + ph[x]) + 0.5 * math.sin(k2[x] * t + 2.3 * ph[x] + x)
            # neighbouring columns lean together, which makes tongues instead of noise
            lean = 0.35 * math.sin(t + x * 0.9 + variant * 1.7)
            heights.append(H * (0.62 + 0.30 * n + 0.18 * lean) * (0.78 + 0.22 * math.sin(x / 15.0 * 3.14159)))
        for x in range(16):
            hx = max(1.0, min(float(H), heights[x]))
            for yb in range(H):
                if yb >= hx:
                    break
                frac = yb / max(hx, 1.0)
                if frac < 0.28:
                    c = colors[3]
                elif frac < 0.55:
                    c = colors[2]
                elif frac < 0.85:
                    c = colors[1]
                else:
                    c = colors[0]
                # ragged edges: knock out some tip pixels
                if frac > 0.7 and ((x * 5 + yb * 3 + f) % 4 == 0):
                    continue
                strip.set(x, f * 16 + 15 - yb, c)
    return strip
