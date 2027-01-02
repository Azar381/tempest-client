"""Tiny pixel-art toolkit shared by the texture generators (PIL + numpy only)."""
import math
from PIL import Image
import numpy as np


def rgb(h):
    if isinstance(h, tuple):
        return h
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def mix(a, b, t):
    a, b = rgb(a), rgb(b)
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def lighten(c, t):
    return mix(c, (255, 255, 255), t)


def darken(c, t):
    return mix(c, (0, 0, 0), t)


def sat(c, k):
    c = rgb(c)
    g = sum(c) / 3.0
    return tuple(max(0, min(255, int(round(g + (v - g) * k)))) for v in c)


def posterize(c, levels):
    c = rgb(c)
    st = 255.0 / (levels - 1)
    return tuple(int(round(round(v / st) * st)) for v in c)


class Canvas:
    """RGBA pixel canvas. set() ignores out-of-range coordinates."""

    def __init__(self, w=16, h=16):
        self.w, self.h = w, h
        self.a = np.zeros((h, w, 4), dtype=np.uint8)

    def set(self, x, y, c, alpha=255):
        if 0 <= x < self.w and 0 <= y < self.h:
            c = rgb(c)
            self.a[y, x] = (c[0], c[1], c[2], alpha)

    def get(self, x, y):
        return tuple(int(v) for v in self.a[y, x])

    def solid(self, x, y):
        return 0 <= x < self.w and 0 <= y < self.h and self.a[y, x, 3] > 0

    def rect(self, x0, y0, x1, y1, c, alpha=255):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.set(x, y, c, alpha)

    def outline(self, c, only_empty=True, diag=False):
        """Surround every filled pixel with an outline pixel (4-neighbour by default)."""
        mask = self.a[:, :, 3] > 0
        pts = []
        for y in range(self.h):
            for x in range(self.w):
                if mask[y, x]:
                    continue
                nb = [(x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)]
                if diag:
                    nb += [(x - 1, y - 1), (x + 1, y - 1), (x - 1, y + 1), (x + 1, y + 1)]
                if any(0 <= a < self.w and 0 <= b < self.h and mask[b, a] for a, b in nb):
                    pts.append((x, y))
        for x, y in pts:
            self.set(x, y, c)

    def image(self):
        return Image.fromarray(self.a, 'RGBA')

    def save(self, path):
        self.image().save(path)


def from_art(rows, legend, w=None):
    """ASCII art -> Canvas. legend maps a char to a colour (or (colour, alpha)); '.' is empty."""
    h = len(rows)
    w = w or max(len(r) for r in rows)
    cv = Canvas(w, h)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == '.' or ch == ' ':
                continue
            v = legend[ch]
            if isinstance(v, tuple) and len(v) == 2 and isinstance(v[1], int) and not isinstance(v[0], int):
                cv.set(x, y, v[0], v[1])
            else:
                cv.set(x, y, v)
    return cv


def mirror_rows(half_rows):
    """Left halves -> full symmetric rows."""
    return [r + r[::-1] for r in half_rows]


def sheet(images, cols, scale=4, pad=2, bg=(40, 40, 48)):
    """Contact sheet of PIL images (all the same size) for previews."""
    if not images:
        return Image.new('RGB', (1, 1))
    w, h = images[0].size
    rows = (len(images) + cols - 1) // cols
    out = Image.new('RGB', (cols * (w * scale + pad) + pad, rows * (h * scale + pad) + pad), bg)
    for i, im in enumerate(images):
        big = im.resize((w * scale, h * scale), Image.NEAREST)
        x = pad + (i % cols) * (w * scale + pad)
        y = pad + (i // cols) * (h * scale + pad)
        out.paste(big, (x, y), big)
    return out
