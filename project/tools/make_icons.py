#!/usr/bin/env python3
"""Renders the 128x80 GUI thumbnails (<id>_icon.png) from the real wing rigs.
usage: make_icons.py quads.txt textures_dir          (quads.txt comes from the Java dump, pose stand_a)"""
import sys
from collections import defaultdict
import numpy as np
from PIL import Image

quads_file, tex_dir = sys.argv[1], sys.argv[2]
POSE, IW, IH, SSF = "stand_a", 128, 80, 4
data = defaultdict(list)
for line in open(quads_file):
    t = line.split()
    if t[2] != POSE:
        continue
    v = list(map(float, t[5:]))
    data[t[1]].append((int(t[3]), int(t[4]), np.array(v[:12]).reshape(4, 3), np.array(v[12:]).reshape(4, 2)))


def tri(C, A, pts, uvs, tex, bright):
    th, tw = tex.shape[:2]
    H, W = A.shape
    x0, x1 = int(max(0, np.floor(pts[:, 0].min()))), int(min(W - 1, np.ceil(pts[:, 0].max())))
    y0, y1 = int(max(0, np.floor(pts[:, 1].min()))), int(min(H - 1, np.ceil(pts[:, 1].max())))
    if x1 < x0 or y1 < y0:
        return
    gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
    (ax, ay), (bx, by), (cx, cy) = pts
    den = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
    if abs(den) < 1e-6:
        return
    w0 = ((by - cy) * (gx - cx) + (cx - bx) * (gy - cy)) / den
    w1 = ((cy - ay) * (gx - cx) + (ax - cx) * (gy - cy)) / den
    w2 = 1 - w0 - w1
    ins = (w0 >= -0.01) & (w1 >= -0.01) & (w2 >= -0.01)
    if not ins.any():
        return
    u = w0 * uvs[0, 0] + w1 * uvs[1, 0] + w2 * uvs[2, 0]
    v = w0 * uvs[0, 1] + w1 * uvs[1, 1] + w2 * uvs[2, 1]
    px = tex[np.clip((v * th).astype(int), 0, th - 1), np.clip((u * tw).astype(int), 0, tw - 1)]
    a = (px[..., 3] * ins)[..., None]
    sa = A[y0:y1 + 1, x0:x1 + 1][..., None]
    sc = C[y0:y1 + 1, x0:x1 + 1]
    sc[:] = sc * (1 - a) + px[..., :3] * bright * a
    A[y0:y1 + 1, x0:x1 + 1] = (sa * (1 - a) + a)[..., 0]


for name, quads in data.items():
    tex = [np.asarray(Image.open(f"{tex_dir}/{name}.png").convert("RGBA"), np.float32) / 255.0, None]
    try:
        tex[1] = np.asarray(Image.open(f"{tex_dir}/{name}_arm.png").convert("RGBA"), np.float32) / 255.0
    except FileNotFoundError:
        pass
    allp = np.concatenate([q[2][:, :2] for q in quads])
    x0, y0 = allp.min(0)
    x1, y1 = allp.max(0)
    sc = min((IW - 8) / (x1 - x0), (IH - 6) / (y1 - y0)) * SSF
    ox = IW * SSF / 2 - (x0 + x1) / 2 * sc
    oy = IH * SSF / 2 - (y0 + y1) / 2 * sc
    C = np.zeros((IH * SSF, IW * SSF, 3), np.float32)
    A = np.zeros((IH * SSF, IW * SSF), np.float32)
    for layer in (0, 1):
        for part in (0, 1):
            if tex[part] is None:
                continue
            for ly, pt, p, uv in quads:
                if ly != layer or pt != part:
                    continue
                pts = np.stack([p[:, 0] * sc + ox, p[:, 1] * sc + oy], axis=1)
                b = 1.0 if layer else 0.8
                tri(C, A, pts[[0, 1, 2]], uv[[0, 1, 2]], tex[part], b)
                tri(C, A, pts[[0, 2, 3]], uv[[0, 2, 3]], tex[part], b)
    rgb = np.where(A[..., None] > 1e-3, C / np.maximum(A[..., None], 1e-3), 0)
    out = np.dstack([np.clip(rgb, 0, 1), A])
    # premultiplied box downsample
    pm = np.dstack([out[..., :3] * out[..., 3:4], out[..., 3:4]])
    ch = [np.asarray(Image.fromarray((pm[..., k] * 255).astype(np.uint8)).resize((IW, IH), Image.BOX), np.float32) / 255.0
          for k in range(4)]
    a = ch[3]
    rgb2 = np.where(a[..., None] > 1e-3, np.dstack(ch[:3]) / np.maximum(a[..., None], 1e-3), 0)
    Image.fromarray((np.dstack([np.clip(rgb2, 0, 1), a]) * 255 + 0.5).astype(np.uint8), "RGBA").save(f"{tex_dir}/{name}_icon.png")
    print("icon", name)
