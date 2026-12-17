# -*- coding: utf-8 -*-
"""离线生成 256 张 48px 河道拼接贴图（透明底）与 8 帧 384x384 流动贴图。"""
import math, os, random
import numpy as np
from PIL import Image

S = 48          # tile size
SS = 2          # supersample for masks
FRAME = 384     # river flow frame size (8 tiles)
FRAMES = 8

# bits: N=1, NE=2, E=4, SE=8, S=16, SW=32, W=64, NW=128
DIRS = [
    (1, 0, -1, True),   # N: endpoint (cx, 0)
    (2, 1, -1, False),  # NE: corner (S, 0)
    (4, 1, 0, True),    # E: (S, cy)
    (8, 1, 1, False),   # SE
    (16, 0, 1, True),   # S
    (32, -1, 1, False), # SW
    (64, -1, 0, True),  # W
    (128, -1, -1, False),# NW
]

def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0 + 1e-6), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)

def endpoint_for(bit, cx, cy, w):
    ex, ey = cx, cy
    if bit == 1:   ex, ey = cx, 0.0
    elif bit == 2: ex, ey = w, 0.0
    elif bit == 4: ex, ey = w, cy
    elif bit == 8: ex, ey = w, w
    elif bit == 16: ex, ey = cx, w
    elif bit == 32: ex, ey = 0.0, w
    elif bit == 64: ex, ey = 0.0, cy
    elif bit == 128: ex, ey = 0.0, 0.0
    return ex, ey

def bezier_points(p0, p1, p2, n):
    ts = np.linspace(0.0, 1.0, n, dtype=np.float32)
    pts = []
    for t in ts:
        a = (1 - t) ** 2; b = 2 * (1 - t) * t; c = t * t
        pts.append((a * p0[0] + b * p1[0] + c * p2[0], a * p0[1] + b * p1[1] + c * p2[1]))
    return pts

def dist_to_segments(px, py, pts, widths):
    """Return (signed_distance, t_param, local_width) with negative inside water."""
    best = np.full(px.shape, 1e9, dtype=np.float32)
    bestt = np.zeros(px.shape, dtype=np.float32)
    bestw = np.full(px.shape, 7.5, dtype=np.float32)
    n = len(pts) - 1
    for i in range(n):
        x0, y0 = pts[i]; x1, y1 = pts[i + 1]
        dx, dy = x1 - x0, y1 - y0
        l2 = dx * dx + dy * dy + 1e-9
        t = np.clip(((px - x0) * dx + (py - y0) * dy) / l2, 0.0, 1.0)
        qx = x0 + t * dx - px; qy = y0 + t * dy - py
        d = np.sqrt(qx * qx + qy * qy)
        w = widths[i] + (widths[i + 1] - widths[i]) * t
        sd = d - w
        mask = sd < best
        best = np.where(mask, sd, best)
        tt = (i + t) / n
        bestt = np.where(mask, tt, bestt)
        bestw = np.where(mask, w, bestw)
    return best, bestt, bestw

