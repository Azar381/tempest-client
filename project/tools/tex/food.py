"""Food icons (16x16) in three looks: juicy (glossy), pastel (soft/cute) and retro (hard outline, few colours)."""
from PIL import Image, ImageDraw
import math
from common import Canvas, rgb, mix, lighten, darken, sat, posterize

OUTLINE = {'juicy': '#2A170F', 'pastel': '#6A4766', 'retro': '#0D0D12'}


class D:
    def __init__(self, style):
        self.style = style
        self.im = Image.new('RGBA', (256, 256), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    # ---- colour tones for the style ----
    def tones(self, base):
        b = rgb(base)
        if self.style == 'juicy':
            b = sat(b, 1.12)
            return lighten(b, 0.40), b, darken(b, 0.30)
        if self.style == 'pastel':
            b = mix(sat(b, 0.85), '#FFFFFF', 0.30)
            return lighten(b, 0.45), b, mix(b, '#A878B0', 0.40)
        b = posterize(b, 7)
        return posterize(lighten(b, 0.30), 7), b, posterize(darken(b, 0.38), 7)

    # ---- primitives (coordinates are in 16x16 pixel space) ----
    def e(self, cx, cy, rx, ry, c):
        self.d.ellipse([(cx - rx) * 16, (cy - ry) * 16, (cx + rx) * 16, (cy + ry) * 16], fill=rgb(c) + (255,))

    def p(self, pts, c):
        self.d.polygon([(x * 16, y * 16) for x, y in pts], fill=rgb(c) + (255,))

    def r(self, x0, y0, x1, y1, c):
        self.d.rectangle([x0 * 16, y0 * 16, x1 * 16 - 1, y1 * 16 - 1], fill=rgb(c) + (255,))

    def l(self, x0, y0, x1, y1, w, c):
        self.d.line([(x0 * 16, y0 * 16), (x1 * 16, y1 * 16)], fill=rgb(c) + (255,), width=max(1, int(w * 16)))

    def pie(self, cx, cy, rr, a0, a1, c):
        self.d.pieslice([(cx - rr) * 16, (cy - rr) * 16, (cx + rr) * 16, (cy + rr) * 16], a0, a1, fill=rgb(c) + (255,))

    def dot(self, x, y, c, r=0.5):
        self.e(x, y, r, r, c)

    def blob(self, cx, cy, rx, ry, base, shine=True):
        lt, b, dk = self.tones(base)
        self.e(cx, cy, rx, ry, dk)
        self.e(cx - 0.18, cy - 0.22, rx * 0.84, ry * 0.84, b)
        self.e(cx - rx * 0.30, cy - ry * 0.34, rx * 0.34, ry * 0.30, lt)
        if shine and self.style == 'juicy':
            self.dot(cx - rx * 0.42, cy - ry * 0.46, '#FFFFFF', 0.42)

    def canvas(self):
        small = self.im.resize((16, 16), Image.NEAREST)
        cv = Canvas()
        for y in range(16):
            for x in range(16):
                r_, g_, b_, a_ = small.getpixel((x, y))
                if a_ > 0:
                    cv.set(x, y, (r_, g_, b_))
        cv.outline(OUTLINE[self.style])
        if self.style == 'pastel':
            # tiny sparkle top-right, because cute
            if not cv.solid(13, 2) and not cv.solid(12, 2) and not cv.solid(14, 2):
                cv.set(13, 2, '#FFFFFF')
        return cv


# ------------------------------------------------------------------ drawing functions
def apple(d, col='#E03131', golden=False):
    d.blob(8, 9.3, 5.0, 4.7, col)
    d.l(8, 5.0, 8.7, 2.6, 0.7, '#6B4423')
    d.e(10.6, 3.6, 1.9, 0.95, '#4FB84A' if not golden else '#FFF3A0')
    if golden:
        d.dot(4.2, 5.0, '#FFFFFF', 0.45)
        d.dot(12.6, 7.4, '#FFFFFF', 0.35)


def bread(d):
    lt, b, dk = d.tones('#D9A25B')
    d.e(8, 9.5, 6.6, 4.3, dk)
    d.e(7.8, 9.0, 6.2, 3.9, b)
    d.e(7.2, 7.4, 4.8, 1.9, lt)
    for x in (4.8, 7.6, 10.4):
        d.l(x, 6.2, x + 1.2, 8.4, 0.5, dk)


def meat(d, base, cooked, bone=None, marks=True):
    lt, b, dk = d.tones(base)
    d.e(8, 9.2, 6.6, 4.8, dk)
    d.e(7.8, 8.8, 6.2, 4.4, b)
    d.e(6.8, 7.2, 3.9, 1.9, lt)
    if cooked and marks:
        for i in range(3):
            d.l(5 + i * 2.4, 6.3, 6.8 + i * 2.4, 11.3, 0.55, dk)
    else:
        d.e(11.3, 10.3, 2.2, 1.4, lighten(b, 0.55))
    if bone:
        d.e(3.6, 12.3, 1.4, 1.4, '#F4F0E4')
        d.l(4.2, 11.5, 6.0, 9.8, 0.9, '#F4F0E4')


def drumstick(d, base, cooked):
    lt, b, dk = d.tones(base)
    d.l(6.2, 9.6, 3.2, 12.8, 1.3, '#F4F0E4')
    d.e(2.8, 12.8, 1.5, 1.5, '#F4F0E4')
    d.e(9.4, 6.8, 4.9, 4.2, dk)
    d.e(9.2, 6.5, 4.5, 3.8, b)
    d.e(8.2, 5.2, 2.6, 1.4, lt)
    if cooked:
        d.l(8, 7.5, 12, 4.6, 0.5, dk)


def haunch(d, base, cooked):
    lt, b, dk = d.tones(base)
    d.l(5.8, 9.8, 3.4, 12.4, 1.2, '#F4F0E4')
    d.e(3.0, 12.7, 1.3, 1.3, '#F4F0E4')
    d.e(9.2, 7.6, 4.4, 4.0, dk)
    d.e(9.0, 7.3, 4.0, 3.6, b)
    d.e(8.0, 6.0, 2.2, 1.3, lt)
    if cooked:
        d.l(8, 8.3, 11.8, 5.6, 0.5, dk)


def fish(d, base, fin):
    lt, b, dk = d.tones(base)
    d.p([(11.2, 8.4), (15.2, 4.8), (14.4, 8.4), (15.2, 12.0)], d.tones(fin)[1])
    d.p([(6.0, 5.6), (9.2, 3.4), (10.4, 6.2)], d.tones(fin)[2])
    d.e(7.6, 8.6, 5.7, 3.2, dk)
    d.e(7.4, 8.3, 5.4, 2.9, b)
    d.e(6.4, 7.3, 3.0, 1.1, lt)
    d.dot(4.4, 7.8, '#FFFFFF', 0.7)
    d.dot(4.2, 7.9, '#101010', 0.35)


def carrot(d, col='#F28A1C', golden=False):
    lt, b, dk = d.tones(col)
    d.p([(11.4, 4.0), (13.4, 6.2), (3.0, 14.2)], dk)
    d.p([(11.2, 4.4), (13.0, 6.0), (3.6, 13.6)], b)
    d.l(5.0, 12.0, 11.2, 5.6, 0.5, lt)
    for a_, c_ in ((9.0, '#3FA94B'), (11.0, '#56C257'), (13.0, '#3FA94B')):
        pass
    d.p([(12.0, 4.4), (13.0, 1.4), (14.0, 4.6)], '#3FA94B')
    d.p([(11.2, 3.8), (9.4, 1.8), (12.2, 3.2)], '#56C257')
    d.p([(13.0, 5.0), (15.2, 3.8), (13.4, 3.6)], '#3FA94B')
    if golden:
        d.dot(6.0, 9.6, '#FFFFFF', 0.4)
        d.dot(10.0, 6.4, '#FFFFFF', 0.35)


def potato(d, baked=False):
    d.blob(8, 9, 5.8, 4.6, '#C99A5B' if not baked else '#A9692F', shine=not baked)
    if not baked:
        for x, y in ((5.2, 8.0), (9.6, 10.4), (11.0, 7.4)):
            d.dot(x, y, '#7A5530', 0.4)
    else:
        d.e(8, 8.0, 3.8, 1.1, '#FFF1B8')
        d.r(6.6, 7.4, 9.6, 8.6, '#FFD84A')


def melon(d):
    d.pie(8, 4.5, 7.2, 0, 180, d.tones('#2E8B3A')[2])
    d.pie(8, 4.5, 6.6, 0, 180, d.tones('#4FBF52')[1])
    d.pie(8, 4.5, 5.4, 0, 180, d.tones('#F2F7B0')[1])
    d.pie(8, 4.5, 4.9, 0, 180, d.tones('#E8404A')[1])
    for x, y in ((6.0, 7.6), (8.2, 8.8), (10.4, 7.4)):
        d.e(x, y, 0.45, 0.7, '#201010')


def berries(d, col, tint):
    d.e(5.2, 10.2, 2.6, 2.6, d.tones(col)[2])
    d.blob(5.0, 10.0, 2.5, 2.5, col)
    d.blob(10.6, 10.4, 2.5, 2.5, col)
    d.blob(7.8, 6.2, 2.5, 2.5, col)
    d.p([(7.8, 3.6), (9.0, 1.8), (10.2, 3.6)], tint)


def cookie(d):
    d.blob(8, 8.5, 5.9, 5.6, '#D79A52')
    for x, y in ((6, 6.4), (10, 7), (7.6, 10.4), (11, 10.6), (5, 9.6)):
        d.dot(x, y, '#4B2A19', 0.65)


def pie(d):
    d.pie(8, 10.5, 7.2, 180, 360, d.tones('#CFA063')[2])
    d.pie(8, 10.5, 6.6, 180, 360, d.tones('#E5B873')[1])
    d.pie(8, 10.5, 5.3, 180, 360, d.tones('#E8872A')[1])
    d.r(2.4, 10.4, 13.6, 12.6, d.tones('#CFA063')[1])
    d.dot(8, 7.6, '#FFFFFF', 0.7)
    d.dot(6.2, 8.2, '#FFE6B0', 0.5)


def cake(d):
    lt, b, dk = d.tones('#E9C28A')
    d.r(2.5, 7, 13.5, 13, dk)
    d.r(2.5, 7, 13, 12.4, b)
    d.r(2.5, 5, 13.5, 7.6, d.tones('#FFF6F0')[1])
    d.r(2.5, 7.4, 13.5, 8.6, d.tones('#E8506A')[1])
    d.blob(8, 4.2, 1.5, 1.5, '#E22B3B')


def bowl(d, soup, bits):
    lt, b, dk = d.tones('#8B5A2B')
    d.pie(8, 8.5, 6.9, 0, 180, dk)
    d.pie(8, 8.5, 6.3, 0, 180, b)
    d.e(8, 8.6, 6.6, 2.1, dk)
    d.e(8, 8.4, 6.0, 1.7, d.tones(soup)[1])
    for x, y, c in bits:
        d.dot(x, y, c, 0.55)


def kelp(d):
    lt, b, dk = d.tones('#2F6B35')
    d.r(3, 5.5, 13, 10.6, dk)
    d.r(3, 5.5, 13, 9.8, b)
    for x in (4.5, 6.5, 8.5, 10.5):
        d.r(x, 6, x + 0.8, 9.2, lt)
    d.e(3, 8, 1.4, 2.7, lt)
    d.e(13, 8, 1.4, 2.7, dk)


def chorus(d):
    d.blob(8, 9, 4.3, 4.9, '#A57CD8')
    d.p([(6, 4.6), (8, 1.8), (10, 4.6)], d.tones('#7A4FB8')[1])
    d.dot(8, 9, '#E9D7FF', 1.0)


def honey(d):
    d.r(6.6, 1.4, 9.4, 3.2, '#8A5A2B')
    d.r(6.8, 3.2, 9.2, 6.0, d.tones('#D9F1FF')[1])
    d.blob(8, 10.4, 4.6, 4.3, '#F0A31E')
    d.dot(6.2, 9.0, '#FFE9A0', 0.8)


def beet(d):
    d.blob(8, 10.2, 4.2, 3.9, '#A8284F')
    d.p([(7, 7), (5.5, 2.8), (8, 5.4)], '#3FA94B')
    d.p([(9, 7), (10.6, 2.6), (8.6, 5.6)], '#56C257')
    d.l(8, 13.6, 8.6, 15.2, 0.4, '#C9A0B0')


FOODS = {
    'apple': lambda d: apple(d),
    'golden_apple': lambda d: apple(d, '#FFD23A', True),
    'bread': bread,
    'beef': lambda d: meat(d, '#D9534F', False),
    'cooked_beef': lambda d: meat(d, '#8A4B2A', True),
    'porkchop': lambda d: meat(d, '#F28B9A', False, bone=True),
    'cooked_porkchop': lambda d: meat(d, '#B9703E', True, bone=True),
    'mutton': lambda d: meat(d, '#B23A48', False, bone=True),
    'cooked_mutton': lambda d: meat(d, '#7B3F2A', True, bone=True),
    'chicken': lambda d: drumstick(d, '#F4B8A0', False),
    'cooked_chicken': lambda d: drumstick(d, '#C98B3A', True),
    'rabbit': lambda d: haunch(d, '#F0A0A0', False),
    'cooked_rabbit': lambda d: haunch(d, '#B8782F', True),
    'cod': lambda d: fish(d, '#D8C8A0', '#B8A070'),
    'cooked_cod': lambda d: fish(d, '#C98A45', '#A06A30'),
    'salmon': lambda d: fish(d, '#E8705A', '#C94F3A'),
    'cooked_salmon': lambda d: fish(d, '#C86B3E', '#9A4A2A'),
    'carrot': lambda d: carrot(d),
    'golden_carrot': lambda d: carrot(d, '#FFD23A', True),
    'potato': lambda d: potato(d),
    'baked_potato': lambda d: potato(d, True),
    'beetroot': beet,
    'melon_slice': melon,
    'sweet_berries': lambda d: berries(d, '#D8283C', '#3FA94B'),
    'glow_berries': lambda d: berries(d, '#F5A623', '#7BC94A'),
    'cookie': cookie,
    'pumpkin_pie': pie,
    'cake': cake,
    'mushroom_stew': lambda d: bowl(d, '#C9B391', [(5.5, 8.4, '#B33A3A'), (8.5, 8.2, '#8B6B4A'), (10.8, 8.5, '#B33A3A')]),
    'beetroot_soup': lambda d: bowl(d, '#A8284F', [(6, 8.4, '#D95B7E'), (10, 8.4, '#7A1A38')]),
    'rabbit_stew': lambda d: bowl(d, '#B87A3A', [(5.5, 8.4, '#E8B070'), (8.5, 8.3, '#56C257'), (10.8, 8.5, '#F28A1C')]),
    'dried_kelp': kelp,
    'chorus_fruit': chorus,
    'honey_bottle': honey,
}


def make(style):
    out = {}
    for name, fn in FOODS.items():
        d = D(style)
        fn(d)
        out[name] = d.canvas()
    return out
