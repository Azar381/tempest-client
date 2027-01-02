"""Six anime-styled Totems of Undying (16x16)."""
from PIL import Image
from common import Canvas, rgb, mix, lighten, darken
from food import D


def _fin(d, outline):
    cv = Canvas()
    small = d.im.resize((16, 16), Image.NEAREST)
    for y in range(16):
        for x in range(16):
            r_, g_, b_, a_ = small.getpixel((x, y))
            if a_ > 0:
                cv.set(x, y, (r_, g_, b_))
    return cv


def sakura():
    d = D('juicy')
    # gold pedestal
    d.r(4, 13, 12, 15, '#B8841E'); d.r(4, 13, 12, 14, '#F7C948')
    # hair: buns, dome, bangs
    for cx in (3.1, 12.9):
        d.e(cx, 4.0, 2.4, 2.4, '#C95C8E'); d.e(cx - 0.1, 3.8, 2.0, 2.0, '#F58FB8'); d.e(cx - 0.5, 3.3, 0.8, 0.8, '#FFC6DC')
    d.e(8, 6.6, 5.9, 4.9, '#C95C8E'); d.e(8, 6.4, 5.5, 4.5, '#F58FB8')
    d.e(8, 9.4, 4.5, 4.0, '#F2B9A5'); d.e(8, 9.2, 4.3, 3.8, '#FFE2CF')
    d.p([(3.4, 6.6), (12.6, 6.6), (12.2, 9.0), (10.4, 7.7), (8, 9.0), (5.6, 7.7), (3.8, 9.0)], '#F58FB8')
    d.p([(5, 6.2), (8, 6.8), (6.5, 6.2)], '#FFC6DC')
    cv = _fin(d, None)
    # big anime eyes with highlights, blush, tiny mouth
    for ex in (5, 9):
        cv.set(ex, 9, '#4A2A6B'); cv.set(ex + 1, 9, '#4A2A6B'); cv.set(ex, 10, '#7B4BB5'); cv.set(ex + 1, 10, '#4A2A6B')
        cv.set(ex, 9, '#FFFFFF')
    cv.set(4, 11, '#FF8FA8'); cv.set(11, 11, '#FF8FA8'); cv.set(8, 11, '#B5485E')
    # blossom hair clip
    for (x, y) in ((12, 2), (13, 2), (12, 1), (11, 2), (12, 3)):
        cv.set(x, y, '#FFFFFF')
    cv.set(12, 2, '#FFD23A')
    cv.outline('#3B1F35')
    return cv


def oni():
    d = D('juicy')
    d.e(8, 9.6, 5.6, 5.3, '#8F1B1B'); d.e(8, 9.3, 5.3, 5.0, '#E0413A'); d.e(6.6, 7.4, 2.6, 1.6, '#FF7A66')
    for s in (1, -1):
        cx = 8 - s * 5.0
        d.p([(cx - s * 1.2, 5.6), (cx - s * 0.4, 0.8), (cx + s * 1.9, 5.2)], '#F4EFE4')
        d.p([(cx - s * 0.5, 5.2), (cx - s * 0.2, 1.8), (cx + s * 0.9, 5.0)], '#FFFFFF')
    d.p([(2.6, 6.6), (13.4, 6.6), (13.0, 7.8), (8, 7.2), (3.0, 7.8)], '#2A0F12')    # brow ridge
    d.r(4, 12, 12, 14, '#2A0F12')
    cv = _fin(d, None)
    for ex in (4, 10):
        for (x, y) in ((ex, 8), (ex + 1, 8), (ex + 2, 8), (ex + 1, 9)):
            cv.set(x, y, '#FFD23A')
        cv.set(ex + 1, 8, '#1A0A0A')
    cv.set(8, 8, '#FFD23A'); cv.set(8, 6, '#FFD23A'); cv.set(8, 5, '#F7C948')
    for x in (5, 6, 9, 10):
        cv.set(x, 12, '#FFFFFF')
    cv.set(5, 13, '#FFFFFF'); cv.set(10, 13, '#FFFFFF')
    cv.set(7, 10, '#B8282A'); cv.set(8, 10, '#B8282A'); cv.set(9, 10, '#B8282A')
    cv.outline('#2A0A0C')
    return cv


def kitsune():
    d = D('juicy')
    for s in (1, -1):
        cx = 8 - s * 4.6
        d.p([(cx - s * 1.9, 6.4), (cx - s * 1.0, 0.6), (cx + s * 2.4, 5.0)], '#E9E4F0')
        d.p([(cx - s * 1.0, 5.6), (cx - s * 0.6, 2.2), (cx + s * 0.9, 4.8)], '#E8566B')
    d.e(8, 9.6, 5.4, 4.5, '#C9C3D8'); d.e(8, 9.4, 5.1, 4.2, '#FFFFFF')
    d.p([(5.6, 12.6), (8, 14.2), (10.4, 12.6), (8, 11.0)], '#FFFFFF')
    cv = _fin(d, None)
    for s, ox in ((1, 0), (-1, 15)):
        # red cheek whisker marks
        for i in range(3):
            cv.set(ox + s * (1 + i), 8 + i, '#E0334C')
            cv.set(ox + s * (2 + i), 8 + i, '#E0334C')
        # slanted eye slit
        for i in range(3):
            cv.set(ox + s * (4 + i), 8 - (1 if i == 2 else 0) + 0, '#1D2B5C')
        cv.set(ox + s * 5, 9, '#4FA3FF')
    cv.set(7, 5, '#E0334C'); cv.set(8, 4, '#E0334C'); cv.set(9, 5, '#E0334C'); cv.set(8, 6, '#E0334C')
    cv.set(8, 11, '#1D1D28'); cv.set(7, 12, '#9A8FB0'); cv.set(9, 12, '#9A8FB0')
    cv.outline('#4B3B66')
    return cv


