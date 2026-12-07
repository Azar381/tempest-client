#!/usr/bin/env python3
"""Paints the part textures for the articulated TEMPEST CLIENT rigs (anime cel-shaded).

  <id>.png        feather styles : ONE feather, 128x512, root at the top, tip at the bottom
                  membrane styles: ONE skin panel, 256x256, wrist at the top, trailing edge at the bottom,
                                   finger bones on the left/right edge
  <id>_arm.png    membrane styles: bone strip, 256x32 (length along x)
  aura.png        shared burst/aura sprite (white, tinted at runtime)

Usage: python3 -I gen_parts.py <output textures/wings dir> [id ...]
(fairy.png and the *_circle.png rune rings still come from gen_textures.py)
"""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
ONLY = set(sys.argv[2:])
SS = 2

FEATHERS = {
    "void": dict(base=(10, 2, 26), mid=(58, 14, 110), tip=(172, 72, 255), rim=(226, 140, 255), prof="blade",
                 splits=2, detail="stars", accent=(255, 90, 255), cool=(70, 210, 255)),
    "storm": dict(base=(16, 28, 100), mid=(72, 106, 238), tip=(208, 226, 255), rim=(246, 251, 255), prof="blade",
                  splits=2, detail="lightning", accent=(255, 255, 255)),
    "nature": dict(base=(8, 62, 46), mid=(42, 180, 128), tip=(176, 252, 192), rim=(232, 255, 232), prof="leaf",
                   splits=0, detail="leaf", accent=(255, 246, 150)),
    "frost": dict(base=(46, 106, 192), mid=(142, 208, 255), tip=(246, 252, 255), rim=(255, 255, 255), prof="shard",
                  splits=0, detail="facet", accent=(255, 255, 255)),
    "flame": dict(base=(150, 18, 0), mid=(252, 118, 10), tip=(255, 222, 92), rim=(255, 248, 192), prof="flame",
                  splits=0, detail="flame", accent=(255, 240, 150)),
    "angel": dict(base=(192, 174, 142), mid=(249, 243, 232), tip=(255, 255, 255), rim=(255, 228, 142), prof="round",
                  splits=0, detail="angel", accent=(255, 214, 110)),
    "phoenix": dict(base=(122, 8, 8), mid=(238, 68, 18), tip=(255, 204, 62), rim=(255, 242, 172), prof="blade",
                    splits=2, detail="flame", accent=(255, 230, 120)),
    "crystal": dict(base=(26, 102, 158), mid=(92, 218, 243), tip=(255, 255, 255), rim=(255, 255, 255), prof="shard",
                    splits=0, detail="facet", accent=(255, 255, 255), alt=(226, 104, 228)),
    "galaxy": dict(base=(4, 4, 28), mid=(50, 22, 114), tip=(98, 208, 240), rim=(206, 240, 255), prof="blade",
                   splits=2, detail="nebula", accent=(255, 120, 230), cool=(60, 190, 255)),
}

MEMBRANES = {
    "devil": dict(base=(26, 1, 8), mid=(112, 8, 24), tip=(222, 40, 28), rim=(255, 120, 52), vein=(255, 104, 26),
                  bone=(34, 10, 14), bone_hi=(176, 46, 34), crack=(255, 110, 40), detail="ember", veins=7),
    "dragon": dict(base=(5, 40, 30), mid=(14, 110, 70), tip=(94, 218, 120), rim=(230, 255, 166), vein=(170, 255, 140),
                   bone=(40, 54, 38), bone_hi=(200, 214, 150), crack=(120, 255, 130), detail="scales", veins=6),
    "ender": dict(base=(9, 0, 18), mid=(38, 12, 70), tip=(124, 32, 170), rim=(244, 128, 255), vein=(226, 90, 255),
                  bone=(20, 10, 34), bone_hi=(150, 70, 200), crack=(255, 120, 255), detail="stars", veins=7),
    "wither": dict(base=(18, 20, 26), mid=(52, 56, 68), tip=(110, 122, 142), rim=(154, 238, 255), vein=(122, 220, 255),
                   bone=(56, 60, 72), bone_hi=(214, 226, 238), crack=(122, 220, 255), detail="tatter", veins=6),
}


