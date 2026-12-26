#!/usr/bin/env python3
"""
Generate the 1440x2560 @ 60 fps `lineage METRO` Android bootanimation.zip
matching designs/Setup.dc.html (Lumia 950 XL, cityman).

Android's bootanimation binary requires uncompressed (ZIP_STORED) archives
containing desc.txt and part directories of PNG frames.
"""

from __future__ import annotations

import argparse
import math
import os
import zipfile
from pathlib import Path
from typing import Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFont

WIDTH = 1440
HEIGHT = 2560
FPS = 60
LOOP_SEC = 2.4
NUM_FRAMES = int(round(LOOP_SEC * FPS))  # 144 frames @ 60 fps

# Setup.dc.html viewport is 411x731 -> exact scale to 1440x2560
SCALE = WIDTH / 411.0  # 3.50365

ACCENTS = {
    "magenta": (0xE3, 0x00, 0x7D),
    "cobalt": (0x1F, 0x4F, 0xE0),
    "violet": (0x6A, 0x2B, 0xD9),
    "emerald": (0x0A, 0x7A, 0x4F),
    "white": (0xFF, 0xFF, 0xFF),
}


def cubic_bezier_y(x: float, x1: float, y1: float, x2: float, y2: float) -> float:
    """Evaluate cubic-bezier(x1, y1, x2, y2) at input progress x in [0, 1]."""
    if x <= 0.0:
        return 0.0
    if x >= 1.0:
        return 1.0

    # Solve B_x(t) = x via Newton-Raphson with bisection fallback
    t = x
    lo, hi = 0.0, 1.0
    for _ in range(16):
        mt = 1.0 - t
        bx = 3.0 * mt * mt * t * x1 + 3.0 * mt * t * t * x2 + t * t * t
        err = bx - x
        if abs(err) < 1e-6:
            break
        if err < 0.0:
            lo = t
        else:
            hi = t
        dx = 3.0 * mt * mt * x1 + 6.0 * mt * t * (x2 - x1) + 3.0 * t * t * (1.0 - x2)
        if abs(dx) > 1e-6:
            t_next = t - err / dx
            t = t_next if lo < t_next < hi else 0.5 * (lo + hi)
        else:
            t = 0.5 * (lo + hi)

    mt = 1.0 - t
    return 3.0 * mt * mt * t * y1 + 3.0 * mt * t * t * y2 + t * t * t


def orbit_state(u: float) -> Tuple[float, float]:
    """
    Match Setup.dc.html @keyframes orbit:
      0%   { rotate(0deg);   opacity: 0 }
      6%   {                 opacity: 1 }
      75%  { rotate(720deg); opacity: 1 }
      85%  { rotate(720deg); opacity: 0 }
      100% { rotate(720deg); opacity: 0 }
    with animation timing-function cubic-bezier(0.5, 0.15, 0.5, 0.85) on each keyframe segment.
    """
    if u < 0.06:
        p = cubic_bezier_y(u / 0.06, 0.5, 0.15, 0.5, 0.85)
        opacity = p
    elif u < 0.75:
        opacity = 1.0
    elif u < 0.85:
        p = cubic_bezier_y((u - 0.75) / 0.10, 0.5, 0.15, 0.5, 0.85)
        opacity = 1.0 - p
    else:
        opacity = 0.0

    if u < 0.75:
        p_rot = cubic_bezier_y(u / 0.75, 0.5, 0.15, 0.5, 0.85)
        angle_deg = 720.0 * p_rot
    else:
        angle_deg = 720.0

    return angle_deg, max(0.0, min(1.0, opacity))


def load_inter(font_path: Path, size_px: int, weight: int) -> ImageFont.FreeTypeFont:
    font = ImageFont.truetype(str(font_path), size=size_px)
    try:
        axes = font.get_variation_axes()
        # Inter variable font typically exposes opsz, wght or wght alone
        vals = []
        for ax in axes:
            name = ax.get("name", b"")
            if isinstance(name, bytes):
                name = name.decode("ascii", errors="ignore").lower()
            else:
                name = str(name).lower()
            if "weight" in name or "wght" in name:
                vals.append(weight)
            else:
                vals.append(ax.get("default", ax.get("minimum", 14)))
        if vals:
            font.set_variation_by_axes(vals)
    except Exception:
        pass
    return font


