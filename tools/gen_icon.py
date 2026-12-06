#!/usr/bin/env python3
"""Generate DeCast One launcher icons (2.1 identity) with Pillow.

Design: an orbital ring with a gap, a lightning bolt core and two satellite
nodes — "selectable exit + encrypted tunnel". Rendered at 4x and downsampled so
every edge is clean on all densities.

Outputs:
  android/app/src/main/res/mipmap-*/ic_launcher.png          legacy square
  android/app/src/main/res/mipmap-*/ic_launcher_round.png    legacy round
  android/app/src/main/res/mipmap-*/ic_launcher_foreground.png adaptive fg
  art/icon-512.png                                           store art (git-ignored)
"""
from __future__ import annotations

import math
import os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "android/app/src/main/res")

S = 1024  # master size
SS = 4    # supersample
W = S * SS

INK_TOP = (11, 21, 18)
INK_BOTTOM = (7, 10, 9)
MINT = (99, 242, 176)
MINT_DEEP = (16, 160, 112)
SKY = (143, 214, 255)
VIOLET = (199, 168, 255)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def radial_glow(size, center, radius, color, alpha):
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    steps = 40
    for i in range(steps, 0, -1):
        r = radius * i / steps
        a = int(alpha * (1 - i / steps) ** 1.6)
        d.ellipse([center[0] - r, center[1] - r, center[0] + r, center[1] + r],
                  fill=color + (a,))
    return layer.filter(ImageFilter.GaussianBlur(radius / 22))


def background(size):
    img = Image.new("RGB", (size, size))
    d = ImageDraw.Draw(img)
    for y in range(size):
        d.line([(0, y), (size, y)], fill=lerp(INK_TOP, INK_BOTTOM, y / size))
    img = img.convert("RGBA")
    img.alpha_composite(radial_glow(size, (size * 0.80, size * 0.16), size * 0.72, MINT, 78))
    img.alpha_composite(radial_glow(size, (size * 0.14, size * 0.90), size * 0.62, VIOLET, 46))
    return img


def ring_with_gap(size, cx, cy, radius, width, color_a, color_b, gap_deg=64, start_deg=-8):
    """Draw a thick ring with one gap, with rounded caps and a mint gradient."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # gradient by drawing arc in segments
    total = 360 - gap_deg
    steps = 180
    for i in range(steps):
        a0 = start_deg + total * i / steps
        a1 = start_deg + total * (i + 1) / steps + 0.6
        t = i / max(1, steps - 1)
        col = lerp(color_a, color_b, t)
        r = radius
        pad = width / 2
        box = [cx - r, cy - r, cx + r, cy + r]
        d.arc(box, a0, a1, fill=col + (255,), width=int(width))
    # rounded caps
    for angle, col in ((start_deg, color_a), (start_deg + total, color_b)):
        x = cx + radius * math.cos(math.radians(angle))
        y = cy + radius * math.sin(math.radians(angle))
        d.ellipse([x - width / 2, y - width / 2, x + width / 2, y + width / 2], fill=col + (255,))
    return layer


def bolt(size, cx, cy, h, color):
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    w = h * 0.42
    pts = [
        (cx + w * 0.10, cy - h / 2),
        (cx - w * 0.52, cy + h * 0.04),
        (cx - w * 0.04, cy + h * 0.04),
        (cx - w * 0.18, cy + h / 2),
        (cx + w * 0.52, cy - h * 0.10),
        (cx + w * 0.02, cy - h * 0.10),
    ]
    d.polygon(pts, fill=color + (255,))
    return layer


def glyph(size):
    """Transparent artwork used for the adaptive foreground."""
    cx = cy = size / 2
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # orbit
    layer.alpha_composite(ring_with_gap(size, cx, cy, size * 0.31, size * 0.052,
                                        MINT, SKY, gap_deg=62, start_deg=-9))
    # satellites
    d = ImageDraw.Draw(layer)
    for ang, r, col in ((208, 0.022, SKY), (118, 0.016, VIOLET)):
        x = cx + size * 0.31 * math.cos(math.radians(ang))
        y = cy + size * 0.31 * math.sin(math.radians(ang))
        d.ellipse([x - size * r, y - size * r, x + size * r, y + size * r], fill=col + (255,))
    # core disc + bolt
    r_core = size * 0.185
    d.ellipse([cx - r_core, cy - r_core, cx + r_core, cy + r_core],
              fill=(8, 26, 20, 255), outline=MINT + (150,), width=int(size * 0.006))
    layer.alpha_composite(bolt(size, cx, cy, size * 0.25, MINT))
    return layer


def rounded_mask(size, radius_ratio=0.235):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size - 1, size - 1], radius=int(size * radius_ratio), fill=255)
    return mask


def circle_mask(size):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    return mask


def legacy_icon(size, circle=False):
    bg = background(W)
    bg.alpha_composite(glyph(W))
    out = bg.resize((size * 4, size * 4), Image.LANCZOS)
    mask = circle_mask(size * 4) if circle else rounded_mask(size * 4)
    out.putalpha(mask)
    return out.resize((size, size), Image.LANCZOS)


def adaptive_foreground(size):
    # Glyph occupies the inner 66/108 safe zone of the 108dp canvas.
    canvas = W
    art = glyph(canvas)
    scale = 0.72
    small = art.resize((int(canvas * scale), int(canvas * scale)), Image.LANCZOS)
    layer = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    off = (canvas - small.width) // 2
    layer.alpha_composite(small, (off, off))
    return layer.resize((size, size), Image.LANCZOS)


DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FG_SIZES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def main():
    for density, px in DENSITIES.items():
        d = os.path.join(RES, f"mipmap-{density}")
        os.makedirs(d, exist_ok=True)
        legacy_icon(px).save(os.path.join(d, "ic_launcher.png"))
        legacy_icon(px, circle=True).save(os.path.join(d, "ic_launcher_round.png"))
        adaptive_foreground(FG_SIZES[density]).save(os.path.join(d, "ic_launcher_foreground.png"))
    art = os.path.join(ROOT, "art")
    os.makedirs(art, exist_ok=True)
    legacy_icon(512).save(os.path.join(art, "icon-512.png"))
    print("icons written")


if __name__ == "__main__":
    main()
