#!/usr/bin/env python3
"""DeCast One launcher icon generator (2.2 "gateway" mark).

Concept: a luminous gateway ring (mint → sky → violet) with a glass core and a
bolt passing through it, floating over a deep navy-ink canvas with soft aurora
blooms and a thin orbital ellipse. Drawn procedurally at 4x and downsampled, so
the same source produces every density plus the adaptive foreground.

Run:  python tools/gen_icon.py
"""
from __future__ import annotations

import math
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "android", "app", "src", "main", "res")
ART = os.path.join(ROOT, "art")

SS = 4  # supersampling factor

INK_TOP = (7, 17, 32, 255)
INK_BOTTOM = (3, 12, 16, 255)
MINT = (111, 247, 192)
SKY = (134, 216, 255)
VIOLET = (201, 168, 255)
PINK = (255, 176, 218)


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))


def gradient_color(t: float):
    """mint → sky → violet → mint around the ring."""
    t = t % 1.0
    stops = [(0.0, MINT), (0.33, SKY), (0.62, VIOLET), (0.82, PINK), (1.0, MINT)]
    for i in range(len(stops) - 1):
        a, ca = stops[i]
        b, cb = stops[i + 1]
        if a <= t <= b:
            return lerp(ca, cb, (t - a) / (b - a))
    return MINT


def vertical_gradient(size: int, top, bottom) -> Image.Image:
    img = Image.new("RGBA", (1, size))
    px = img.load()
    for y in range(size):
        px[0, y] = lerp(top, bottom, y / max(1, size - 1))
    return img.resize((size, size), Image.BILINEAR)


def radial_glow(size: int, center, radius: float, color, alpha: float) -> Image.Image:
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    steps = 48
    for i in range(steps, 0, -1):
        r = radius * i / steps
        a = int(alpha * 255 * (1 - i / steps) ** 1.6)
        draw.ellipse(
            [center[0] - r, center[1] - r, center[0] + r, center[1] + r],
            fill=color + (a,),
        )
    return layer.filter(ImageFilter.GaussianBlur(radius * 0.06))


def rounded_mask(size: int, radius_ratio: float = 0.235) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    r = int(size * radius_ratio)
    d.rounded_rectangle([0, 0, size - 1, size - 1], radius=r, fill=255)
    return mask


def draw_background(size: int) -> Image.Image:
    img = vertical_gradient(size, INK_TOP, INK_BOTTOM).convert("RGBA")
    img = Image.alpha_composite(
        img, radial_glow(size, (size * 0.78, size * 0.10), size * 0.72, MINT, 0.30)
    )
    img = Image.alpha_composite(
        img, radial_glow(size, (size * 0.12, size * 0.92), size * 0.66, VIOLET, 0.26)
    )
    img = Image.alpha_composite(
        img, radial_glow(size, (size * 0.50, size * 0.52), size * 0.46, SKY, 0.07)
    )
    return img