def make_river_tile(mask):
    wpx = S * SS
    xs = (np.arange(wpx, dtype=np.float32) + 0.5) / SS
    ys = (np.arange(wpx, dtype=np.float32) + 0.5) / SS
    X, Y = np.meshgrid(xs, ys)
    rng = random.Random(9000 + mask * 37)
    cx = S * 0.5 + rng.uniform(-1.4, 1.4)
    cy = S * 0.5 + rng.uniform(-1.4, 1.4)
    bits = [b for b in (1, 2, 4, 8, 16, 32, 64, 128) if mask & b]
    sd = np.full(X.shape, 1e9, dtype=np.float32)
    tpar = np.zeros(X.shape, dtype=np.float32)
    lw = np.full(X.shape, 7.0, dtype=np.float32)
    if bits:
        for bit in bits:
            ex, ey = endpoint_for(bit, cx, cy, S)
            # control point: slight perpendicular bend for organic channel
            mx, my = (ex + cx) * 0.5, (ey + cy) * 0.5
            dx, dy = cx - ex, cy - ey
            ln = math.sqrt(dx * dx + dy * dy) + 1e-6
            bend = rng.uniform(-2.6, 2.6)
            px_ = mx + (-dy / ln) * bend
            py_ = mx * 0 + my + (dx / ln) * bend
            pts = bezier_points((ex, ey), (px_, py_), (cx, cy), 9)
            # width: constant at endpoint for seamless joins, a bit wider at center
            w0 = 6.2
            w1 = 7.3 + rng.uniform(0.0, 2.0)
            widths = []
            for i in range(len(pts)):
                t = i / (len(pts) - 1.0)
                widths.append(w0 + (w1 - w0) * (t ** 1.2))
            sd2, t2, lw2 = dist_to_segments(X, Y, pts, widths)
            take = sd2 < sd
            sd = np.where(take, sd2, sd)
            tpar = np.where(take, t2, tpar)
            lw = np.where(take, lw2, lw)
    else:
        # source/spring: small round pool
        r = 8.0
        d = np.sqrt((X - cx) ** 2 + (Y - cy) ** 2)
        sd = d - r
        lw = np.full(X.shape, r, dtype=np.float32)

    # noise for organic bank / color variation
    rngn = np.random.default_rng(700 + mask)
    def vnoise(cell):
        g = rngn.random((int(S / cell) + 4, int(S / cell) + 4)).astype(np.float32)
        fx = X / cell; fy = Y / cell
        x0 = np.floor(fx).astype(int); y0 = np.floor(fy).astype(int)
        tx = fx - x0; ty = fy - y0
        tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty)
        a = g[y0, x0]; b = g[y0, x0 + 1]; c = g[y0 + 1, x0]; d = g[y0 + 1, x0 + 1]
        return (a + (b - a) * tx) * (1 - ty) + (c + (d - c) * tx) * ty
    n1 = vnoise(11.0)
    n2 = vnoise(5.0)

    # bank (muddy edge) sits around the channel; overlay is transparent outside it
    bank_sd = sd - 2.9 - (n1 - 0.5) * 1.2
    bank_alpha = np.clip(0.5 - bank_sd / 1.4, 0.0, 1.0)
    # water alpha (anti-aliased)
    water_alpha = np.clip(0.5 - sd / 1.15, 0.0, 1.0)
    # colours
    # water: depth from edge (0) to middle (1), deep teal-blue, clear
    depth = np.clip(-sd / np.maximum(lw, 1.0), 0.0, 1.0)
    edge = np.array([34, 108, 126], dtype=np.float32)
    mid = np.array([72, 162, 174], dtype=np.float32)
    cwater = edge[None, None, :] * (1 - depth[..., None] ** 0.65) + mid[None, None, :] * (depth[..., None] ** 0.65)
    cwater = cwater + (n2[..., None] - 0.5) * np.array([8, 10, 10], dtype=np.float32)
    # subtle static flow streaks along the channel: cross-channel banding that is elongated
    # longitudinal flow lines parallel to the banks (uses lateral distance, not cross-channel bands)
    streak = 0.5 + 0.5 * np.sin((-sd) * 2.15 + (n1 - 0.5) * 4.0 + tpar * 0.9)
    foam = smoothstep(0.74, 0.97, streak) * smoothstep(0.22, 0.92, depth) * 0.26
    cwater = cwater * (1 - foam[..., None]) + np.array([195, 232, 232], dtype=np.float32)[None, None, :] * foam[..., None]
    # shiny edge line / shore foam
    edge_foam = smoothstep(0.30, 0.02, np.abs(sd + 0.4)) * (0.35 + 0.45 * n2)
    cwater = cwater * (1 - edge_foam[..., None] * 0.5) + np.array([190, 228, 228], dtype=np.float32)[None, None, :] * (edge_foam[..., None] * 0.5)
    # bank colours: wet dark mud near water -> dry earth further out
    bmix = np.clip((sd - 0.2) / 2.9, 0.0, 1.0)
    wet = np.array([74, 66, 46], dtype=np.float32)
    dry = np.array([126, 110, 76], dtype=np.float32)
    cbank = wet[None, None, :] * (1 - bmix[..., None]) + dry[None, None, :] * bmix[..., None]
    cbank = cbank + (n1[..., None] - 0.5) * np.array([18, 17, 12], dtype=np.float32)
    # compose bank under water
    r = np.zeros(X.shape, dtype=np.float32); g = np.zeros_like(r); b = np.zeros_like(r); a = np.zeros_like(r)
    # bank over
    a = bank_alpha.copy()
    r = cbank[..., 0]; g = cbank[..., 1]; b = cbank[..., 2]
    # water over bank
    wa = water_alpha
    out_a = wa + a * (1 - wa)
    r = np.where(out_a > 1e-4, (cwater[..., 0] * wa + r * a * (1 - wa)) / np.maximum(out_a, 1e-4), r)
    g = np.where(out_a > 1e-4, (cwater[..., 1] * wa + g * a * (1 - wa)) / np.maximum(out_a, 1e-4), g)
    b = np.where(out_a > 1e-4, (cwater[..., 2] * wa + b * a * (1 - wa)) / np.maximum(out_a, 1e-4), b)
    a = out_a
    rgba = np.stack([r, g, b, a * 255.0], axis=-1)
    img = Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), "RGBA").resize((S, S), Image.LANCZOS)
    return img

