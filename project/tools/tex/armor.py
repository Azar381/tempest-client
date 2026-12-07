"""Armor: 16x16 item icons and the 64x32 worn-armor layer textures, for 4 looks x 6 materials."""
import random
from common import Canvas, rgb, mix, lighten, darken
from melee import MATS

ARMOR_MATS = ['iron', 'golden', 'diamond', 'netherite', 'chainmail', 'copper']
# file name of the worn texture (golden armor's equipment asset is called "gold")
LAYER_NAME = {'golden': 'gold'}
CHAIN = ('#B8BBC2', '#8D9097', '#5F6269', '#24262B')

LOOKS = {
    'knight':  dict(trim='#F0D58A', accent='#D8434B', glow=None,      dark=0.0,  tint=None),
    'samurai': dict(trim='#E8B93A', accent='#C42433', glow=None,      dark=0.12, tint='#3A1418'),
    'neon':    dict(trim='#35F2FF', accent='#FF3DDC', glow='#35F2FF', dark=0.50, tint='#0A1022'),
    'shadow':  dict(trim='#7A4FB8', accent='#FF2A55', glow='#B04CFF', dark=0.62, tint='#120A1C'),
}


def pal(mat, look):
    hi, base, sh, ol = CHAIN if mat == 'chainmail' else MATS[mat]
    L = LOOKS[look]
    if L['tint']:
        k = L['dark']
        hi, base, sh, ol = (mix(c, L['tint'], k) for c in (hi, base, sh, ol))
    return dict(hi=hi, base=base, sh=sh, ol=ol, trim=L['trim'], accent=L['accent'], glow=L['glow'])


# ------------------------------------------------------------------ item icons
def R(m, x0, y0, x1, y1):
    for y in range(y0, y1):
        for x in range(x0, x1):
            m.add((x, y))


def mask_helmet():
    m = set()
    R(m, 3, 2, 13, 3)
    R(m, 2, 3, 14, 13)
    for p in ((2, 3), (13, 3), (2, 12), (13, 12)):
        pass
    R(m, 5, 8, 11, 13)
    m -= {(x, y) for x in range(5, 11) for y in range(8, 13)}
    return m


def mask_chest():
    m = set()
    R(m, 3, 2, 13, 14)
    R(m, 0, 3, 4, 11)
    R(m, 12, 3, 16, 11)
    m -= {(x, y) for x in range(6, 10) for y in range(2, 4)}
    return m


def mask_legs():
    m = set()
    R(m, 3, 2, 13, 6)
    R(m, 3, 6, 7, 14)
    R(m, 9, 6, 13, 14)
    return m


def mask_boots():
    m = set()
    R(m, 2, 7, 7, 13)
    R(m, 1, 10, 7, 13)
    R(m, 9, 7, 14, 13)
    R(m, 9, 10, 15, 13)
    return m


class _S(set):
    def add_rect(self, *a):
        R(self, *a)


def icon(slot, mat, look):
    P = pal(mat, look)
    m = {'helmet': mask_helmet, 'chestplate': mask_chest, 'leggings': mask_legs, 'boots': mask_boots}[slot]()
    # redo masks as plain sets with a helper (R expects .add)
    cv = Canvas()
    xs = [x for x, y in m]
    for (x, y) in m:
        up = (x, y - 1) not in m
        left = (x - 1, y) not in m
        right = (x + 1, y) not in m
        down = (x, y + 1) not in m
        c = P['base']
        if up or left:
            c = P['hi']
        if down or right:
            c = P['sh']
        if (up and right) or (left and down):
            c = P['base']
        cv.set(x, y, c)
    if mat == 'chainmail':
        for (x, y) in m:
            if (x + y) % 2 == 0 and cv.get(x, y)[:3] == tuple(rgb(P['base'])):
                cv.set(x, y, P['sh'])
    decorate(cv, slot, look, P, m)
    cv.outline(P['ol'])
    return cv


