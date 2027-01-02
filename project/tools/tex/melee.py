"""Melee weapon icons (16x16): sword, axe, spear, mace, trident x 7 materials x 3 styles.

Shapes are drawn in a rotated "weapon space": u runs from the hilt (bottom-left) to the tip (top-right),
v is across the weapon (v > 0 = upper-left side, which gets the highlight)."""
import math
from common import Canvas, rgb, mix, lighten, darken

S2 = math.sqrt(2.0)
OX, OY = 1.0, 15.0

MATS = {
    # highlight, base, shadow, outline
    'wooden':    ('#D2A66E', '#A67C4A', '#7A5632', '#33220F'),
    'stone':     ('#C4C4C4', '#8F8F8F', '#656565', '#262626'),
    'copper':    ('#FFB08A', '#D9743F', '#9C4B27', '#431C0E'),
    'iron':      ('#FFFFFF', '#D3D7DC', '#9AA1AB', '#343841'),
    'golden':    ('#FFF7B0', '#FFD93A', '#D99A18', '#5E3C05'),
    'diamond':   ('#D8FFF9', '#4DEBD6', '#1F9FB0', '#073E4A'),
    'netherite': ('#8A7C99', '#52465E', '#30283A', '#0F0B15'),
}
WOOD = ('#B07C45', '#85572B', '#5A3A1B')

STYLES = {
    # glow = edge/accent colour per material is derived below
    'anime':   dict(blade=0.62, long=1.0, glow=True,  facet=False, gem='#FF3D6E', guard='gold'),
    'crystal': dict(blade=0.72, long=0.96, glow=False, facet=True,  gem='#7AF0FF', guard='steel'),
    'classic': dict(blade=0.78, long=0.92, glow=False, facet=False, gem=None,      guard='mat'),
}


OFFS = {'anime': 0.354, 'crystal': 0.0, 'classic': 0.0}
_off = [0.0]


def uv(x, y):
    dx, dy = x + 0.5 - OX, y + 0.5 - OY
    return (dx - dy) / S2, (-dx - dy) / S2 - _off[0]


class Layer:
    """Collects shaded shape pixels into a canvas; later shapes paint over earlier ones."""

    def __init__(self, style='classic'):
        _off[0] = OFFS[style]
        self.cv = Canvas()

    def shape(self, inside, shade):
        for y in range(16):
            for x in range(16):
                u, v = uv(x, y)
                if inside(u, v):
                    self.cv.set(x, y, shade(u, v))


def tri_shade(mat, hw, facet=False, glow=None, fuller=False):
    hi, base, sh, _ = mat

    def f(u, v):
        t = v / max(hw, 0.01)
        if glow is not None and t > 0.55:
            return glow
        if facet:
            band = int(math.floor((u + 40) / 1.9)) % 2
            if t > 0.25:
                return hi
            if t < -0.35:
                return sh if band else mix(sh, base, 0.5)
            return base if band else mix(base, hi, 0.35)
        if fuller and abs(v) < 0.2:
            return sh
        if t > 0.3:
            return hi
        if t < -0.35:
            return sh
        return base
    return f


def glow_color(mat):
    return lighten(mix(mat[0], '#8FF7FF', 0.45), 0.35)


def guard_colors(style, mat):
    g = STYLES[style]['guard']
    if g == 'gold':
        return ('#FFE680', '#E8B02A', '#A8741A')
    if g == 'steel':
        return ('#E8F4FF', '#A9BFD6', '#6C819A')
    return (mat[0], mat[1], mat[2])


def finish(layer, mat):
    layer.cv.outline(mat[3])
    return layer.cv