def draw_ring(img: Image.Image, size: int) -> None:
    """Conic-gradient gateway ring with two rounded gaps."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx = cy = size / 2
    outer = size * 0.352
    thickness = size * 0.072
    inner = outer - thickness
    gaps = [(28, 46), (206, 224)]  # degrees, (start, end)

    def in_gap(a: float) -> bool:
        a %= 360
        return any(s <= a <= e for s, e in gaps)

    step = 0.6
    a = 0.0
    while a < 360:
        if not in_gap(a):
            color = gradient_color((a - 90) / 360)
            rr = outer
            d.arc(
                [cx - rr, cy - rr, cx + rr, cy + rr],
                start=a,
                end=a + step + 0.35,
                fill=color + (255,),
                width=int(thickness),
            )
        a += step

    # rounded caps at every gap edge
    for s, e in gaps:
        for ang in (s, e):
            rad = math.radians(ang)
            rmid = (outer + inner) / 2
            x = cx + rmid * math.cos(rad)
            y = cy + rmid * math.sin(rad)
            d.ellipse(
                [x - thickness / 2, y - thickness / 2, x + thickness / 2, y + thickness / 2],
                fill=gradient_color((ang - 90) / 360) + (255,),
            )

    # outer bloom
    bloom = layer.filter(ImageFilter.GaussianBlur(size * 0.022))
    img.alpha_composite(bloom, (0, 0))
    img.alpha_composite(layer, (0, 0))


def draw_orbit(img: Image.Image, size: int) -> None:
    """Thin tilted ellipse behind the ring, with two satellites."""
    layer = Image.new("RGBA", (size * 2, size * 2), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    w, h = int(size * 1.74), int(size * 0.62)
    box = [(size * 2 - w) / 2, (size * 2 - h) / 2, (size * 2 + w) / 2, (size * 2 + h) / 2]
    d.ellipse(box, outline=(255, 255, 255, 34), width=max(2, int(size * 0.004)))
    layer = layer.rotate(-18, resample=Image.BICUBIC, center=(size, size))
    layer = layer.resize((size, size), Image.LANCZOS)
    img.alpha_composite(layer)

    d2 = ImageDraw.Draw(img)
    # satellites sit on the ellipse's short axis
    for (fx, fy, r, col) in [
        (0.205, 0.615, 0.020, SKY),
        (0.792, 0.395, 0.012, VIOLET),
    ]:
        cx, cy = size * fx, size * fy
        rr = size * r
        glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        ImageDraw.Draw(glow).ellipse([cx - rr * 2.4, cy - rr * 2.4, cx + rr * 2.4, cy + rr * 2.4],
                                    fill=col + (60,))
        img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(size * 0.012)))
        d2.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=col + (255,))


def draw_core(img: Image.Image, size: int) -> None:
    """Dark glass core with rim light and the mint bolt."""
    cx = cy = size / 2
    r = size * 0.243
    core = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(core)
    steps = 40
    for i in range(steps, 0, -1):
        rr = r * i / steps
        t = i / steps
        col = lerp((18, 46, 48), (5, 12, 16), 1 - t)
        d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=col + (int(255 * (0.55 + 0.45 * (1 - t))),))
    img.alpha_composite(core.filter(ImageFilter.GaussianBlur(size * 0.004)))

    rim = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(rim).ellipse([cx - r, cy - r, cx + r, cy + r],
                                outline=(255, 255, 255, 95), width=max(2, int(size * 0.0035)))
    img.alpha_composite(rim)

    # inner top highlight
    hi = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(hi).arc(
        [cx - r * 0.82, cy - r * 0.82, cx + r * 0.82, cy + r * 0.82],
        start=200, end=340, fill=(255, 255, 255, 55), width=max(2, int(size * 0.005)),
    )
    img.alpha_composite(hi.filter(ImageFilter.GaussianBlur(size * 0.004)))


def bolt_points(size: int):
    s = size
    return [
        (s * 0.545, s * 0.335),
        (s * 0.415, s * 0.535),
        (s * 0.487, s * 0.535),
        (s * 0.455, s * 0.675),
        (s * 0.592, s * 0.462),
        (s * 0.516, s * 0.462),
    ]


def draw_bolt(img: Image.Image, size: int) -> None:
    pts = bolt_points(size)
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).polygon(pts, fill=255)

    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    glow.paste(Image.new("RGBA", (size, size), MINT + (170,)), (0, 0), mask)
    img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(size * 0.030)))

    grad = vertical_gradient(size, (214, 255, 240, 255), MINT + (255,))
    img.paste(grad, (0, 0), mask)

    # soft specular streak on the upper left face
    streak = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(streak).line(
        [(size * 0.505, size * 0.375), (size * 0.462, size * 0.505)],
        fill=(255, 255, 255, 120), width=int(size * 0.010),
    )
    streak = streak.filter(ImageFilter.GaussianBlur(size * 0.004))
    img.alpha_composite(Image.composite(streak, Image.new("RGBA", (size, size), (0, 0, 0, 0)), mask))


def sparkle(img: Image.Image, size: int, cx: float, cy: float, r: float, alpha: int = 230) -> None:
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.polygon(
        [(cx, cy - r), (cx + r * 0.22, cy - r * 0.22), (cx + r, cy),
         (cx + r * 0.22, cy + r * 0.22), (cx, cy + r),
         (cx - r * 0.22, cy + r * 0.22), (cx - r, cy),
         (cx - r * 0.22, cy - r * 0.22)],
        fill=(255, 255, 255, alpha),
    )
    img.alpha_composite(layer)


def render_icon(size: int) -> Image.Image:
    img = draw_background(size)
    draw_orbit(img, size)
    draw_ring(img, size)
    draw_core(img, size)
    draw_bolt(img, size)
    sparkle(img, size, size * 0.665, size * 0.255, size * 0.028)
    sparkle(img, size, size * 0.315, size * 0.735, size * 0.018, 180)
    sparkle(img, size, size * 0.760, size * 0.690, size * 0.012, 150)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(img, (0, 0), rounded_mask(size))
    return out


def render_foreground(size: int) -> Image.Image:
    """Transparent glyph for adaptive icons, inside the 66/108 safe circle."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    inner = int(size * 0.80)
    glyph = Image.new("RGBA", (inner, inner), (0, 0, 0, 0))
    draw_orbit(glyph, inner)
    draw_ring(glyph, inner)
    draw_core(glyph, inner)
    draw_bolt(glyph, inner)
    sparkle(glyph, inner, inner * 0.665, inner * 0.255, inner * 0.028)
    sparkle(glyph, inner, inner * 0.315, inner * 0.735, inner * 0.018, 180)
    off = (size - inner) // 2
    canvas.alpha_composite(glyph, (off, off))
    return canvas


def circle_mask(size: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    return mask


def save(img: Image.Image, path: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, "PNG", optimize=True)


def main() -> None:
    master = render_icon(1024 * SS).resize((1024, 1024), Image.LANCZOS)
    save(master, os.path.join(ART, "icon-1024.png"))
    save(master.resize((512, 512), Image.LANCZOS), os.path.join(ART, "icon-512.png"))

    # In-app header mark. MUST be a raster drawable: @mipmap/ic_launcher is an
    # <adaptive-icon> XML on API 26+, which painterResource cannot decode.
    save(
        master.resize((384, 384), Image.LANCZOS),
        os.path.join(RES, "drawable-nodpi", "ic_mark.png"),
    )

    densities = {
        "mdpi": 48,
        "hdpi": 72,
        "xhdpi": 96,
        "xxhdpi": 144,
        "xxxhdpi": 192,
    }
    fg_sizes = {
        "mdpi": 108,
        "hdpi": 162,
        "xhdpi": 216,
        "xxhdpi": 324,
        "xxxhdpi": 432,
    }
    for name, px in densities.items():
        folder = os.path.join(RES, f"mipmap-{name}")
        icon = render_icon(px * SS).resize((px, px), Image.LANCZOS)
        save(icon, os.path.join(folder, "ic_launcher.png"))
        rounded = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        rounded.paste(icon, (0, 0), circle_mask(px))
        save(rounded, os.path.join(folder, "ic_launcher_round.png"))

        fs = fg_sizes[name]
        fg = render_foreground(fs * SS).resize((fs, fs), Image.LANCZOS)
        save(fg, os.path.join(folder, "ic_launcher_foreground.png"))

    print("icons written: 5 mipmap densities + art/icon-1024.png + art/icon-512.png")


if __name__ == "__main__":
    main()