def draw_tracked_text(
    img: Image.Image,
    text: str,
    font: ImageFont.FreeTypeFont,
    center_x: float,
    top_y: float,
    tracking: float,
    color: Tuple[int, int, int],
) -> int:
    """Draw horizontally centered text with exact per-character tracking; returns rendered height."""
    draw = ImageDraw.Draw(img)
    widths = [draw.textlength(ch, font=font) for ch in text]
    total_w = sum(widths) + tracking * max(0, len(text) - 1)
    x = center_x - total_w / 2.0
    bbox_all = draw.textbbox((0, 0), text, font=font)
    ascent_offset = bbox_all[1]
    h = bbox_all[3] - bbox_all[1]
    for ch, w in zip(text, widths):
        draw.text((x, top_y - ascent_offset), ch, font=font, fill=color)
        x += w + tracking
    return int(round(h))


def build_base_frame(font_path: Path) -> Tuple[Image.Image, Tuple[float, float], float, float]:
    """Build static black frame with wordmark and footer, returning ring center/radius/dot_radius."""
    base = Image.new("RGB", (WIDTH, HEIGHT), (0, 0, 0))

    f_lineage = load_inter(font_path, int(round(44 * SCALE)), weight=200)
    f_metro = load_inter(font_path, int(round(13 * SCALE)), weight=400)
    f_footer = load_inter(font_path, int(round(12 * SCALE)), weight=400)

    # Measure vertical block height: [lineage + 6px + METRO] + 56px + [72px ring]
    tmp_draw = ImageDraw.Draw(base)
    bb_lin = tmp_draw.textbbox((0, 0), "lineage", font=f_lineage)
    h_lin = bb_lin[3] - bb_lin[1]
    bb_met = tmp_draw.textbbox((0, 0), "METRO", font=f_metro)
    h_met = bb_met[3] - bb_met[1]

    gap_wordmark = int(round(6 * SCALE))
    gap_ring = int(round(56 * SCALE))
    ring_box = int(round(72 * SCALE))  # 252 px
    dot_d = 8.0 * SCALE                # 28 px
    dot_r = dot_d / 2.0
    orbit_r = ring_box / 2.0 - dot_r   # dot sits tangent to top of 72px box

    total_h = h_lin + gap_wordmark + h_met + gap_ring + ring_box
    top_y = (HEIGHT - total_h) / 2.0

    draw_tracked_text(
        base,
        "lineage",
        f_lineage,
        center_x=WIDTH / 2.0,
        top_y=top_y,
        tracking=-1.5 * SCALE,
        color=(0xFF, 0xFF, 0xFF),
    )
    draw_tracked_text(
        base,
        "METRO",
        f_metro,
        center_x=WIDTH / 2.0,
        top_y=top_y + h_lin + gap_wordmark,
        tracking=4.0 * SCALE,
        color=(0x8E, 0x8E, 0x95),
    )

    ring_cx = WIDTH / 2.0
    ring_cy = top_y + h_lin + gap_wordmark + h_met + gap_ring + ring_box / 2.0

    # Bottom device footer: bottom 40px -> 140px from bottom
    bb_foot = tmp_draw.textbbox((0, 0), "Lumia 950 XL", font=f_footer)
    h_foot = bb_foot[3] - bb_foot[1]
    draw_tracked_text(
        base,
        "Lumia 950 XL",
        f_footer,
        center_x=WIDTH / 2.0,
        top_y=HEIGHT - int(round(40 * SCALE)) - h_foot,
        tracking=0.3 * SCALE,
        color=(0x5A, 0x5A, 0x60),
    )

    return base, (ring_cx, ring_cy), orbit_r, dot_r