def decorate(cv, slot, look, P, m):
    t, a, g = P['trim'], P['accent'], P['glow']
    if look == 'knight':
        if slot == 'helmet':
            for y in range(0, 3):
                cv.set(8, y, a)
            cv.set(7, 1, a); cv.set(9, 1, a) if False else None
            cv.set(9, 2, mix(a, '#FFFFFF', 0.3)); cv.set(7, 2, a)
            for x in range(5, 11):
                cv.set(x, 8, '#1B1B22')
            cv.set(8, 9, '#1B1B22') if False else None
        elif slot == 'chestplate':
            for y in range(5, 11):
                cv.set(8, y, a)
            for x in range(6, 11):
                cv.set(x, 7, a)
            for x in range(3, 13):
                cv.set(x, 13, t)
        elif slot == 'leggings':
            for x in range(3, 13):
                cv.set(x, 5, t)
        else:
            for x in (2, 3, 4, 5, 6, 9, 10, 11, 12, 13):
                cv.set(x, 12, t)
    elif look == 'samurai':
        if slot == 'helmet':
            for (x, y) in ((3, 1), (2, 0), (12, 1), (13, 0), (7, 1), (8, 1), (7, 0), (8, 0)):
                cv.set(x, y, t)
            for x in range(5, 11):
                cv.set(x, 8, '#1B1B22')
            for x in range(3, 13):
                cv.set(x, 5, a) if x not in (7, 8) else None
        elif slot == 'chestplate':
            for y in (5, 8, 11):
                for x in range(4, 12):
                    cv.set(x, y, a)
            for x in range(3, 13):
                cv.set(x, 2, t) if (x, 2) in m else None
        elif slot == 'leggings':
            for y in (4, 8, 11):
                for x in list(range(3, 7)) + list(range(9, 13)):
                    if (x, y) in m:
                        cv.set(x, y, a)
        else:
            for x in (3, 4, 5, 10, 11, 12):
                cv.set(x, 9, a)
    elif look == 'neon':
        for (x, y) in m:
            if ((x - 1, y) not in m or (x, y - 1) not in m) and (x + y) % 2 == 0:
                cv.set(x, y, g)
        if slot == 'helmet':
            for x in range(5, 11):
                cv.set(x, 8, g)
        elif slot == 'chestplate':
            cv.set(8, 7, a); cv.set(7, 7, g); cv.set(9, 7, g); cv.set(8, 6, g); cv.set(8, 8, g)
        elif slot == 'leggings':
            for y in range(7, 13):
                cv.set(5, y, g); cv.set(10, y, g)
        else:
            for x in (3, 4, 5, 10, 11, 12):
                cv.set(x, 11, g)
    else:  # shadow
        for (x, y) in m:
            if (x * 3 + y * 5) % 7 == 0:
                cv.set(x, y, mix(P['sh'], g, 0.35))
        if slot == 'helmet':
            cv.set(6, 9, a); cv.set(9, 9, a); cv.set(6, 10, a); cv.set(9, 10, a)
        elif slot == 'chestplate':
            for i in range(5):
                cv.set(7 + (i % 2), 5 + i, g)
        elif slot == 'leggings':
            for i in range(6):
                cv.set(5, 7 + i, g) if i % 2 == 0 else None
        else:
            cv.set(3, 11, a); cv.set(12, 11, a)


# ------------------------------------------------------------------ worn layers (64x32)
HEAD = dict(top=(8, 0, 8, 8), bottom=(16, 0, 8, 8), right=(0, 8, 8, 8), front=(8, 8, 8, 8), left=(16, 8, 8, 8), back=(24, 8, 8, 8))
TORSO = dict(top=(20, 16, 8, 4), bottom=(28, 16, 8, 4), right=(16, 20, 4, 12), front=(20, 20, 8, 12), left=(28, 20, 4, 12), back=(32, 20, 8, 12))
ARM = dict(top=(44, 16, 4, 4), bottom=(48, 16, 4, 4), right=(40, 20, 4, 12), front=(44, 20, 4, 12), left=(48, 20, 4, 12), back=(52, 20, 4, 12))
LEG = dict(top=(4, 16, 4, 4), bottom=(8, 16, 4, 4), right=(0, 20, 4, 12), front=(4, 20, 4, 12), left=(8, 20, 4, 12), back=(12, 20, 4, 12))