def sword(mat_name, style):
    mat = MATS[mat_name]
    st = STYLES[style]
    L = Layer(style)
    hw = {'anime': 0.80, 'crystal': 1.12, 'classic': 1.12}[style]
    tip = 18.6 * st['long'] + 0.6
    g = glow_color(mat) if st['glow'] else None
    # blade with a tapered tip
    L.shape(lambda u, v: 5.4 <= u <= tip and abs(v) <= hw * min(1.0, (tip - u) / 3.0 + 0.22),
            tri_shade(mat, hw, st['facet'], g, fuller=(style == 'classic')))
    # guard
    gc = guard_colors(style, mat)
    gw = 2.7 if style != 'classic' else 2.3
    L.shape(lambda u, v: 4.3 <= u < 5.5 and abs(v) <= gw,
            lambda u, v: gc[0] if v > 0.8 else (gc[2] if v < -0.8 else gc[1]))
    # handle + pommel
    L.shape(lambda u, v: 0.9 <= u < 4.4 and abs(v) <= 0.62,
            lambda u, v: WOOD[0] if v > 0.2 else (WOOD[2] if int(u * 1.2) % 2 else WOOD[1]))
    if st['gem']:
        L.shape(lambda u, v: -0.4 <= u < 1.1 and abs(v) <= 0.75, lambda u, v: st['gem'])
    else:
        L.shape(lambda u, v: -0.2 <= u < 1.0 and abs(v) <= 0.75, lambda u, v: gc[1])
    cv = finish(L, mat)
    if style == 'anime':
        cv.set(13, 2, '#FFFFFF')
    return cv


def axe(mat_name, style):
    mat = MATS[mat_name]
    st = STYLES[style]
    L = Layer(style)
    hi, base, sh, _ = mat
    L.shape(lambda u, v: 0.9 <= u <= 14.8 and abs(v) <= 0.62,
            lambda u, v: WOOD[0] if v > 0.2 else (WOOD[2] if int(u * 1.2) % 2 else WOOD[1]))
    gem = st['gem'] or WOOD[1]
    L.shape(lambda u, v: -0.4 <= u < 1.1 and abs(v) <= 0.75, lambda u, v: gem)

    def head(u, v):
        if v < -0.9:
            return False
        if v <= 1.0:
            return 9.4 <= u <= 13.7
        t = v - 1.0
        if t > 3.5:
            return False
        lo = 9.4 - 0.7 * t
        hi_ = 13.7 + 0.35 * t
        if t > 2.3:
            lo += (t - 2.3) * 1.1
            hi_ -= (t - 2.3) * 1.1
        if style == 'anime' and t > 0.6 and ((u - 11.5) / 2.2) ** 2 + ((v - 1.0) / 1.2) ** 2 < 1.0:
            return False
        return lo <= u <= hi_

    g = glow_color(mat) if st['glow'] else None

    def hs(u, v):
        t = v / 4.5
        if t > 0.66:
            return g if g else hi
        if st['facet']:
            return hi if (int(u) % 2 == 0 and t > 0.2) else (base if t > -0.2 else sh)
        if t > 0.42:
            return hi
        if t < 0.05:
            return sh
        return base
    L.shape(head, hs)
    return finish(L, mat)


def spear(mat_name, style):
    mat = MATS[mat_name]
    st = STYLES[style]
    L = Layer(style)
    hi, base, sh, _ = mat
    L.shape(lambda u, v: 0.2 <= u <= 14.4 and abs(v) <= 0.55,
            lambda u, v: WOOD[0] if v > 0.15 else (WOOD[2] if int(u * 1.2) % 2 else WOOD[1]))
    # kite-shaped head: widens quickly, then runs out to a sharp point
    c, half = 15.6, 3.7
    wmax = {'anime': 1.2, 'crystal': 1.45, 'classic': 1.55}[style]

    def inside(u, v):
        s_ = (u - (c - half)) / (2 * half)
        if not (0.0 <= s_ <= 1.0):
            return False
        w = wmax * (s_ / 0.3 if s_ < 0.3 else (1.0 - s_) / 0.7)
        return abs(v) <= w + 0.2
    g = glow_color(mat) if st['glow'] else None
    L.shape(inside, tri_shade(mat, wmax, st['facet'], g))
    # binding under the head
    L.shape(lambda u, v: 11.0 <= u < 12.1 and abs(v) <= 0.8,
            lambda u, v: st['gem'] if st['gem'] else sh)
    if style == 'anime':          # little tassel
        L.shape(lambda u, v: 9.8 <= u < 10.9 and -1.7 <= v < -0.6, lambda u, v: '#FF3D6E')
    return finish(L, mat)