def make_flow_sheet():
    out = Image.new("RGBA", (FRAME * 4, FRAME * 2), (0, 0, 0, 0))
    Sf = FRAME * 2  # supersample
    ys = np.arange(Sf, dtype=np.float32)
    xs = np.arange(Sf, dtype=np.float32)
    X, Y = np.meshgrid(xs, ys)
    u = X / float(Sf); v = Y / float(Sf)
    # elongated streaks along x (u): high ky, low kx
    trains = [
        (1, 9, 0.55, 0.3, 2),
        (2, 14, 0.42, 1.4, 2),
        (1, 19, 0.34, 2.2, 3),
        (3, 7, 0.30, 0.7, 1),
        (2, 25, 0.22, 1.9, 4),
        (4, 11, 0.20, 2.7, 2),
        (1, 33, 0.14, 0.9, 4),
        (5, -9, 0.16, 1.1, 2),
        (6, 17, 0.12, 2.4, 3),
    ]
    for f in range(FRAMES):
        h = np.zeros_like(u)
        for (kx, ky, amp, ph, cyc) in trains:
            h += amp * np.cos(2 * math.pi * (kx * u + ky * v) + ph + 2 * math.pi * cyc * f / 8.0)
        h = h / 1.9
        # warped flow
        wu = 0.012 * np.sin(2 * math.pi * (2 * v + u) + 0.5)
        # elongated specular streaks
        streak = smoothstep(0.50, 0.86, h + 0.25 * np.sin(2 * math.pi * (v * 31 + u * 2) + f * 1.1 + h * 3))
        fine = smoothstep(0.62, 0.90, h * 0.8 + 0.35 * np.cos(2 * math.pi * (v * 47 - u * 3) + f * 1.7))
        trough = smoothstep(0.35, 0.85, -h)
        a = np.clip(streak * 0.34 + fine * 0.28, 0.0, 0.62)
        # colour: pale cyan-white highlights
        r = np.full_like(a, 214.0); g = np.full_like(a, 242.0); b = np.full_like(a, 244.0)
        # dark currents mixed in troughs
        tm = np.clip(trough * 0.20, 0.0, 0.20)
        r = r * (1 - tm) + 30 * tm; g = g * (1 - tm) + 94 * tm; b = b * (1 - tm) + 106 * tm
        # keep alpha soft at edges (texture is periodic, no edge)
        rgba = np.stack([r, g, b, a * 255.0], axis=-1)
        im = Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), "RGBA").resize((FRAME, FRAME), Image.LANCZOS)
        out.paste(im, ((f % 4) * FRAME, (f // 4) * FRAME))
    return out

def make_river_water():
    """可无缝平铺的简洁河水底纹（384x384 不透明 PNG），配合平滑河道场裁剪出弯曲河道。"""
    Sf = 768
    ys = np.arange(Sf, dtype=np.float32)
    xs = np.arange(Sf, dtype=np.float32)
    X, Y = np.meshgrid(xs, ys)
    u = X / float(Sf); v = Y / float(Sf)
    trains = [(1, 7, 0.5, 0.3, 1), (2, 11, 0.35, 1.4, 2), (1, 15, 0.25, 2.2, 2),
              (3, 5, 0.3, 0.7, 1), (4, 9, 0.18, 2.7, 2), (2, 21, 0.14, 0.9, 3)]
    h = np.zeros_like(u)
    for (kx, ky, amp, ph, cyc) in trains:
        h += amp * np.cos(2 * math.pi * (kx * u + ky * v) + ph)
    h = h / 1.7
    dhdx = (np.roll(h, -1, axis=1) - np.roll(h, 1, axis=1)) * 0.5
    dhdy = (np.roll(h, -1, axis=0) - np.roll(h, 1, axis=0)) * 0.5
    k = 26.0
    nx, ny, nz = -dhdx * k, -dhdy * k, np.ones_like(h)
    ln = np.sqrt(nx * nx + ny * ny + nz * nz)
    nx /= ln; ny /= ln; nz /= ln
    ndl = nx * -0.40 + ny * -0.55 + nz * 0.72
    soft = smoothstep(0.15, 0.85, ndl)
    foam = smoothstep(0.55, 0.90, h + 0.15 * soft)
    trough = smoothstep(0.35, 0.85, -h)
    # river water colours: teal green-blue, lighter at surface highlights
    edge = np.array([38, 112, 128], dtype=np.float32)
    mid = np.array([74, 160, 170], dtype=np.float32)
    c = edge[None, None, :] * (1 - soft[..., None]) + mid[None, None, :] * soft[..., None]
    c = c * (1 - trough[..., None] * 0.22) + np.array([22, 78, 96], dtype=np.float32)[None, None, :] * (trough[..., None] * 0.22)
    c = c * (1 - foam[..., None] * 0.40) + np.array([210, 240, 240], dtype=np.float32)[None, None, :] * (foam[..., None] * 0.40)
    # subtle longitudinal streak lines (along x)
    line = 0.5 + 0.5 * np.sin(2 * math.pi * (v * 34.0 + u * 2.0) + h * 2.0)
    c = c * (1 - (smoothstep(0.72, 0.95, line) * 0.16)[..., None]) + np.array([228, 248, 248], dtype=np.float32)[None, None, :] * (smoothstep(0.72, 0.95, line) * 0.16)[..., None]
    rgba = np.concatenate([np.clip(c, 0, 255), np.full_like(u, 255)[..., None]], axis=-1)
    im = Image.fromarray(rgba.astype(np.uint8), "RGBA").resize((384, 384), Image.LANCZOS)
    return im

def preview(river_tiles):
    # 4-connected winding river across a 16x8 grass field (no diagonal-only links)
    Wc, Hc = 16, 8
    bg = Image.open(os.path.join(os.path.dirname(__file__), "..", "..", "assets", "sprites", "tile_grass_hi_0.png")).convert("RGBA")
    img = Image.new("RGBA", (Wc * S, Hc * S), (0, 0, 0, 255))
    for y in range(Hc):
        for x in range(Wc):
            img.alpha_composite(bg, (x * S, y * S))
    cells = set()
    y = Hc // 2
    for x in range(Wc):
        target = round(Hc * 0.5 + 2.0 * math.sin(x * 0.62) + 0.5 * math.sin(x * 1.35))
        target = max(1, min(Hc - 2, target))
        if target != y:
            for yy in range(min(y, target), max(y, target) + 1):
                cells.add((x, yy))
            y = target
        cells.add((x, y))
    for (x, y) in sorted(cells):
        mask = 0
        for (dx, dy, bit) in [(0, -1, 1), (1, 0, 4), (0, 1, 16), (-1, 0, 64)]:
            if (x + dx, y + dy) in cells:
                mask |= bit
        img.alpha_composite(river_tiles[mask], (x * S, y * S))
    img.resize((Wc * S * 2, Hc * S * 2), Image.LANCZOS).save(
        os.path.join(os.path.dirname(__file__), "..", "preview", "river_preview.png"))

def main():
    import sys
    outdir = os.path.join(os.path.dirname(__file__), "..", "..", "assets", "sprites")
    os.makedirs(outdir, exist_ok=True)
    # 河道改为平滑距离场渲染，不再输出 256 张河道拼接瓦片；仅保留预览用的内存图
    tiles = [make_river_tile(mask) for mask in range(256)]
    print("river tiles generated (not saved)")
    flow = make_flow_sheet()
    flow.save(os.path.join(outdir, "riverflow.png"))
    print("river flow sheet")
    make_river_water().save(os.path.join(outdir, "river_water.png"))
    print("river water texture")
    preview(tiles)

if __name__ == "__main__":
    main()