# ----------------------------------------------------------------------------------------------------------------
def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def noise2(h, w, cy, cx, rng):
    g = rng.random((cy + 3, cx + 3)).astype(np.float32)
    im = Image.fromarray((g * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)
    return np.asarray(im, np.float32) / 255.0


def fbm(h, w, cy, cx, rng, octaves=4):
    out = np.zeros((h, w), np.float32)
    amp, tot = 1.0, 0.0
    for _ in range(octaves):
        out += amp * noise2(h, w, cy, cx, rng)
        tot += amp
        amp *= 0.5
        cy, cx = cy * 2, cx * 2
    return out / tot


def C(c):
    return np.array(c, np.float32) / 255.0


def mix(a, b, t):
    return a + (b - a) * t[..., None] if np.ndim(t) else a + (b - a) * t


def blur(a, r):
    im = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8))
    return np.asarray(im.filter(ImageFilter.GaussianBlur(r)), np.float32) / 255.0


def erode(mask, r):
    im = Image.fromarray((mask * 255).astype(np.uint8))
    return np.asarray(im.filter(ImageFilter.MinFilter(2 * r + 1)), np.float32) / 255.0


def finish(rgb, alpha, size):
    """Premultiplied box downsample -> straight RGBA image."""
    h, w = alpha.shape
    pm = np.dstack([np.clip(rgb, 0, 1) * alpha[..., None], alpha])
    im = Image.fromarray((pm * 65535).astype(np.uint16)) if False else None
    chans = []
    for k in range(4):
        ch = Image.fromarray((pm[..., k] * 255).astype(np.uint8)).resize(size, Image.BOX)
        chans.append(np.asarray(ch, np.float32) / 255.0)
    a = chans[3]
    rgb2 = np.where(a[..., None] > 1e-3, np.dstack(chans[:3]) / np.maximum(a[..., None], 1e-3), 0)
    out = np.dstack([np.clip(rgb2, 0, 1), a])
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), "RGBA")


def save(img, name):
    os.makedirs(OUT, exist_ok=True)
    p = os.path.join(OUT, name)
    img.save(p)
    with open(p + ".mcmeta", "w") as f:
        json.dump({"texture": {"blur": True, "clamp": True}}, f)


# ---------------------------------------------------------------------------------------------------- feathers --
def hw_profile(prof, t, rng, shape):
    rise = smoothstep(0.0, 0.30, t) ** 0.8
    quill = 0.020
    if prof == "round":
        tp, mw = 0.45, 0.46
        tipf = np.where(t > tp, np.sqrt(np.clip(1 - ((t - tp) / (1 - tp)) ** 2, 0, 1)), 1.0)
        return np.maximum(quill, mw * rise * tipf)
    if prof == "blade":
        tp, mw = 0.42, 0.42
        tipf = np.where(t > tp, np.clip(1 - (t - tp) / (1 - tp), 0, 1) ** 0.72, 1.0)
        return np.maximum(quill, mw * rise * tipf)
    if prof == "leaf":
        return np.maximum(quill, 0.45 * np.sin(np.pi * np.clip(t, 0, 1) ** 0.72) ** 0.85)
    if prof == "shard":
        tp, mw = 0.34, 0.40
        up = np.clip(t / tp, 0, 1)
        dn = np.clip((1 - t) / (1 - tp), 0, 1)
        return np.maximum(quill, mw * np.where(t < tp, up ** 0.8, dn ** 0.9))
    # flame: blade silhouette licked by tongues
    tp, mw = 0.36, 0.42
    base = mw * rise * np.where(t > tp, np.clip(1 - (t - tp) / (1 - tp), 0, 1) ** 0.6, 1.0)
    n = fbm(*shape, 3, 2, rng, 3)
    tongue = 0.55 + 0.85 * n
    return np.maximum(quill, base * (1 + (tongue - 1) * smoothstep(0.30, 0.55, t)))


