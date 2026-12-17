# -*- coding: utf-8 -*-
"""离线生成 8 帧 640x640 无缝海面波浪叠加贴图（透明 PNG）。"""
import math, os
import numpy as np
from PIL import Image

S = 640
SS = 2
FRAMES = 8

# (kx, ky, amplitude, phase, cycles_per_loop)
TRAINS = [
    (2, 1, 0.42, 0.35, 1),
    (1, 3, 0.32, 1.70, 1),
    (4, -1, 0.26, 2.60, 1),
    (3, 4, 0.20, 0.85, 2),
    (5, 2, 0.16, 1.45, 2),
    (2, -5, 0.12, 2.20, 2),
    (7, 3, 0.08, 0.55, 3),
    (9, -4, 0.06, 1.35, 3),
    (12, 5, 0.04, 2.75, 4),
    (16, -7, 0.028, 0.15, 4),
]

def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0 + 1e-6), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)

def build_fields(X, Y):
    """X,Y in texture pixel coords (supersampled)."""
    u = X / float(S * SS)
    v = Y / float(S * SS)
    h = np.zeros_like(u, dtype=np.float32)
    for (kx, ky, amp, ph, cyc) in TRAINS:
        h += amp * np.cos(2.0 * math.pi * (kx * u + ky * v) + ph)
    # periodic domain warp to break mechanical regularity (all integer freqs)
    wu = 0.022 * np.sin(2.0 * math.pi * (2 * u + 3 * v) + 0.7)
    wv = 0.022 * np.sin(2.0 * math.pi * (3 * u - 2 * v) + 1.9)
    return u, v, h, wu, wv

def make_frame(frame):
    W = S * SS
    xs = np.arange(W, dtype=np.float32)
    ys = np.arange(W, dtype=np.float32)
    X, Y = np.meshgrid(xs, ys)
    u, v, h0, wu, wv = build_fields(X, Y)
    # re-evaluate with warp (slightly shifted fields), then sharpen crests
    h = np.zeros_like(u, dtype=np.float32)
    for (kx, ky, amp, ph, cyc) in TRAINS:
        h += amp * np.cos(2.0 * math.pi * (kx * (u + wu) + ky * (v + wv)) + ph
                          + 2.0 * math.pi * cyc * frame / 8.0)
    # normalize & make crests sharper than troughs
    hn = h / 1.62
    hp = np.sign(hn) * np.abs(hn) ** 0.82
    # gradients (texture space), using rolled arrays to stay periodic
    dhdx = (np.roll(hp, -1, axis=1) - np.roll(hp, 1, axis=1)) * 0.5
    dhdy = (np.roll(hp, -1, axis=0) - np.roll(hp, 1, axis=0)) * 0.5
    # scale gradient into a surface normal; light from upper-left
    k = 36.0
    nx, ny, nz = -dhdx * k, -dhdy * k, np.ones_like(hp)
    ln = np.sqrt(nx * nx + ny * ny + nz * nz)
    nx /= ln; ny /= ln; nz /= ln
    lx, ly, lz = -0.42, -0.58, 0.70
    ndl = nx * lx + ny * ly + nz * lz
    spec = np.clip(ndl, 0.0, 1.0) ** 22.0
    # broad soft lit faces
    soft = smoothstep(0.18, 0.85, ndl)
    # whitecaps / foam on highest crests; elongated, subtle
    foam = smoothstep(0.50, 0.86, hp + 0.22 * soft)
    # sparkle: narrow specular glints
    glint = smoothstep(0.58, 0.90, spec)
    # dark troughs
    trough = smoothstep(0.34, 0.85, -hp)
    # smooth fine ripple from mid-frequency waves only (avoid high-freq moire)
    fine = np.zeros_like(u, dtype=np.float32)
    for (kx, ky, amp, ph, cyc) in [(7, 3, 0.45, 0.4, 2), (9, -4, 0.35, 1.7, 2), (12, 5, 0.20, 2.4, 3)]:
        fine += amp * np.cos(2.0 * math.pi * (kx * (u + wu * 1.4) + ky * (v + wv * 1.4)) + ph
                             + 2.0 * math.pi * cyc * frame / 8.0)
    fine = fine / 1.0
    glint2 = smoothstep(0.55, 0.95, fine * 0.45 + spec * 1.0)

    # compose RGBA: transparent base, light/dark overlays
    r = np.zeros_like(h, dtype=np.float32)
    g = np.zeros_like(h, dtype=np.float32)
    b = np.zeros_like(h, dtype=np.float32)
    a = np.zeros_like(h, dtype=np.float32)

    def over(color, alpha):
        nonlocal r, g, b, a
        alpha = np.clip(alpha, 0.0, 1.0)
        # straight-alpha over
        out_a = alpha + a * (1.0 - alpha)
        r = (color[0] * alpha + r * a * (1.0 - alpha)) / np.maximum(out_a, 1e-5)
        g = (color[1] * alpha + g * a * (1.0 - alpha)) / np.maximum(out_a, 1e-5)
        b = (color[2] * alpha + b * a * (1.0 - alpha)) / np.maximum(out_a, 1e-5)
        a = out_a

    # dark troughs
    over((4, 22, 44), trough * 0.44)
    # cool blue face shading with fine ripple modulation
    ripple = fine * 0.5 + 0.5
    over((76, 146, 178), (soft * (0.55 + 0.45 * ripple)) * 0.34)
    over((124, 184, 208), smoothstep(0.45, 0.95, soft * 0.72 + ripple * 0.38) * 0.24)
    # pale crest bands
    over((172, 214, 226), foam * 0.34)
    over((148, 198, 216), smoothstep(0.40, 0.85, hp) * 0.20)
    # bright specular glints
    over((224, 243, 250), glint * 0.85)
    over((196, 230, 240), glint2 * 0.46)
    # foam lines along very top crests
    over((238, 250, 252), smoothstep(0.80, 1.0, hp) * 0.70)

    rgba = np.stack([np.clip(r, 0, 255), np.clip(g, 0, 255), np.clip(b, 0, 255), a * 255.0], axis=-1)
    img = Image.fromarray(rgba.astype(np.uint8), "RGBA")
    if SS != 1:
        img = img.resize((S, S), Image.LANCZOS)
    return img

def main():
    outdir = os.path.join(os.path.dirname(__file__), "..", "..", "assets", "sprites")
    os.makedirs(outdir, exist_ok=True)
    import sys
    frames = [int(x) for x in sys.argv[1:]] or list(range(FRAMES))
    for f in frames:
        img = make_frame(f)
        img.save(os.path.join(outdir, "sea_wave_%d.png" % f))
        print("sea frame", f)
    # preview: 3x3 tiled frames on a deep sea colour
    for f in frames[:2]:
        im = Image.open(os.path.join(outdir, "sea_wave_%d.png" % f))
        bg = Image.new("RGBA", (S * 3, S * 3), (18, 58, 94, 255))
        for y in range(3):
            for x in range(3):
                bg.alpha_composite(im, (x * S, y * S))
        bg.resize((960, 960), Image.LANCZOS).save(
            os.path.join(os.path.dirname(__file__), "..", "preview", "sea_tile_%d.png" % f))

if __name__ == "__main__":
    main()