def face(cv, rect, P, look, part, name, mat, y_from=0, belt=False):
    x0, y0, w, h = rect
    rnd = random.Random(hash((x0, y0, mat, look)) & 0xFFFF)
    for ly in range(y_from, h):
        for lx in range(w):
            x, y = x0 + lx, y0 + ly
            edge_t, edge_b = ly == y_from, ly == h - 1
            edge_l, edge_r = lx == 0, lx == w - 1
            c = P['base']
            if edge_t or edge_l:
                c = P['hi']
            if edge_b or edge_r:
                c = P['sh']
            if (lx + ly) % 5 == 0 and not (edge_t or edge_b or edge_l or edge_r):
                c = mix(c, P['sh'], 0.18)
            if mat == 'chainmail' and (lx + ly) % 2 == 0:
                c = mix(c, P['sh'], 0.45)
            # --- per-look decoration
            if look == 'knight':
                if (edge_t or edge_b) and part in ('torso', 'arm') and name in ('front', 'back'):
                    c = P['trim']
                if part == 'head' and name == 'front' and ly in (3, 4):
                    c = '#14141A'
                if part == 'torso' and name == 'front' and (lx in (3, 4) and 3 <= ly <= 8 or ly == 5 and 1 <= lx <= 6):
                    c = P['accent']
                if (lx, ly) in ((1, 1), (w - 2, 1)) and w > 4:
                    c = lighten(P['base'], 0.5)
            elif look == 'samurai':
                if name in ('front', 'back', 'left', 'right') and ly % 3 == 2 and part != 'head':
                    c = P['accent']
                if part == 'head' and name == 'front':
                    if ly in (3, 4):
                        c = '#14141A'
                    if ly == 1 and 2 <= lx <= 5:
                        c = P['trim']
                if part == 'head' and name in ('left', 'right', 'back') and ly == 5:
                    c = P['accent']
                if (edge_t) and part in ('torso', 'arm'):
                    c = P['trim']
            elif look == 'neon':
                if edge_t or edge_l or edge_r or edge_b:
                    c = P['glow'] if (lx + ly) % 2 == 0 else mix(P['glow'], P['base'], 0.55)
                if part == 'head' and name == 'front' and ly in (3, 4):
                    c = P['glow']
                if part == 'torso' and name == 'front' and (lx, ly) in ((3, 4), (4, 4), (3, 5), (4, 5)):
                    c = P['accent']
                if lx % 4 == 2 and ly % 3 != 1 and name in ('front', 'back') and part != 'head':
                    c = mix(P['glow'], P['base'], 0.4)
            else:
                if (lx * 3 + ly * 5) % 9 == 0:
                    c = mix(P['sh'], P['glow'], 0.35)
                if part == 'head' and name == 'front' and ly in (3, 4) and lx in (1, 2, 5, 6):
                    c = P['accent']
                if part == 'torso' and name == 'front' and lx in (3, 4) and 2 <= ly <= 9 and (ly % 2 == 0):
                    c = mix(P['accent'], P['glow'], 0.4)
                if edge_t or edge_l:
                    c = mix(c, P['glow'], 0.25)
            if belt and part == 'torso' and ly >= h - 3:
                c = P['trim'] if ly == h - 3 else mix(P['sh'], '#000000', 0.2)
            cv.set(x, y, c)


def layers(mat, look):
    """-> (humanoid Canvas, humanoid_leggings Canvas), each 64x32."""
    P = pal(mat, look)
    outer = Canvas(64, 32)
    for name, r in HEAD.items():
        face(outer, r, P, look, 'head', name, mat)
    for name, r in TORSO.items():
        face(outer, r, P, look, 'torso', name, mat)
    for name, r in ARM.items():
        face(outer, r, P, look, 'arm', name, mat)
    for name, r in LEG.items():
        x0, y0, w, h = r
        if name in ('top', 'bottom'):
            continue
        face(outer, r, P, look, 'boot', name, mat, y_from=h - 5)
        for lx in range(w):   # sole
            outer.set(x0 + lx, y0 + h - 1, mix(P['ol'], P['sh'], 0.4))
    inner = Canvas(64, 32)
    for name, r in LEG.items():
        face(inner, r, P, look, 'leg', name, mat)
        if name in ('right', 'front', 'left', 'back'):
            x0, y0, w, h = r
            for lx in range(w):
                inner.set(x0 + lx, y0, P['trim'])
    for name, r in TORSO.items():
        face(inner, r, P, look, 'torso', name, mat, belt=True)
        x0, y0, w, h = r
        if name in ('right', 'front', 'left', 'back'):
            for ly in range(0, h - 3):   # leggings only cover the hips
                for lx in range(w):
                    inner.a[y0 + ly, x0 + lx] = (0, 0, 0, 0)
    return outer, inner