def celestial():
    d = D('juicy')
    import math
    pts = []
    for i in range(10):
        ang = -math.pi / 2 + i * math.pi / 5
        rr = 6.6 if i % 2 == 0 else 3.0
        pts.append((8 + rr * math.cos(ang), 8.6 + rr * math.sin(ang)))
    for s in (1, -1):    # little feathered wings
        d.p([(8 - s * 3.5, 8.4), (8 - s * 7.8, 5.4), (8 - s * 7.4, 9.4), (8 - s * 4.4, 11.2)], '#F4F8FF')
        d.p([(8 - s * 3.5, 8.4), (8 - s * 6.2, 6.6), (8 - s * 5.8, 9.0)], '#FFFFFF')
    d.p(pts, '#B8841E')
    d.p([(8 + (px - 8) * 0.88, 8.6 + (py - 8.6) * 0.88) for px, py in pts], '#F7C948')
    d.e(8, 8.5, 1.9, 1.9, '#2E86E8'); d.e(7.5, 8.0, 0.8, 0.8, '#BFE4FF')
    cv = _fin(d, None)
    for x in range(5, 11):     # halo
        cv.set(x, 0, '#FFF3A0') if x in (6, 7, 8, 9) else None
    cv.set(5, 1, '#FFF3A0'); cv.set(10, 1, '#FFF3A0')
    cv.set(1, 2, '#FFFFFF'); cv.set(14, 12, '#FFFFFF')
    cv.outline('#4A3208')
    return cv


def shadow():
    d = D('juicy')
    d.e(8, 8.6, 5.9, 6.2, '#0B0B14'); d.e(8, 8.4, 5.5, 5.8, '#1D1D2E')
    d.r(3.4, 6.2, 12.6, 9.8, '#D9B596')
    d.r(3.4, 4.4, 12.6, 6.4, '#B9C2D0'); d.r(3.4, 4.4, 12.6, 5.0, '#E8EEF8')
    d.p([(12.4, 5.0), (15.6, 6.4), (14.0, 8.2), (12.4, 7.0)], '#C42433')
    d.p([(5, 11.6), (11, 11.6), (10.2, 14.4), (5.8, 14.4)], '#C42433')
    d.r(3.8, 10, 12.2, 12, '#1D1D2E')
    cv = _fin(d, None)
    for ex in (4, 9):
        cv.set(ex, 8, '#FF2A3A'); cv.set(ex + 1, 8, '#FF2A3A'); cv.set(ex + 2, 8, '#FF2A3A'); cv.set(ex + 1, 7, '#FF2A3A')
        cv.set(ex, 7, '#FFFFFF')
    for (x, y) in ((7, 4), (8, 5), (7, 5), (8, 4)):
        cv.set(x, y, '#2A2A3C')
    cv.set(5, 5, '#FFFFFF'); cv.set(14, 7, '#FF6B7D')
    cv.outline('#050509')
    return cv


def blaze():
    d = D('juicy')
    d.p([(8, 0.6), (11.4, 4.6), (13.6, 4.0), (13.4, 9.6), (11.4, 14.2), (4.6, 14.2), (2.6, 9.6), (2.4, 4.0), (4.6, 4.6)], '#B8300A')
    d.p([(8, 1.8), (10.8, 5.2), (12.6, 4.8), (12.4, 9.4), (10.8, 13.2), (5.2, 13.2), (3.6, 9.4), (3.4, 4.8), (5.2, 5.2)], '#FF7A1A')
    d.e(8, 9.6, 3.9, 3.4, '#FFD23A'); d.e(8, 10.2, 2.4, 2.0, '#FFF3A0')
    d.r(4, 13.4, 12, 15, '#B8841E'); d.r(4, 13.4, 12, 14.2, '#F7C948')
    cv = _fin(d, None)
    for ex in (5, 9):
        for dx in range(2):
            for dy in range(2):
                cv.set(ex + dx, 8 + dy, '#FFFFFF')
        cv.set(ex + 1, 9, '#2A1208'); cv.set(ex + 1, 8, '#2A1208')
    cv.set(7, 11, '#8F2A0A'); cv.set(8, 11, '#8F2A0A'); cv.set(6, 10, '#8F2A0A'); cv.set(9, 10, '#8F2A0A')
    cv.set(1, 6, '#FFE066'); cv.set(14, 3, '#FFE066'); cv.set(14, 8, '#FFB43A')
    cv.outline('#4A1405')
    return cv


TOTEMS = {'sakura': sakura, 'oni': oni, 'kitsune': kitsune, 'celestial': celestial, 'shadow': shadow, 'blaze': blaze}
