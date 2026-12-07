#!/usr/bin/env python3
"""Paints every wing texture + rune-circle texture for TEMPEST CLIENT (14 styles).

Wing texture layout (512x256): x = along the span (root on the left, tip on the right),
y = across the chord (leading edge on top, trailing edge at the bottom).

Three wing families:
  feather   - layered rows of feathers (void, storm, nature, frost, flame, angel, phoenix, crystal, galaxy)
  membrane  - bat/dragon wing: arm bone, finger bones, scalloped skin (devil, dragon, ender, wither)
  insect    - two-lobed veined wing (fairy)

Usage: python3 -I gen_textures.py <output textures/wings dir> [style ...]
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
ONLY = set(sys.argv[2:])
W, H = 512, 256
SS = 2  # supersampling factor

THEMES = {
    # base = root colour, mid = body, tip = outer colour, rim = bright outline, glow = outer halo
    "void": dict(kind="feather", base=(6, 1, 14), mid=(38, 8, 72), tip=(140, 52, 224), rim=(214, 110, 255),
                 glow=(140, 40, 255), profile="blade", tipfade=0.0, rimk=0.42, bend=0.05,
                 tints=((120, 30, 230), (20, 150, 255), 0.55), detail="stars", ring="pent"),
    "storm": dict(kind="feather", base=(14, 24, 96), mid=(70, 100, 232), tip=(190, 215, 255), rim=(242, 249, 255),
                  glow=(100, 135, 255), profile="blade", tipfade=0.15, bend=-0.04,
                  tints=((190, 210, 255), (30, 50, 170), 0.40), detail="lightning", ring="hex"),
    "nature": dict(kind="feather", base=(6, 52, 44), mid=(36, 168, 128), tip=(150, 246, 190), rim=(222, 255, 226),
                   glow=(70, 230, 150), profile="leaf", tipfade=0.05, bend=0.06, vein=True,
                   detail="pollen", ring="petal", ring_n=8),
    "frost": dict(kind="feather", base=(40, 98, 184), mid=(138, 204, 255), tip=(240, 250, 255), rim=(255, 255, 255),
                  glow=(140, 210, 255), profile="shard", tipfade=0.05, facet=True,
                  rows=[(17, 1.00, 0.13, 0.80), (15, 0.74, 0.12, 0.95), (13, 0.52, 0.11, 1.08), (11, 0.34, 0.10, 1.2)],
                  detail="frost", ring="snow"),
    "flame": dict(kind="feather", base=(150, 18, 0), mid=(250, 112, 8), tip=(255, 214, 80), rim=(255, 246, 184),
                  glow=(255, 140, 24), profile="flame", tipfade=0.55, bend=0.07,
                  tints=((255, 230, 90), (190, 20, 0), 0.50), detail="embers", ring="sun", ring_n=16),
    "angel": dict(kind="feather", base=(176, 160, 128), mid=(246, 240, 228), tip=(255, 255, 252), rim=(255, 226, 140),
                  glow=(255, 232, 160), profile="round", tipfade=0.0, rimk=0.55, bend=0.05,
                  rows=[(15, 1.00, 0.19, 0.80), (14, 0.80, 0.19, 0.95), (13, 0.60, 0.19, 1.05),
                        (12, 0.42, 0.18, 1.12), (10, 0.27, 0.17, 1.18)],
                  detail="dust", ring="halo"),
    "phoenix": dict(kind="feather", base=(110, 6, 6), mid=(232, 60, 18), tip=(255, 196, 56), rim=(255, 240, 170),
                    glow=(255, 110, 30), profile="blade", tipfade=0.20, bend=0.14,
                    rows=[(19, 1.00, 0.15, 0.80), (16, 0.76, 0.14, 0.95), (12, 0.52, 0.13, 1.08), (9, 0.32, 0.12, 1.2)],
                    tints=((255, 220, 80), (150, 0, 10), 0.45), detail="embers", ring="sun", ring_n=8),
    "crystal": dict(kind="feather", base=(24, 96, 150), mid=(86, 214, 240), tip=(255, 255, 255), rim=(255, 255, 255),
                    glow=(150, 230, 255), profile="shard", tipfade=0.0, facet=True,
                    alt=dict(base=(96, 20, 130), mid=(226, 104, 228), tip=(255, 232, 255)),
                    rows=[(14, 1.00, 0.14, 0.85), (12, 0.72, 0.13, 1.0), (10, 0.48, 0.12, 1.1), (8, 0.30, 0.11, 1.2)],
                    detail="sparkle", ring="diamond"),
    "galaxy": dict(kind="feather", base=(3, 3, 22), mid=(44, 18, 104), tip=(90, 200, 235), rim=(200, 235, 255),
                   glow=(110, 90, 255), profile="blade", tipfade=0.0, rimk=0.35, bend=0.08,
                   tints=((200, 60, 220), (30, 170, 255), 0.85), detail="stars", ring="orbit"),
    "devil": dict(kind="membrane", base=(22, 0, 6), mid=(104, 6, 22), tip=(214, 36, 28), rim=(255, 110, 50),
                  glow=(255, 36, 10), bone=(26, 6, 10), bone_hi=(150, 36, 30), vein=(255, 104, 24),
                  wrist=0.36, spikes=True, ring="pent_inv"),
    "dragon": dict(kind="membrane", base=(4, 36, 28), mid=(12, 104, 66), tip=(88, 214, 116), rim=(226, 255, 160),
                   glow=(60, 255, 120), bone=(120, 96, 28), bone_hi=(255, 214, 90), vein=(190, 255, 120),
                   wrist=0.40, spikes=True, scales=True, tips=[(0.965, 0.17), (0.93, 0.44), (0.82, 0.72), (0.64, 0.91), (0.40, 0.95)],
                   ring="serr"),
    "ender": dict(kind="membrane", base=(8, 0, 16), mid=(34, 10, 62), tip=(118, 30, 160), rim=(240, 120, 255),
                  glow=(200, 60, 255), bone=(14, 4, 24), bone_hi=(120, 40, 170), vein=(255, 80, 230),
                  wrist=0.34, spikes=True, scallop=0.38, ring="star8"),
    "wither": dict(kind="membrane", base=(18, 20, 26), mid=(48, 52, 62), tip=(104, 116, 136), rim=(150, 235, 255),
                   glow=(80, 200, 255), bone=(196, 194, 178), bone_hi=(250, 248, 232), vein=(110, 225, 255),
                   wrist=0.38, tattered=True, spikes=False, ring="triad"),
    "fairy": dict(kind="insect", base=(255, 150, 222), mid=(255, 206, 242), tip=(150, 232, 255), rim=(255, 255, 255),
                  glow=(255, 160, 235), ring="petal", ring_n=6),
}


def lerp(a, b, t):
    return a + (b - a) * t


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def col(c):
    return np.array(c, dtype=np.float32) / 255.0


def grad_color(theme, tau):
    base, mid, tip = col(theme["base"]), col(theme["mid"]), col(theme["tip"])
    t1 = np.clip(tau / 0.5, 0, 1)[..., None]
    t2 = np.clip((tau - 0.5) / 0.5, 0, 1)[..., None]
    c = base * (1 - t1) + mid * t1
    return c * (1 - t2) + tip * t2


def f32(img):
    return np.asarray(img, dtype=np.float32) / 255.0


def blur(arr2d, radius):
    img = Image.fromarray((np.clip(arr2d, 0, 1) * 255).astype(np.uint8), "L")
    return f32(img.filter(ImageFilter.GaussianBlur(radius)))


def over(acc, rgb, alpha, x0, y0):
    """Composite straight-colour (rgb, alpha) over the premultiplied accumulator at (x0, y0)."""
    h, w = alpha.shape
    ax0, ay0 = max(x0, 0), max(y0, 0)
    ax1, ay1 = min(x0 + w, acc.shape[1]), min(y0 + h, acc.shape[0])
    if ax1 <= ax0 or ay1 <= ay0:
        return
    sx, sy = ax0 - x0, ay0 - y0
    a = alpha[sy:sy + (ay1 - ay0), sx:sx + (ax1 - ax0)]
    c = rgb[sy:sy + (ay1 - ay0), sx:sx + (ax1 - ax0)]
    region = acc[ay0:ay1, ax0:ax1]
    region[..., :3] = c * a[..., None] + region[..., :3] * (1 - a[..., None])
    region[..., 3] = a + region[..., 3] * (1 - a)


def fbm(hp, wp, rng, base=6, octaves=5):
    """Smooth fractal value noise in 0..1."""
    out = np.zeros((hp, wp), np.float32)
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        n = base * 2 ** o
        rows = max(2, int(n * hp / wp)) + 1
        g = rng.random((rows, n + 1)).astype(np.float32)
        img = Image.fromarray((g * 255).astype(np.uint8), "L").resize((wp, hp), Image.BICUBIC)
        out += f32(img) * amp
        tot += amp
        amp *= 0.5
    out /= tot
    lo, hi = out.min(), out.max()
    return (out - lo) / max(hi - lo, 1e-6)


def bez(p0, p1, p2, n=24):
    t = np.linspace(0, 1, n)[:, None]
    p0, p1, p2 = np.array(p0, float), np.array(p1, float), np.array(p2, float)
    return [tuple(q) for q in (1 - t) ** 2 * p0 + 2 * (1 - t) * t * p1 + t ** 2 * p2]


def catmull(points, n=14):
    pts = [np.array(p, float) for p in points]
    out, cnt = [], len(pts)
    for i in range(cnt):
        p0, p1, p2, p3 = pts[(i - 1) % cnt], pts[i], pts[(i + 1) % cnt], pts[(i + 2) % cnt]
        for t in np.linspace(0, 1, n, endpoint=False):
            out.append(tuple(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
                                    + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3)))
    return out


def thick_line(dr, pts, w0, w1, fill=255):
    """Polyline whose width tapers from w0 to w1 (pixels), with round joints."""
    n = len(pts) - 1
    for i in range(n):
        w = max(1, int(lerp(w0, w1, i / max(n - 1, 1))))
        dr.line([pts[i], pts[i + 1]], fill=fill, width=w)
        r = w / 2
        dr.ellipse([pts[i][0] - r, pts[i][1] - r, pts[i][0] + r, pts[i][1] + r], fill=fill)


def finish(acc, size):
    acc = np.clip(acc, 0, 1)
    acc[..., :3] = np.minimum(acc[..., :3], acc[..., 3:4])
    img = Image.fromarray((acc * 255).astype(np.uint8), "RGBa")
    return img.resize(size, Image.LANCZOS).convert("RGBA")


def outer_halo(acc, theme):
    a = acc[..., 3]
    halo_a = np.clip(blur(a, 9 * SS) * 0.70, 0, 1) * (1 - a)
    glow_rgb = np.broadcast_to(col(theme["glow"]), acc.shape[:2] + (3,))
    acc[..., :3] += glow_rgb * halo_a[..., None]
    acc[..., 3] += halo_a


def shoulder_glow(acc, theme, y_frac):
    hp, wp = acc.shape[:2]
    ys, xs = np.mgrid[0:hp, 0:wp].astype(np.float32)
    rr = np.sqrt((xs / (0.12 * wp)) ** 2 + ((ys - y_frac * hp) / (0.22 * hp)) ** 2)
    glow = np.clip(1 - rr, 0, 1) ** 1.6 * 0.9
    over(acc, np.broadcast_to(col(theme["tip"]), (hp, wp, 3)).copy(), glow.astype(np.float32), 0, 0)


# ----------------------------------------------------------------------------------------------
# feather wings
# ----------------------------------------------------------------------------------------------
DEFAULT_ROWS = [(21, 1.00, 0.175, 0.78), (17, 0.72, 0.155, 0.95), (13, 0.48, 0.135, 1.10), (9, 0.30, 0.115, 1.22)]


def width_profile(profile, t, rng):
    if profile == "leaf":
        return np.sin(np.pi * t ** 0.8) ** 0.75
    if profile == "round":
        return np.clip(1 - t ** 4, 0, 1) ** 0.55 * smoothstep(0.0, 0.10, t) * 0.9
    if profile == "shard":
        return np.interp(t, [0, 0.10, 0.55, 1.0], [0.25, 0.85, 1.0, 0.0])
    if profile == "flame":
        return np.sin(np.pi * t ** 0.55) * (0.85 + 0.22 * np.sin(t * 15 + rng.uniform(0, 6.28))) * (1 - 0.3 * t)
    return np.sin(np.pi * t ** 0.55) * (1 - 0.25 * t)  # blade


def draw_feather(acc, th, bx, by, phi, length, wmax, rng, shade, kmix):
    hp, wp = acc.shape[:2]
    profile = th.get("profile", "blade")
    bend = th.get("bend", 0.0)
    ph = rng.uniform(0, 6.28)

    def off(t):
        o = bend * length * t ** 2
        if profile == "flame":
            o = o + 0.07 * length * np.sin(t * 9 + ph) * t
        return o

    d = np.array([math.sin(phi), math.cos(phi)])
    n = np.array([math.cos(phi), -math.sin(phi)])
    taus = np.linspace(0, 1, 64)
    widths = width_profile(profile, taus, rng) * wmax
    centre = np.array([bx, by])[None, :] + taus[:, None] * length * d[None, :] + off(taus)[:, None] * n[None, :]
    poly = np.concatenate([centre + n * widths[:, None] / 2, (centre - n * widths[:, None] / 2)[::-1]])
    x0, x1 = int(max(0, poly[:, 0].min() - 6)), int(min(wp, poly[:, 0].max() + 7))
    y0, y1 = int(max(0, poly[:, 1].min() - 6)), int(min(hp, poly[:, 1].max() + 7))
    if x1 <= x0 or y1 <= y0:
        return
    mask_img = Image.new("L", (x1 - x0, y1 - y0), 0)
    ImageDraw.Draw(mask_img).polygon([(float(px - x0), float(py - y0)) for px, py in poly], fill=255)
    mask = f32(mask_img)
    ys, xs = np.mgrid[y0:y1, x0:x1].astype(np.float32)
    tau = ((xs - bx) * d[0] + (ys - by) * d[1]) / length
    tau_c = np.clip(tau, 0, 1)
    lat = (xs - bx) * n[0] + (ys - by) * n[1] - off(tau_c)

    rgb = grad_color(th, tau_c)
    if th.get("alt") is not None and kmix > 0:
        rgb = rgb * (1 - kmix) + grad_color(th["alt"], tau_c) * kmix
    rgb = rgb * shade
    barb = 0.5 + 0.5 * np.sin((tau * length * 0.55 + np.abs(lat) * 1.1) * 0.9)
    rgb = rgb * (0.86 + 0.14 * barb)[..., None]
    rim_col = col(th["rim"])

    if th.get("facet"):  # two-tone crystal facets with a bright ridge
        side = smoothstep(-2.5 * SS, 2.5 * SS, lat)
        rgb = rgb * (0.70 + 0.55 * side)[..., None]
        ridge = np.exp(-(lat / (1.2 * SS)) ** 2) * (1 - smoothstep(0.85, 1.0, tau_c))
        rgb = rgb + rim_col * (0.55 * ridge)[..., None]
    else:
        shaft = np.exp(-(lat / (1.7 * SS)) ** 2) * (1 - smoothstep(0.80, 1.0, tau_c))
        rgb = rgb + rim_col * (0.50 * shaft)[..., None]
    if th.get("vein"):  # leaf side veins
        v = np.abs(((tau * length * 0.075 - np.abs(lat) * 0.16) % 1.0) - 0.5)
        vein = smoothstep(0.40, 0.5, v) * (1 - smoothstep(0.7, 1.0, tau_c)) * smoothstep(0.05, 0.2, tau_c)
        rgb = rgb + rim_col * (0.30 * vein)[..., None]

    blurred = f32(mask_img.filter(ImageFilter.GaussianBlur(2.6 * SS)))
    edge = np.clip(mask - blurred, 0, 1) * 2.2
    rgb = rgb + rim_col * (th.get("rimk", 0.75) * edge)[..., None]
    alpha = mask * (1.0 - th.get("tipfade", 0.0) * smoothstep(0.72, 1.0, tau_c))
    over(acc, np.clip(rgb, 0, 1), alpha.astype(np.float32), x0, y0)


def apply_tints(acc, th, rng):
    """Nebula / cloud / heat mottling inside the painted wing."""
    c1, c2, amt = th["tints"]
    hp, wp = acc.shape[:2]
    n1 = fbm(hp, wp, rng, 5, 5)
    n2 = fbm(hp, wp, rng, 7, 5)
    t1 = smoothstep(0.50, 0.85, n1)[..., None] * amt
    t2 = smoothstep(0.55, 0.90, n2)[..., None] * amt
    add = (col(c1) * t1 + col(c2) * t2) * 0.55
    acc[..., :3] += add * acc[..., 3:4]


def paint_details(acc, th, rng):
    hp, wp = acc.shape[:2]
    kind = th.get("detail")
    if not kind:
        return
    alpha_now = acc[..., 3].copy()
    detail = Image.new("RGBA", (wp, hp), (0, 0, 0, 0))
    dd = ImageDraw.Draw(detail)

    def sparkle(x, y, r, c):
        dd.line([(x - r, y), (x + r, y)], fill=c, width=SS)
        dd.line([(x, y - r), (x, y + r)], fill=c, width=SS)
        dd.ellipse([x - r * 0.25, y - r * 0.25, x + r * 0.25, y + r * 0.25], fill=c)

    if kind == "stars":
        for _ in range(190):
            x, y = rng.uniform(0.04, 0.97) * wp, rng.uniform(0.05, 0.95) * hp
            r = rng.uniform(0.8, 2.4) * SS
            dd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 225, 255, int(rng.uniform(150, 255))))
        for _ in range(16):
            sparkle(rng.uniform(0.05, 0.95) * wp, rng.uniform(0.08, 0.92) * hp, rng.uniform(5, 10) * SS, (255, 255, 255, 235))
    elif kind == "lightning":
        for _ in range(8):
            x, y = rng.uniform(0.1, 0.75) * wp, rng.uniform(0.08, 0.30) * hp
            pts = [(x, y)]
            ang = math.radians(rng.uniform(55, 105))
            for _s in range(rng.integers(7, 13)):
                ang += math.radians(rng.uniform(-40, 40))
                x += math.sin(ang) * rng.uniform(12, 26) * SS
                y += abs(math.cos(ang)) * rng.uniform(12, 26) * SS
                pts.append((x, y))
            dd.line(pts, fill=(240, 248, 255, 255), width=2 * SS)
    elif kind == "pollen":
        for _ in range(130):
            x, y = rng.uniform(0.05, 0.95) * wp, rng.uniform(0.08, 0.95) * hp
            r = rng.uniform(1.2, 3.0) * SS
            dd.ellipse([x - r, y - r, x + r, y + r], fill=(220, 255, 205, int(rng.uniform(120, 230))))
        for _ in range(9):  # tiny blossoms
            x, y = rng.uniform(0.1, 0.9) * wp, rng.uniform(0.15, 0.9) * hp
            for k in range(5):
                a = k / 5 * math.tau
                px, py = x + math.cos(a) * 4 * SS, y + math.sin(a) * 4 * SS
                dd.ellipse([px - 2.4 * SS, py - 2.4 * SS, px + 2.4 * SS, py + 2.4 * SS], fill=(255, 245, 190, 235))
            dd.ellipse([x - 1.8 * SS, y - 1.8 * SS, x + 1.8 * SS, y + 1.8 * SS], fill=(255, 190, 90, 255))
    elif kind == "frost":
        for _ in range(60):
            sparkle(rng.uniform(0.05, 0.96) * wp, rng.uniform(0.06, 0.95) * hp, rng.uniform(2, 6) * SS, (255, 255, 255, 230))
        for _ in range(7):  # six-armed snow stars
            x, y = rng.uniform(0.1, 0.9) * wp, rng.uniform(0.15, 0.9) * hp
            r = rng.uniform(7, 12) * SS
            for k in range(6):
                a = k / 6 * math.tau
                dd.line([(x, y), (x + math.cos(a) * r, y + math.sin(a) * r)], fill=(255, 255, 255, 240), width=SS)
    elif kind == "embers":
        for _ in range(150):
            x, y = rng.uniform(0.04, 0.97) * wp, rng.uniform(0.06, 0.95) * hp
            r = rng.uniform(1.0, 2.6) * SS
            c = (255, int(rng.uniform(170, 250)), int(rng.uniform(40, 120)), int(rng.uniform(170, 255)))
            dd.ellipse([x - r, y - r, x + r, y + r], fill=c)
    elif kind == "dust":
        for _ in range(150):
            x, y = rng.uniform(0.04, 0.97) * wp, rng.uniform(0.06, 0.95) * hp
            r = rng.uniform(1.0, 2.4) * SS
            dd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 226, 140, int(rng.uniform(150, 240))))
        for _ in range(10):
            sparkle(rng.uniform(0.05, 0.95) * wp, rng.uniform(0.1, 0.9) * hp, rng.uniform(5, 9) * SS, (255, 250, 220, 240))
    elif kind == "sparkle":
        for _ in range(30):
            sparkle(rng.uniform(0.05, 0.96) * wp, rng.uniform(0.06, 0.95) * hp, rng.uniform(3, 9) * SS, (255, 255, 255, 235))

    det = np.asarray(detail, dtype=np.float32) / 255.0
    det_a = det[..., 3]
    if kind == "lightning":
        halo = blur(det_a, 3.5 * SS)
        det[..., :3] = np.where(det_a[..., None] > 0.1, det[..., :3], np.array([0.55, 0.7, 1.0], np.float32))
        det_a = np.clip(det_a + halo * 0.55, 0, 1)
    det_a = det_a * (alpha_now > 0.15)
    over(acc, det[..., :3], det_a.astype(np.float32), 0, 0)


def make_feather_wing(name, th, seed):
    rng = np.random.default_rng(seed)
    wp, hp = W * SS, H * SS
    acc = np.zeros((hp, wp, 4), np.float32)

    def le(t):
        t = min(max(t, 0.0), 1.0)
        return hp * (0.15 - 0.09 * math.sin(math.pi * t * 0.85))

    rows = th.get("rows", DEFAULT_ROWS)
    for ri, (cnt, ls, ws, shade) in enumerate(rows):
        for k in range(cnt):
            t = (k + 0.5) / cnt
            xb = lerp(0.03, 0.80, t) * wp
            yb = le(xb / wp) + ri * 0.014 * hp
            phi = math.radians(lerp(6.0, 74.0, t ** 1.15) + rng.uniform(-2.5, 2.5))
            l_des = hp * 0.88 * ls * (0.55 + 0.45 * math.sin(math.pi * min(1.0, t * 1.05) ** 0.9))
            l_des *= rng.uniform(0.93, 1.05)
            max_x = (wp * 0.992 - xb) / max(math.sin(phi), 0.05)
            max_y = (hp * 0.985 - yb) / max(math.cos(phi), 0.05)
            length = min(l_des, max_x, max_y)
            if length < 12:
                continue
            draw_feather(acc, th, xb, yb, phi, length, length * ws * 1.35, rng,
                         shade * rng.uniform(0.93, 1.07), t)

    # leading-edge arm: a thick bright band along the top of the wing, with knuckle bumps
    arm = Image.new("L", (wp, hp), 0)
    dr = ImageDraw.Draw(arm)
    pts = [(x, le(x / wp)) for x in np.linspace(0, wp * 0.93, 64)]
    for i in range(len(pts) - 1):
        wdt = lerp(0.050, 0.022, i / (len(pts) - 1)) * hp
        dr.line([pts[i], pts[i + 1]], fill=255, width=max(2, int(wdt)))
    for kx in (0.22, 0.46, 0.68):
        cx, cy = kx * wp, le(kx)
        r = lerp(0.030, 0.020, kx) * hp
        dr.ellipse([cx - r, cy - r, cx + r, cy + r], fill=255)
    arm_a = f32(arm)
    xs = np.linspace(0, 1, wp, dtype=np.float32)[None, :].repeat(hp, 0)
    arm_rgb = grad_color(th, 0.55 + 0.45 * xs)
    arm_edge = np.clip(arm_a - blur(arm_a, 2.4 * SS), 0, 1) * 2.0
    arm_rgb = np.clip(arm_rgb + col(th["rim"]) * (0.65 * arm_edge)[..., None], 0, 1)
    over(acc, arm_rgb, arm_a, 0, 0)

    shoulder_glow(acc, th, le(0.0) / hp)
    if th.get("tints"):
        apply_tints(acc, th, rng)
    paint_details(acc, th, rng)
    outer_halo(acc, th)
    acc[:3 * SS, :, :] = 0
    return finish(acc, (W, H))


# ----------------------------------------------------------------------------------------------
# membrane (bat / dragon) wings
# ----------------------------------------------------------------------------------------------
def make_membrane_wing(name, th, seed):
    rng = np.random.default_rng(seed)
    wp, hp = W * SS, H * SS
    acc = np.zeros((hp, wp, 4), np.float32)
    P = lambda fx, fy: np.array([fx * wp, fy * hp])

    wx = th.get("wrist", 0.38)
    wrist = P(wx, 0.13)
    tips = [P(*t) for t in th.get("tips", [(0.965, 0.20), (0.92, 0.50), (0.78, 0.78), (0.56, 0.93)])]
    root_top = P(0.0, 0.13)
    root_bot = P(0.015, 0.66)
    pull = th.get("scallop", 0.30)

    outline = [tuple(P(wx * k / 10, 0.13 - 0.018 * math.sin(math.pi * k / 10))) for k in range(11)]
    outline += bez(wrist, (wrist + tips[0]) / 2 - np.array([0, 0.03 * hp]), tips[0], 26)
    chain = tips + [root_bot]
    for a, b in zip(chain[:-1], chain[1:]):
        mid = (a + b) / 2
        outline += bez(a, mid + (wrist - mid) * pull, b, 30)
    outline.append(tuple(root_top))
    mask_img = Image.new("L", (wp, hp), 0)
    ImageDraw.Draw(mask_img).polygon(outline, fill=255)
    mask = f32(mask_img)

    ys, xs = np.mgrid[0:hp, 0:wp].astype(np.float32)
    dx, dy = xs - wrist[0], ys - wrist[1]
    r = np.sqrt(dx * dx + dy * dy) / (0.62 * wp)
    ang = np.arctan2(dy, dx)
    noise = fbm(hp, wp, rng, 8, 4)

    # skin colour: dark near the bones, brighter and more saturated towards the scalloped edge
    tau = 0.12 + 0.80 * smoothstep(0.0, 1.0, r) * (0.75 + 0.5 * noise)
    rgb = grad_color(th, np.clip(tau, 0, 1))
    if th.get("scales"):
        u = xs / (13.0 * SS)
        v = ys / (10.5 * SS)
        uu = u + 0.5 * (np.floor(v) % 2)
        fx = (uu % 1.0) - 0.5
        fy = (v % 1.0) - 0.5
        dist = np.sqrt(fx * fx + (fy * 1.15) ** 2)
        edge = smoothstep(0.36, 0.52, dist)
        crescent = smoothstep(0.15, 0.42, dist) * (fy > 0)
        rgb = rgb * (1 - 0.45 * edge + 0.25 * crescent)[..., None]

    # radial veins between the finger bones
    vein_col = col(th["vein"])
    radial = 0.5 + 0.5 * np.cos(ang * 26 + 2.5 * noise)
    veins = smoothstep(0.90, 1.0, radial) * smoothstep(0.08, 0.35, r) * (0.45 + 0.55 * noise)
    ripple = smoothstep(0.94, 1.0, 0.5 + 0.5 * np.cos(r * 30 + 5 * noise)) * 0.5 * smoothstep(0.15, 0.5, r)
    vein_all = np.clip(veins + ripple * (1 - veins), 0, 1) * mask
    rgb = rgb + vein_col * (0.55 * vein_all)[..., None]
    rgb = rgb + vein_col * (0.45 * blur(vein_all, 3.2 * SS))[..., None]

    alpha = mask * 0.93
    if th.get("tattered"):  # the Wither wing is full of holes near its trailing edge
        holes = smoothstep(0.60, 0.66, fbm(hp, wp, rng, 10, 5) + 0.35 * smoothstep(0.5, 1.0, r))
        alpha = alpha * (1 - holes)
        mask_vis = mask * (1 - holes)
    else:
        mask_vis = mask

    rim_col = col(th["rim"])
    edge = np.clip(mask_vis - blur(mask_vis, 2.4 * SS), 0, 1) * 2.4
    rgb = rgb + rim_col * (0.75 * edge)[..., None]
    over(acc, np.clip(rgb, 0, 1), alpha.astype(np.float32), 0, 0)

    # bones: arm, finger bones, knuckles, spikes and claws
    bones = Image.new("L", (wp, hp), 0)
    hi = Image.new("L", (wp, hp), 0)
    bd, hd = ImageDraw.Draw(bones), ImageDraw.Draw(hi)
    arm_pts = [tuple(P(wx * k / 16, 0.13 - 0.018 * math.sin(math.pi * k / 16))) for k in range(17)]
    thick_line(bd, arm_pts, 0.062 * hp, 0.040 * hp)
    thick_line(hd, arm_pts, 0.020 * hp, 0.012 * hp)
    for i, tip in enumerate(tips):
        mid = (wrist + tip) / 2 + np.array([0, 0.035 * hp])
        curve = bez(wrist, mid, tip, 30)
        thick_line(bd, curve, 0.040 * hp, 0.011 * hp)
        thick_line(hd, curve, 0.012 * hp, 0.004 * hp)
        for kk in (0.55,):  # joint knuckle
            cx, cy = curve[int(kk * 29)]
            rr = 0.016 * hp
            bd.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=255)
        # fingertip claw
        tx, ty = curve[-1]
        dxy = np.array(curve[-1]) - np.array(curve[-4])
        dxy = dxy / (np.linalg.norm(dxy) + 1e-6)
        nxy = np.array([-dxy[1], dxy[0]])
        base = np.array([tx, ty])
        bd.polygon([tuple(base + nxy * 5 * SS), tuple(base + dxy * 14 * SS + nxy * 2 * SS), tuple(base - nxy * 5 * SS)], fill=255)
    rw = 0.034 * hp  # wrist knob
    bd.ellipse([wrist[0] - rw, wrist[1] - rw, wrist[0] + rw, wrist[1] + rw], fill=255)
    hd.ellipse([wrist[0] - rw * 0.4, wrist[1] - rw * 0.4, wrist[0] + rw * 0.4, wrist[1] + rw * 0.4], fill=255)
    # thumb claw (curved horn on the wrist)
    claw = bez(wrist + np.array([0, -rw * 0.4]), wrist + np.array([12 * SS, -30 * SS]), wrist + np.array([30 * SS, -34 * SS]), 18)
    thick_line(bd, claw, 0.034 * hp, 0.004 * hp)
    thick_line(hd, claw, 0.010 * hp, 0.002 * hp)
    if th.get("spikes"):  # row of spikes along the forearm
        for k in range(1, 7):
            fx = wx * k / 7.2
            fy = 0.13 - 0.018 * math.sin(math.pi * fx / wx)
            sx, sy = fx * wp, (fy - 0.02) * hp
            h_sp = (14 + 6 * math.sin(k * 1.3)) * SS * (1.0 - 0.07 * k)
            bd.polygon([(sx - 5 * SS, sy + 3 * SS), (sx + 4 * SS, sy - h_sp), (sx + 8 * SS, sy + 3 * SS)], fill=255)
            hd.line([(sx + 1 * SS, sy), (sx + 4 * SS, sy - h_sp * 0.8)], fill=255, width=SS)
    bones_a = f32(bones)
    hi_a = f32(hi)
    shadow = np.clip(blur(bones_a, 3.0 * SS) * 1.6, 0, 1) * (1 - bones_a)
    over(acc, np.zeros((hp, wp, 3), np.float32), (shadow * 0.8).astype(np.float32), 0, 0)
    bone_col, bone_hi = col(th["bone"]), col(th["bone_hi"])
    b_rgb = np.broadcast_to(bone_col, (hp, wp, 3)) * (0.85 + 0.3 * noise[..., None])
    b_rgb = b_rgb * (1 - hi_a[..., None]) + bone_hi * hi_a[..., None]
    b_edge = np.clip(bones_a - blur(bones_a, 2.0 * SS), 0, 1) * 2.0
    b_rgb = np.clip(b_rgb + rim_col * (0.45 * b_edge)[..., None], 0, 1)
    over(acc, b_rgb.astype(np.float32), bones_a, 0, 0)

    shoulder_glow(acc, th, 0.13)
    outer_halo(acc, th)
    acc[:3 * SS, :, :] = 0
    return finish(acc, (W, H))


# ----------------------------------------------------------------------------------------------
# insect (fairy) wings
# ----------------------------------------------------------------------------------------------
def make_insect_wing(name, th, seed):
    rng = np.random.default_rng(seed)
    wp, hp = W * SS, H * SS
    acc = np.zeros((hp, wp, 4), np.float32)
    P = lambda fx, fy: (fx * wp, fy * hp)
    root = P(0.0, 0.30)

    fore = catmull([P(0.0, 0.14), P(0.30, 0.05), P(0.66, 0.06), P(0.97, 0.20), P(0.86, 0.40),
                    P(0.55, 0.50), P(0.22, 0.50), P(0.0, 0.42)])
    hind = catmull([P(0.0, 0.46), P(0.30, 0.52), P(0.62, 0.60), P(0.80, 0.82), P(0.62, 0.97),
                    P(0.30, 0.92), P(0.08, 0.76)])
    ys, xs = np.mgrid[0:hp, 0:wp].astype(np.float32)
    noise = fbm(hp, wp, rng, 6, 4)
    rim_col = col(th["rim"])
    for lobe, boost in ((fore, 1.0), (hind, 0.85)):
        m_img = Image.new("L", (wp, hp), 0)
        ImageDraw.Draw(m_img).polygon(lobe, fill=255)
        m = f32(m_img)
        # iridescent colour bands
        t = (xs / wp) * 0.9 + (ys / hp) * 0.4 + 0.45 * noise
        irid = 0.5 + 0.5 * np.cos(math.tau * (t[..., None] * 1.1 + np.array([0.0, 0.33, 0.67], np.float32)))
        base = grad_color(th, np.clip(xs / wp, 0, 1))
        rgb = np.clip(base * 0.55 + irid * 0.55, 0, 1)
        edge = np.clip(m - blur(m, 3.0 * SS), 0, 1) * 2.4
        inner = smoothstep(0.0, 0.5, blur(m, 14 * SS))  # more opaque towards the middle
        alpha = m * (0.50 + 0.30 * inner) * boost
        rgb = rgb + rim_col * (0.8 * edge)[..., None]
        over(acc, np.clip(rgb, 0, 1), np.clip(alpha + edge * 0.4 * m, 0, 1).astype(np.float32), 0, 0)
        # veins radiating from the root
        v_img = Image.new("L", (wp, hp), 0)
        vd = ImageDraw.Draw(v_img)
        poly = np.array(lobe)
        for k in range(0, len(poly), 3):
            tip = poly[k]
            mid = (np.array(root) + tip) / 2 + np.array([0, 0.03 * hp * math.sin(k)])
            vd.line(bez(root, mid, tip, 22), fill=255, width=SS + (1 if k % 6 == 0 else 0))
        for rr in (0.30, 0.55, 0.78):  # cross veins
            vd.arc([root[0] - rr * wp, root[1] - rr * wp * 0.55, root[0] + rr * wp, root[1] + rr * wp * 0.55],
                   start=-70, end=70, fill=255, width=SS)
        v = f32(v_img) * m
        over(acc, np.broadcast_to(rim_col, (hp, wp, 3)).copy(), (v * 0.55).astype(np.float32), 0, 0)
        # sparkles along the border
        dots = Image.new("L", (wp, hp), 0)
        dd = ImageDraw.Draw(dots)
        for k in range(0, len(poly), 5):
            x, y = poly[k]
            rr = 2.0 * SS
            dd.ellipse([x - rr, y - rr, x + rr, y + rr], fill=255)
        over(acc, np.ones((hp, wp, 3), np.float32), f32(dots) * 0.9, 0, 0)

    # thin body-side spar along the top
    arm = Image.new("L", (wp, hp), 0)
    ad = ImageDraw.Draw(arm)
    thick_line(ad, [P(0.0, 0.15), P(0.25, 0.085), P(0.6, 0.075), P(0.9, 0.17)], 0.028 * hp, 0.010 * hp)
    arm_a = f32(arm)
    over(acc, np.broadcast_to(rim_col, (hp, wp, 3)).copy(), arm_a * 0.9, 0, 0)
    shoulder_glow(acc, th, 0.28)
    outer_halo(acc, th)
    acc[:3 * SS, :, :] = 0
    return finish(acc, (W, H))


# ----------------------------------------------------------------------------------------------
# rune circles on the ground
# ----------------------------------------------------------------------------------------------
def make_ring(name, th, seed):
    rng = np.random.default_rng(seed + 99)
    size = 512
    sp = size * SS
    cx = cy = sp / 2
    R = sp * 0.46
    acc = np.zeros((sp, sp, 4), np.float32)
    ys, xs = np.mgrid[0:sp, 0:sp].astype(np.float32)
    rad = np.sqrt((xs - cx) ** 2 + (ys - cy) ** 2) / R
    glow, tip, rim = col(th["glow"]), col(th["tip"]), col(th["rim"])
    kind = th.get("ring", "pent")
    dark_disc = name in ("void", "devil", "ender", "wither", "galaxy")

    if dark_disc:
        disc = (1 - smoothstep(0.90, 1.02, rad)) * 0.86
        over(acc, np.zeros((sp, sp, 3), np.float32), disc.astype(np.float32), 0, 0)
    else:
        soft = (1 - smoothstep(0.0, 1.0, rad)) * 0.16
        over(acc, np.broadcast_to(glow, (sp, sp, 3)).copy(), soft.astype(np.float32), 0, 0)

    lines = Image.new("L", (sp, sp), 0)
    ld = ImageDraw.Draw(lines)

    def pol(r, a):
        return (cx + math.cos(a) * r * R, cy + math.sin(a) * r * R)

    def ring(r, w):
        rr = r * R
        ld.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], outline=255, width=int(w * SS))

    def poly_line(pts, w=2):
        ld.line(pts + [pts[0]], fill=255, width=int(w * SS))

    def star(n, step, r, rot, w=2):
        pts = [pol(r, rot + math.tau * k * step / n) for k in range(n)]
        poly_line(pts, w)

    ring(0.96, 4)
    ring(0.80, 2)
    for i in range(72):  # tick marks between the two outer rings
        a = i / 72 * math.tau
        r0, r1 = (0.80, 0.90) if i % 3 else (0.80, 0.95)
        ld.line([pol(r0, a), pol(r1, a)], fill=255, width=2 * SS)
    for i in range(36):  # rune-like strokes in the outer band
        a = i / 36 * math.tau + math.radians(2.5)
        pts = []
        for _ in range(rng.integers(3, 5)):
            aa = a + math.radians(rng.uniform(-2.6, 2.6))
            pts.append(pol(0.88 + rng.uniform(-0.045, 0.045), aa))
        ld.line(pts, fill=255, width=2 * SS)

    up = -math.pi / 2
    if kind in ("pent", "pent_inv"):
        rot = up if kind == "pent" else -up
        star(5, 2, 0.80, rot)
        ring(0.58, 3)
        poly_line([pol(0.58, rot + math.tau * k / 3) for k in range(3)])
        ring(0.20, 2)
    elif kind == "hex":
        for rot in (up, up + math.pi):
            poly_line([pol(0.80, rot + math.tau * k / 3) for k in range(3)])
        ring(0.46, 3)
        poly_line([pol(0.46, up + math.tau * k / 6) for k in range(6)])
        ring(0.16, 2)
    elif kind == "petal":
        n = th.get("ring_n", 8)
        for k in range(n):
            a = k / n * math.tau + up
            c = pol(0.44, a)
            rr = 0.34 * R
            ld.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], outline=255, width=2 * SS)
        ring(0.14, 2)
        ring(0.60, 2)
    elif kind == "snow":
        for k in range(6):
            a = k / 6 * math.tau + up
            ld.line([pol(0.0, a), pol(0.78, a)], fill=255, width=3 * SS)
            for rr_, ln in ((0.30, 0.16), (0.50, 0.20), (0.66, 0.12)):
                for sgn in (-1, 1):
                    p = pol(rr_, a)
                    q = pol(rr_ + ln, a + sgn * 0.42)
                    ld.line([p, (q[0], q[1])], fill=255, width=2 * SS)
        ring(0.30, 2)
    elif kind == "sun":
        n = th.get("ring_n", 16)
        for k in range(n):
            a = k / n * math.tau
            w = math.tau / n * 0.30
            r_out = 0.78 if k % 2 == 0 else 0.66
            ld.polygon([pol(0.46, a - w), pol(r_out, a), pol(0.46, a + w)], outline=255, fill=None)
        ring(0.46, 3)
        ring(0.24, 2)
        star(8, 3, 0.24, 0, 2)
    elif kind == "serr":
        n = 28
        pts = []
        for k in range(n * 2):
            a = k / (n * 2) * math.tau
            pts.append(pol(0.78 if k % 2 == 0 else 0.62, a))
        poly_line(pts, 2)
        for k in range(12):  # ring of overlapping dragon scales
            a = k / 12 * math.tau
            c = pol(0.44, a)
            rr = 0.17 * R
            deg = math.degrees(a)
            ld.arc([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], start=deg - 90, end=deg + 90, fill=255, width=2 * SS)
        ring(0.30, 2)
        ring(0.12, 2)
    elif kind == "star8":
        star(8, 3, 0.80, up)
        star(8, 1, 0.58, up + math.pi / 8)
        ring(0.30, 3)
        ring(0.10, 2)
    elif kind == "triad":
        poly_line([pol(0.58, up + math.tau * k / 3) for k in range(3)], 3)
        for k in range(3):
            c = pol(0.58, up + math.tau * k / 3)
            rr = 0.15 * R
            ld.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], outline=255, width=2 * SS)
            ld.line([pol(0.0, up + math.tau * k / 3), pol(0.43, up + math.tau * k / 3)], fill=255, width=2 * SS)
        ring(0.30, 2)
        star(6, 1, 0.78, up, 2)
    elif kind == "halo":
        ring(0.62, 3)
        ring(0.50, 2)
        for k in range(12):
            a = k / 12 * math.tau
            c = pol(0.56, a)
            r = 7 * SS
            ld.line([(c[0] - r, c[1]), (c[0] + r, c[1])], fill=255, width=SS)
            ld.line([(c[0], c[1] - r), (c[0], c[1] + r)], fill=255, width=SS)
        star(12, 5, 0.78, up, 2)
        ring(0.26, 2)
    elif kind == "diamond":
        for k, r in enumerate((0.78, 0.60, 0.44)):
            poly_line([pol(r, up + math.pi / 4 * k * 0.5 + math.tau * j / 4) for j in range(4)], 3)
        ring(0.62, 2)
        ring(0.12, 2)
    elif kind == "orbit":
        for k in range(3):
            rot = k * math.pi / 3
            pts = []
            for j in range(120):
                a = j / 120 * math.tau
                ex, ey = math.cos(a) * 0.76, math.sin(a) * 0.30
                pts.append((cx + (ex * math.cos(rot) - ey * math.sin(rot)) * R, cy + (ex * math.sin(rot) + ey * math.cos(rot)) * R))
            poly_line(pts, 2)
            a = rng.uniform(0, math.tau)
            ex, ey = math.cos(a) * 0.76, math.sin(a) * 0.30
            px, py = cx + (ex * math.cos(rot) - ey * math.sin(rot)) * R, cy + (ex * math.sin(rot) + ey * math.cos(rot)) * R
            rr = 8 * SS
            ld.ellipse([px - rr, py - rr, px + rr, py + rr], fill=255)
        ring(0.14, 3)

    line_a = f32(lines)
    halo = blur(line_a, 7 * SS)
    halo2 = blur(line_a, 2.5 * SS)
    over(acc, np.broadcast_to(glow, (sp, sp, 3)).copy(), np.clip(halo * 1.3, 0, 1).astype(np.float32), 0, 0)
    over(acc, np.broadcast_to(tip, (sp, sp, 3)).copy(), np.clip(halo2 * 0.9, 0, 1).astype(np.float32), 0, 0)
    over(acc, np.broadcast_to(rim, (sp, sp, 3)).copy(), line_a, 0, 0)

    fade = 1 - smoothstep(1.02, 1.18, rad)  # never show the square border
    acc *= fade[..., None].astype(np.float32)
    return finish(acc, (size, size))


MAKERS = {"feather": make_feather_wing, "membrane": make_membrane_wing, "insect": make_insect_wing}


def main():
    os.makedirs(OUT, exist_ok=True)
    for i, (name, th) in enumerate(THEMES.items()):
        if ONLY and name not in ONLY:
            continue
        MAKERS[th["kind"]](name, th, 1000 + i).save(os.path.join(OUT, f"{name}.png"), optimize=True)
        make_ring(name, th, 2000 + i).save(os.path.join(OUT, f"{name}_circle.png"), optimize=True)
        print("wrote", name)


if __name__ == "__main__":
    main()