def draw_aa_circle(
    buf: np.ndarray,
    cx: float,
    cy: float,
    radius: float,
    color: Tuple[int, int, int],
    alpha: float,
) -> None:
    """Alpha-blend an anti-aliased disc onto an RGB numpy buffer in-place."""
    if alpha <= 0.002:
        return
    x0 = max(0, int(math.floor(cx - radius - 1.5)))
    x1 = min(buf.shape[1], int(math.ceil(cx + radius + 1.5)) + 1)
    y0 = max(0, int(math.floor(cy - radius - 1.5)))
    y1 = min(buf.shape[0], int(math.ceil(cy + radius + 1.5)) + 1)
    if x0 >= x1 or y0 >= y1:
        return

    yy, xx = np.mgrid[y0:y1, x0:x1]
    dist = np.sqrt((xx + 0.5 - cx) ** 2 + (yy + 0.5 - cy) ** 2)
    cov = np.clip(radius + 0.5 - dist, 0.0, 1.0) * alpha
    roi = buf[y0:y1, x0:x1].astype(np.float32)
    col = np.array(color, dtype=np.float32).reshape(1, 1, 3)
    out = roi * (1.0 - cov[..., None]) + col * cov[..., None]
    buf[y0:y1, x0:x1] = np.clip(np.rint(out), 0, 255).astype(np.uint8)


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate lineage METRO 1440x2560@60 bootanimation.zip")
    parser.add_argument(
        "--accent",
        default="magenta",
        help="Accent name (magenta/cobalt/violet/emerald/white) or #RRGGBB hex",
    )
    parser.add_argument(
        "--font",
        type=Path,
        default=Path(__file__).resolve().parent.parent / "launcher/app/src/main/res/font/inter.ttf",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=Path(__file__).resolve().parent / "bootanimation.zip",
    )
    parser.add_argument(
        "--preview",
        type=Path,
        default=None,
        help="Optional output path for a 4-frame contact sheet preview PNG",
    )
    args = parser.parse_args()

    if args.accent.startswith("#") and len(args.accent) == 7:
        accent = tuple(int(args.accent[i : i + 2], 16) for i in (1, 3, 5))
    else:
        accent = ACCENTS[args.accent.lower()]

    if not args.font.exists():
        raise FileNotFoundError(f"Font not found: {args.font}")

    base_img, (ring_cx, ring_cy), orbit_r, dot_r = build_base_frame(args.font)
    base_arr = np.array(base_img, dtype=np.uint8)

    args.out.parent.mkdir(parents=True, exist_ok=True)
    desc_txt = f"{WIDTH} {HEIGHT} {FPS}\np 0 0 part0\n"

    preview_indices = [12, 36, 68, 100]
    preview_imgs = []

    with zipfile.ZipFile(args.out, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.writestr("desc.txt", desc_txt)
        for idx in range(NUM_FRAMES):
            t = idx / float(NUM_FRAMES)  # [0, 1)
            arr = base_arr.copy()
            for k in range(5):
                # animation-delay: 0.14s * k
                u = (t - (k * 0.14) / LOOP_SEC) % 1.0
                angle_deg, opacity = orbit_state(u)
                # CSS top:0, left:50% rotated clockwise by angle_deg
                rad = math.radians(angle_deg - 90.0)
                dx = ring_cx + orbit_r * math.cos(rad)
                dy = ring_cy + orbit_r * math.sin(rad)
                draw_aa_circle(arr, dx, dy, dot_r, accent, opacity)

            frame_img = Image.fromarray(arr, mode="RGB")
            if idx in preview_indices:
                preview_imgs.append(frame_img.resize((360, 640), Image.Resampling.LANCZOS))

            # Quantize to 64-color palette for fast libpng decode + ~12 KB/frame size
            pal_img = frame_img.quantize(colors=64, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
            from io import BytesIO

            bio = BytesIO()
            pal_img.save(bio, format="PNG", optimize=True)
            zf.writestr(f"part0/{idx:04d}.png", bio.getvalue())

    size_kb = args.out.stat().st_size / 1024.0
    print(f"Wrote {args.out} ({NUM_FRAMES} frames @ {WIDTH}x{HEIGHT} {FPS}fps, {size_kb:.1f} KiB)")

    if args.preview and preview_imgs:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        pad = 24
        strip = Image.new("RGB", (len(preview_imgs) * 360 + (len(preview_imgs) + 1) * pad, 640 + 2 * pad), (0x14, 0x14, 0x16))
        for i, im in enumerate(preview_imgs):
            strip.paste(im, (pad + i * (360 + pad), pad))
        strip.save(args.preview, format="PNG")
        print(f"Wrote preview strip: {args.preview}")


if __name__ == "__main__":
    main()