def mace(mat_name, style):
    mat = MATS[mat_name]
    st = STYLES[style]
    L = Layer(style)
    hi, base, sh, _ = mat
    L.shape(lambda u, v: 0.2 <= u <= 11.0 and abs(v) <= 0.6,
            lambda u, v: WOOD[0] if v > 0.15 else (WOOD[2] if int(u * 1.2) % 2 else WOOD[1]))
    gem = st['gem'] or sh
    L.shape(lambda u, v: -0.4 <= u < 1.2 and abs(v) <= 0.75, lambda u, v: gem)
    cu, r = 13.0, 2.7

    def head(u, v):
        d = math.hypot(u - cu, v)
        if d <= r:
            return True
        du, dv = abs(u - cu), abs(v)
        # four flanges along the weapon axes + four short ones on the screen diagonals
        if (dv <= 0.62 and du <= r + 1.7) or (du <= 0.62 and dv <= r + 1.7):
            return True
        return abs(du - dv) <= 0.6 and du + dv <= (r + 1.5) * 1.2

    g = glow_color(mat) if st['glow'] else None

    def hs(u, v):
        d = math.hypot(u - cu, v)
        if d > r + 0.1:
            return g if g else hi
        t = ((v - 0.0) + (u - cu) * 0.0) / r
        if st['facet']:
            return hi if (u - cu) > 0.5 and v > 0 else (base if v > -1.2 else sh)
        if v > 1.0 and (u - cu) > -1.0:
            return hi
        if v < -1.1:
            return sh
        return base
    L.shape(head, hs)
    if style == 'anime':
        L.shape(lambda u, v: math.hypot(u - cu, v) < 1.05, lambda u, v: st['gem'])
    return finish(L, mat)


def trident(mat_name, style):
    mat = MATS[mat_name]
    st = STYLES[style]
    L = Layer(style)
    hi, base, sh, _ = mat
    L.shape(lambda u, v: 0.2 <= u <= 15.0 and abs(v) <= 0.55,
            lambda u, v: hi if v > 0.15 else (sh if int(u * 1.2) % 2 else base))
    gem = st['gem'] or sh
    L.shape(lambda u, v: -0.4 <= u < 1.2 and abs(v) <= 0.75, lambda u, v: gem)
    g = glow_color(mat) if st['glow'] else None
    prong = lambda c: (lambda u, v: 13.0 <= u <= 17.9 and abs(v - c) <= 0.5 * max(0.35, min(1.0, (18.0 - u) / 3.0)) + 0.1)
    for c in (0.0, -2.6, 2.6):
        L.shape(prong(c), lambda u, v: g if (g and v > 0.1) else (hi if u > 15 else base))
    L.shape(lambda u, v: 12.3 <= u < 13.5 and abs(v) <= 3.2, lambda u, v: hi if v > 0 else base)
    # barbs
    for c in (-2.6, 2.6):
        L.shape(lambda u, v, c=c: 15.2 <= u < 16.4 and 0.35 < abs(v - c) <= 1.1 and (v - c) * c > 0, lambda u, v: base)
    return finish(L, mat)


MAKERS = {'sword': sword, 'axe': axe, 'spear': spear}


def all_icons(style):
    """{ 'wooden_sword': Canvas, ... } for one style."""
    out = {}
    for m in MATS:
        for kind, fn in MAKERS.items():
            out[f'{m}_{kind}'] = fn(m, style)
    out['mace'] = mace('iron' if style != 'anime' else 'diamond', style) if False else mace('netherite', style)
    out['trident'] = trident('diamond', style)
    return out