def feather_details(name, th, t, s, dx, X, rng, col, shape):
    h, w = shape
    det = th["detail"]
    rim, tip, mid = C(th["rim"]), C(th["tip"]), C(th["mid"])
    if det == "stars" or det == "nebula":
        neb = fbm(h, w, 5, 2, rng, 4)
        a, b = C(th["accent"]), C(th["cool"])
        cloud = mix(a, b, smoothstep(0.35, 0.65, neb))
        k = (0.55 if det == "nebula" else 0.28) * smoothstep(0.30, 0.9, neb) * smoothstep(0.05, 0.4, t)
        col[:] = col * (1 - k[..., None]) + cloud * k[..., None]
        pts = rng.random((h, w)) > (0.9993 if det == "stars" else 0.9988)
        star = blur(pts.astype(np.float32), 1.6) * 40
        col[:] = col + np.clip(star, 0, 1)[..., None] * np.array([1, 0.95, 1], np.float32)
        swirl = np.abs(dx - 0.13 * np.sin(t * 9.0) * smoothstep(0.1, 0.5, t))
        line = smoothstep(0.016, 0.0, swirl) * smoothstep(0.12, 0.3, t) * (1 - smoothstep(0.85, 1.0, t))
        col[:] = col + line[..., None] * rim * 0.9
    elif det == "lightning":
        from PIL import ImageDraw
        layer = Image.new("L", (w, h), 0)
        d = ImageDraw.Draw(layer)
        for k in range(3):
            y = int(h * (0.18 + 0.16 * k + 0.06 * rng.random()))
            x = w // 2
            side = 1 if k % 2 == 0 else -1
            pts = [(x, y)]
            for _ in range(7):
                x += side * int(w * (0.05 + 0.04 * rng.random()))
                y += int(h * (0.025 + 0.05 * rng.random()))
                pts.append((x, y))
                side = -side if rng.random() < 0.45 else side
                side = side if (0.12 * w < x < 0.88 * w) else -side
            d.line(pts, fill=255, width=max(2, w // 40))
        bolt = np.asarray(layer, np.float32) / 255.0
        glow = blur(bolt, 5)
        col[:] = col * (1 - 0.5 * glow[..., None]) + glow[..., None] * C(th["tip"]) * 0.6
        col[:] = col * (1 - bolt[..., None]) + bolt[..., None] * C(th["rim"])
    elif det == "leaf":
        phase = (t - 0.55 * np.abs(s)) * np.pi * 2 * 9
        veins = smoothstep(0.90, 1.0, np.cos(phase)) * (np.abs(s) > 0.07) * smoothstep(0.08, 0.3, t)
        col[:] = mix(col, mid * 0.55, veins * 0.7)
        hi = smoothstep(0.8, 1.0, np.cos(phase + 0.7)) * (s < 0) * 0.25
        col[:] = col + hi[..., None] * rim * 0.4
        spots = (rng.random((h, w)) > 0.99975).astype(np.float32)
        col[:] = col + (np.clip(blur(spots, 1.8) * 40, 0, 1))[..., None] * C(th["accent"])
    elif det == "facet":
        u1 = t * 6.5 + s * 2.2
        u2 = t * 6.5 - s * 2.2
        cell = (np.floor(u1) * 7.31 + np.floor(u2) * 3.17)
        hsh = (np.sin(cell * 12.9898) * 43758.5453) % 1.0
        if "alt" in th:
            tint = mix(mid, C(th["alt"]), smoothstep(0.35, 0.75, hsh) * smoothstep(0.1, 0.8, t))
            col[:] = tint * (0.78 + 0.45 * hsh[..., None])
        else:
            col[:] = col * (0.80 + 0.42 * hsh[..., None])
        fr1, fr2 = np.abs(u1 - np.round(u1)), np.abs(u2 - np.round(u2))
        edge = np.maximum(smoothstep(0.045, 0.0, fr1), smoothstep(0.045, 0.0, fr2)) * (np.abs(s) < 1.0)
        col[:] = mix(col, rim, edge * 0.8)
    elif det == "flame":
        n = fbm(h, w, 7, 3, rng, 4)
        heat = np.clip(1.0 - np.abs(s) * 1.1 - 0.15 * t + (n - 0.5) * 0.7, 0, 1)
        hot = mix(mid, C(th["tip"]), smoothstep(0.35, 0.9, heat))
        hot = mix(hot, rim, smoothstep(0.82, 1.0, heat) * 0.85)
        outer = mix(C(th["base"]), mid, smoothstep(0.0, 0.5, heat))
        col[:] = mix(outer, hot, smoothstep(0.1, 0.5, heat))
        em = (rng.random((h, w)) > 0.99965).astype(np.float32)
        col[:] = col + np.clip(blur(em, 1.6) * 40, 0, 1)[..., None] * rim
    elif det == "angel":
        soft = fbm(h, w, 10, 3, rng, 3)
        col[:] = col * (0.95 + 0.08 * soft[..., None])
        goldtip = smoothstep(0.62, 1.0, t) * 0.55
        col[:] = mix(col, C(th["accent"]), goldtip)
        sp = (rng.random((h, w)) > 0.99985).astype(np.float32)
        col[:] = col + np.clip(blur(sp, 1.8) * 40, 0, 1)[..., None]
    return col


def make_feather(name, th, seed):
    rng = np.random.default_rng(seed)
    W, H = 128 * SS, 512 * SS
    shape = (H, W)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    t = (yy + 0.5) / H
    X = (xx + 0.5) / W
    cx = 0.5 + 0.018 * np.sin(t * np.pi * 1.5)
    dx = X - cx
    hw = hw_profile(th["prof"], t, rng, shape)
    inside = np.abs(dx) < hw
    # anime "split" notches that cut the tip into separate points
    for k in range(th.get("splits", 0)):
        sx = (-0.34 if k % 2 == 0 else 0.36)
        slit = np.abs(dx - sx * hw) < (0.0055 + 0.002 * np.sin(t * 6)) * smoothstep(0.55, 0.62, t)
        inside &= ~(slit & (t > 0.58 + 0.05 * k))
    mask = inside.astype(np.float32)

    s = np.clip(dx / np.maximum(hw, 1e-4), -1.2, 1.2)
    base, mid, tip = C(th["base"]), C(th["mid"]), C(th["tip"])
    g = np.where(t < 0.32, smoothstep(0.0, 0.32, t) * 0.0 + t / 0.32, 1.0)
    col = np.where((t < 0.32)[..., None], mix(base, mid, np.clip(g, 0, 1)),
                   mix(mid, tip, smoothstep(0.32, 1.0, t) ** 1.2))
    col = np.asarray(col, np.float32)
    col = feather_details(name, th, t, s, dx, X, rng, col, shape)

    # cel shading: lit left, shaded right, hard-edged bands
    shade = np.where(s > 0.38, 0.74, np.where(s < -0.42, 1.18, 1.0)) * np.where(np.abs(s) > 0.86, 0.9, 1.0)
    col = col * shade[..., None]
    # fine barbs
    barb = smoothstep(0.80, 1.0, np.sin((t * 95.0 + np.abs(s) * 16.0))) * (np.abs(s) > 0.10) * 0.10
    col = col * (1 - barb[..., None])
    # shaft
    shaft = smoothstep(0.016, 0.006, np.abs(dx)) * (1 - smoothstep(0.86, 0.98, t))
    shaft_dark = smoothstep(0.034, 0.016, np.abs(dx)) * (1 - smoothstep(0.86, 0.98, t))
    col = mix(col, base * 0.5, shaft_dark * 0.55)
    col = mix(col, C(th["rim"]), shaft * 0.9)

    # outline + inner rim light
    r1, r2 = 3, 4
    e1 = erode(mask, r1)
    e2 = erode(mask, r1 + r2)
    outline = np.clip(mask - e1, 0, 1)
    rimband = np.clip(e1 - e2, 0, 1)
    rimglow = blur(rimband, 5)
    col = col + rimglow[..., None] * C(th["rim"]) * 0.30
    col = mix(col, mix(C(th["rim"]), mid, 0.18), rimband * 0.78)
    dark = base * 0.30
    col = mix(col, dark, outline)
    alpha = mask
    return finish(col, alpha, (128, 512))


# --------------------------------------------------------------------------------------------------- membranes --
def make_skin(name, th, seed):
    rng = np.random.default_rng(seed)
    W = H = 256 * SS
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    T = (yy + 0.5) / H
    X = (xx + 0.5) / W
    base, mid, tip, rim, vein = C(th["base"]), C(th["mid"]), C(th["tip"]), C(th["rim"]), C(th["vein"])

    n1 = fbm(H, W, 3, 5, rng, 4)
    ripple = fbm(H, W, 6, 2, rng, 3)
    tt = np.clip(T * 1.0 + (ripple - 0.5) * 0.18, 0, 1)
    # cel bands from the wrist (dark) to the trailing edge (light)
    q = np.floor(tt * 5.0) / 5.0 * 0.55 + tt * 0.45
    col = np.where((q < 0.5)[..., None], mix(base, mid, np.clip(q / 0.5, 0, 1)),
                   mix(mid, tip, np.clip((q - 0.5) / 0.5, 0, 1) ** 1.2))
    col = np.asarray(col, np.float32)
    col = col * (0.92 + 0.16 * n1[..., None])

    # radial veins (vertical lines in texture space, wobbling) + small capillaries
    n = th["veins"]
    veins = np.zeros((H, W), np.float32)
    for k in range(1, n):
        xv = k / n + 0.012 * np.sin(T * 11.0 + k * 1.7) + (rng.random() - 0.5) * 0.02
        wd = 0.0055 * (1.2 - 0.6 * T) + 0.001
        veins = np.maximum(veins, smoothstep(wd * 1.6, wd * 0.5, np.abs(X - xv)) * smoothstep(0.0, 0.1, T))
        # branches
        for b in range(3):
            tb = 0.25 + 0.2 * b + 0.05 * k % 0.1
            slope = (1 if (k + b) % 2 else -1) * 0.5
            xb = xv + slope * (T - tb) * 0.18
            br = smoothstep(wd, wd * 0.3, np.abs(X - xb)) * (T > tb) * (T < tb + 0.2)
            veins = np.maximum(veins, br * 0.7)
    gl = blur(veins, 4)
    col = col * (1 - 0.25 * veins[..., None]) + veins[..., None] * vein * 0.62 + gl[..., None] * vein * 0.30

    det = th["detail"]
    alpha = np.ones((H, W), np.float32)
    if det == "scales":
        sx = X * 14.0
        sy = T * 11.0 + 0.5 * (np.floor(sx) % 2)
        fx = (sx % 1.0) - 0.5
        fy = (sy % 1.0) - 0.5
        r = np.sqrt(fx * fx + (fy * 1.0) ** 2)
        edge = smoothstep(0.40, 0.50, r) * smoothstep(0.05, 0.25, T) * (fy > -0.12)
        col = col * (1 - 0.45 * edge[..., None])
        hi = smoothstep(0.30, 0.0, r) * (fy < 0.05) * 0.22
        col = col + hi[..., None] * rim * 0.6
    elif det == "ember":
        cracks = fbm(H, W, 9, 5, rng, 4)
        crack = smoothstep(0.012, 0.0, np.abs(cracks - 0.5)) * smoothstep(0.1, 0.5, T)
        col = col + crack[..., None] * C(th["crack"]) * 0.7
        em = (rng.random((H, W)) > 0.9993).astype(np.float32)
        col = col + np.clip(blur(em, 1.8) * 40, 0, 1)[..., None] * rim
    elif det == "stars":
        sp = (rng.random((H, W)) > 0.9993).astype(np.float32)
        col = col + np.clip(blur(sp, 1.7) * 40, 0, 1)[..., None] * np.array([1, 0.9, 1], np.float32)
        neb = fbm(H, W, 4, 4, rng, 3)
        col = mix(col, C(th["rim"]) * 0.65, smoothstep(0.62, 0.9, neb) * 0.35)
    elif det == "tatter":
        nn = fbm(H, W, 7, 6, rng, 4)
        thr = 0.10 + 0.36 * smoothstep(0.35, 1.0, T)
        alpha = smoothstep(thr, thr + 0.05, nn) * np.where(T < 0.28, 1.0, 1.0)
        hole = 1.0 - alpha
        soul = np.clip(blur(hole, 4) * 2.2, 0, 1) * alpha
        col = col + soul[..., None] * C(th["crack"]) * 0.9

    # trailing edge glow + dark outline, dark finger-bone side bands
    edgeT = smoothstep(0.935, 0.985, T)
    col = mix(col, rim, edgeT * 0.9)
    side = smoothstep(0.075, 0.0, np.minimum(X, 1 - X))
    col = col * (1 - 0.55 * side[..., None])
    col = col * (1 - 0.35 * smoothstep(0.30, 0.0, T)[..., None])
    alpha = alpha * (0.90 - 0.14 * smoothstep(0.3, 0.95, T) + 0.1 * edgeT)
    alpha = np.where(T > 0.992, alpha * 0.0, alpha)
    return finish(col, np.clip(alpha, 0, 1), (256, 256))


def make_bone(name, th, seed):
    rng = np.random.default_rng(seed)
    W, H = 256 * SS, 32 * SS
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    X = (xx + 0.5) / W
    Y = (yy + 0.5) / H
    c = np.abs(Y - 0.5) * 2
    bone, hi = C(th["bone"]), C(th["bone_hi"])
    lit = np.clip(1.0 - c ** 2 * 0.7 + (0.5 - Y) * 0.9, 0, 1.2)
    lit = np.floor(lit * 4) / 4 * 0.6 + lit * 0.4
    col = mix(bone, hi, np.clip(lit, 0, 1) * 0.85)
    col = np.asarray(col, np.float32)
    knob = smoothstep(0.03, 0.0, np.abs((X * 8) % 1.0 - 0.5) - 0.46) * 0.0
    ring = smoothstep(0.012, 0.0, np.abs(((X * 6.0) % 1.0) - 0.5))
    col = col * (1 - 0.35 * ring[..., None])
    crack = smoothstep(0.05, 0.0, np.abs(Y - 0.5 + 0.12 * np.sin(X * 40.0))) * 0.55
    col = col + crack[..., None] * C(th["crack"]) * 0.55
    col = col * (1 - smoothstep(0.78, 0.97, c)[..., None] * 0.7)
    col = np.where((c > 0.92)[..., None], bone * 0.25, col)
    return finish(col, np.ones((H, W), np.float32), (256, 32))


def make_aura():
    S = 256 * SS
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
    x = (xx + 0.5) / S * 2 - 1
    y = (yy + 0.5) / S * 2 - 1
    r = np.sqrt(x * x + y * y)
    ang = np.arctan2(y, x)
    core = np.exp(-r * 3.6)
    rays = np.zeros_like(r)
    rng = np.random.default_rng(7)
    for k in range(14):
        a0 = k / 14 * 2 * np.pi + rng.random() * 0.25
        wdt = 0.05 + 0.05 * rng.random()
        d = np.abs(((ang - a0 + np.pi) % (2 * np.pi)) - np.pi)
        ln = 0.55 + 0.45 * rng.random()
        rays = np.maximum(rays, np.exp(-(d / wdt) ** 2) * smoothstep(ln, 0.0, r) * (0.6 + 0.4 * rng.random()))
    ring = smoothstep(0.035, 0.0, np.abs(r - 0.62)) * 0.25
    a = np.clip(core * 0.95 + rays * 0.9 + ring, 0, 1) * smoothstep(1.0, 0.82, r)
    rgb = np.dstack([np.ones_like(a)] * 3)
    return finish(rgb, a.astype(np.float32), (256, 256))


def main():
    for i, (name, th) in enumerate(FEATHERS.items()):
        if ONLY and name not in ONLY:
            continue
        save(make_feather(name, th, 100 + i), f"{name}.png")
        print("feather", name)
    for i, (name, th) in enumerate(MEMBRANES.items()):
        if ONLY and name not in ONLY:
            continue
        save(make_skin(name, th, 200 + i), f"{name}.png")
        save(make_bone(name, th, 300 + i), f"{name}_arm.png")
        print("membrane", name)
    if not ONLY or "aura" in ONLY:
        save(make_aura(), "aura.png")
        print("aura")


if __name__ == "__main__":
    main()
