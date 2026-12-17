# -*- coding: utf-8 -*-
"""离线生成 512x384 透明底连绵山脉 PNG（2x 超采样绘制后降采样）。"""
import math, random
import numpy as np
from PIL import Image, ImageDraw

W, H = 512, 384
SS = 2

def _smooth(t):
    return t * t * (3.0 - 2.0 * t)

def value_noise(h, w, cell, rng):
    gy = h / float(cell) + 2
    gx = w / float(cell) + 2
    rows = int(math.ceil(gy)) + 1
    cols = int(math.ceil(gx)) + 1
    g = rng.random((rows, cols))
    y = np.arange(h, dtype=np.float32) / cell
    x = np.arange(w, dtype=np.float32) / cell
    y0 = np.floor(y).astype(int); x0 = np.floor(x).astype(int)
    fy = _smooth((y - y0).astype(np.float32)); fx = _smooth((x - x0).astype(np.float32))
    a = g[y0][:, x0]; b = g[y0][:, x0 + 1]
    c = g[y0 + 1][:, x0]; d = g[y0 + 1][:, x0 + 1]
    top = a + (b - a) * fx[None, :]
    bot = c + (d - c) * fx[None, :]
    return top + (bot - top) * fy[:, None]

def fbm(h, w, cell, octaves, rng, persistence=0.55, ridged=False):
    out = np.zeros((h, w), dtype=np.float32)
    amp = 1.0; norm = 0.0; c = float(cell)
    for i in range(octaves):
        n = value_noise(h, w, c, rng)
        if ridged:
            n = 1.0 - np.abs(n * 2.0 - 1.0)
        out += n * amp
        norm += amp
        amp *= persistence
        c = max(2.0, c * 0.5)
    return out / norm

def aniso_noise(h, w, cx, cy, rng):
    gy = h / float(cy) + 2; gx = w / float(cx) + 2
    rows = int(math.ceil(gy)) + 1; cols = int(math.ceil(gx)) + 1
    g = rng.random((rows, cols))
    y = np.arange(h, dtype=np.float32) / cy
    x = np.arange(w, dtype=np.float32) / cx
    y0 = np.floor(y).astype(int); x0 = np.floor(x).astype(int)
    fy = _smooth((y - y0).astype(np.float32)); fx = _smooth((x - x0).astype(np.float32))
    a = g[y0][:, x0]; b = g[y0][:, x0 + 1]
    c = g[y0 + 1][:, x0]; d = g[y0 + 1][:, x0 + 1]
    top = a + (b - a) * fx[None, :]; bot = c + (d - c) * fx[None, :]
    return top + (bot - top) * fy[:, None]

def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0 + 1e-6), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)

def mixc(a, b, t):
    return a[None, None, :] * (1.0 - t[..., None]) + b[None, None, :] * t[..., None]

def up2(arr):
    img = Image.fromarray(np.clip(arr * 255.0, 0, 255).astype(np.uint8), "L")
    img = img.resize((arr.shape[1] * 2, arr.shape[0] * 2), Image.BILINEAR)
    return np.array(img, dtype=np.float32) / 255.0

def ridge_profile(Wf, Hf, peaks, rng, jag=2.2, edge_fade=True):
    xs = np.arange(Wf, dtype=np.float32) * (W / float(Wf))
    warp = (up2(fbm(1, W, 90.0, 3, rng)[0:1])[0] - 0.5) * 26.0
    h = np.zeros(Wf, dtype=np.float32)
    for (cx, amp, w) in peaks:
        t = (xs + warp - cx) / w
        prof = amp * np.maximum(0.0, 1.0 - np.abs(t)) ** 1.30
        h = np.maximum(h, prof)
    if edge_fade:
        env = smoothstep(0.0, 0.07, xs / W) * smoothstep(0.0, 0.07, (W - 1 - xs) / W)
        h *= env
    # ridged multi-scale crags along the ridge
    rn = up2(fbm(H, W, 60.0, 3, rng, ridged=True)[0:1])[0]
    rn2 = up2(fbm(H, W, 9.0, 2, rng, ridged=True)[0:1])[0]
    scale = np.minimum(1.0, h / (H * 0.35))
    h = h + (rn - 0.5) * H * 0.09 * scale + (rn2 - 0.5) * H * 0.055 * scale
    h = np.maximum(0.0, h) * (Hf / float(H))
    if jag > 0:
        rngj = np.random.default_rng(rng.integers(1 << 30))
        h = h + (rngj.random(Wf) - 0.5) * jag * (h > 4.0)
    return h

# cached noise fields at final resolution
_CFG = {}

def layer_noise(seed):
    rng = np.random.default_rng(seed)
    return {
        "n1": fbm(H, W, 58.0, 4, rng),              # big rock variation
        "n2": fbm(H, W, 22.0, 3, rng, ridged=True), # crags
        "n3": fbm(H, W, 9.0, 2, rng),               # fine texture
        "gully": fbm(H, W, 28.0, 3, rng),
        "snow": fbm(H, W, 38.0, 4, rng),
        "crease": aniso_noise(H, W, 9.0, 46.0, rng),
        "crease2": aniso_noise(H, W, 22.0, 120.0, rng),
    }

def render_layer(Wf, Hf, peaks, rng, pal, snowline=0.60, snow_amt=0.92, trees=True,
                 back=False, lit_dir=1.0, haze=0.0, alpha_mul=1.0, noise_seed=1):
    nz = layer_noise(noise_seed)
    h = ridge_profile(Wf, Hf, peaks, rng, jag=1.0 if back else 2.2)
    xs = np.arange(Wf)
    ys = np.arange(Hf, dtype=np.float32)
    ridge = Hf - h
    Y = ys[:, None]
    X = xs[None, :] * (W / float(Wf))
    Yf = Y * (H / float(Hf))
    inside = (Y >= ridge[None, :]) & (h[None, :] > 1.0)

    # ridge slope -> sunlit left faces / shadowed right faces
    dh = np.zeros(Wf, dtype=np.float32)
    dh[2:-2] = (h[4:] - h[:-4]) / 4.0
    slope_s = np.convolve(dh, np.ones(9) / 9.0, mode='same')
    slope_n = np.clip(slope_s * 0.40, -1.0, 1.0) * lit_dir
    lit = 0.5 + 0.5 * slope_n

    depth = (Y - ridge[None, :]) / np.maximum(10.0, (Hf - ridge[None, :]))
    depth = np.clip(depth, 0.0, 1.0)

    # upsample cached noise (final res -> 2x)
    n1 = up2(nz["n1"]); n2 = up2(nz["n2"]); n3 = up2(nz["n3"])
    gully = up2(nz["gully"]); snown = up2(nz["snow"])
    crease = up2(nz["crease"]); crease2 = up2(nz["crease2"])

    # vertical-ish gullies / ribs stretched down the face
    ribs = fbm(Hf, Wf, 32.0, 2, rng)
    stri = 0.5 + 0.5 * np.sin(X * 0.11 + ribs * 5.0 + depth * 2.0)
    stri2 = 0.5 + 0.5 * np.sin(X * 0.31 - ribs * 6.0 - depth * 3.0)

    shade = lit * 0.78 + 0.22 * (1.0 - depth * 0.35)
    shade = np.clip(shade + (n1 - 0.5) * 0.12 + (n2 - 0.5) * 0.08 + (n3 - 0.5) * 0.04
                     + (crease2 - 0.5) * 0.26 + (crease - 0.5) * 0.10, 0.0, 1.0)
    dark = np.array(pal["dark"], dtype=np.float32)
    mid = np.array(pal["mid"], dtype=np.float32)
    lightc = np.array(pal["lit"], dtype=np.float32)
    rock = mixc(dark, mid, np.clip(shade * 1.7, 0, 1))
    rock = mixc(rock, lightc, np.clip((shade - 0.52) * 1.9, 0, 1))
    # strata bands (broad rock layers)
    band = np.sin(Yf * 0.13 + (X * 0.012) + n1 * 7.0 + depth * 2.0)
    rock = mixc(rock, dark * 0.85, smoothstep(0.45, 0.95, 0.5 - 0.5 * band) * 0.22)
    band2 = np.sin(Yf * 0.29 - n2 * 4.0 + X * 0.02)
    rock = mixc(rock, lightc, smoothstep(0.72, 1.0, 0.5 + 0.5 * band2) * 0.06)
    # irregular rain gullies / dark crevices stretched down the face
    crack = smoothstep(0.62, 0.90, crease) * (0.30 + 0.70 * depth)
    rock = mixc(rock, dark * 0.66, crack * 0.12)
    crack2 = smoothstep(0.70, 0.93, crease2) * 0.5
    rock = mixc(rock, dark * 0.78, crack2 * 0.06)
    # warm sunlit rock faces
    warm = np.array([168, 152, 126], dtype=np.float32)
    rock = mixc(rock, warm, np.clip((lit - 0.58) * 1.5, 0, 1) * (0.16 + 0.16 * n2))

    # snow: only high elevation, ragged snowline, some couloirs below
    elev = (H - Yf) / float(H)
    snowline_frac = snowline  # elevation fraction where snow starts
    snow_thresh = snowline_frac + (snown - 0.5) * 0.14
    tall = h[None, :] > H * 0.34
    snow_mask = (elev > snow_thresh) & tall & inside
    # couloir streaks below snowline (thin, following gullies)
    couloir = smoothstep(0.60, 0.86, 0.5 + 0.5 * np.sin(X * 0.19 + gully * 7.0 - depth * 4.0))
    below = inside & (elev > snow_thresh - 0.12) & (couloir > 0.72) & (h[None, :] > H * 0.48)
    snow_mask = snow_mask | below
    snow_sh = np.array(pal["snow_sh"], dtype=np.float32)
    snow_lit = np.array(pal["snow_lit"], dtype=np.float32)
    snow = mixc(snow_sh, snow_lit, np.clip(lit * 0.92 + (n2 - 0.5) * 0.18, 0.0, 1.0))
    snow = mixc(snow, np.array([112, 138, 172], dtype=np.float32), np.clip((0.30 - lit) * 1.8, 0, 0.6))
    # rock showing on very steep spots
    rock_through = inside & snow_mask & (crease2 > 0.78) & (lit < 0.50)
    snow = mixc(snow, rock, 0.30 * rock_through)
    col = mixc(rock, snow, snow_mask.astype(np.float32) * snow_amt)

    # vegetation at the foot: only bottom band
    if trees:
        veg_top = H * 0.86 + (n1 - 0.5) * 22.0 + (n2 - 0.5) * 10.0
        veg = smoothstep(veg_top - 12, veg_top + 22, Yf) * 0.72
        grass = np.array([48, 84, 50], dtype=np.float32)
        darker_green = np.array([28, 54, 36], dtype=np.float32)
        gcol = mixc(darker_green, grass, np.clip(lit * 0.7 + (n2 - 0.5) * 0.35, 0, 1))
        col = mixc(col, gcol, veg)

    if back:
        hz = np.array(pal.get("haze", [104, 132, 158]), dtype=np.float32)
        col = col * (1.0 - haze) + hz[None, None, :] * haze

    # slightly darker toward base for depth
    base_dark = smoothstep(0.78, 1.0, depth) * 0.20
    col = mixc(col, np.array([20, 32, 40], dtype=np.float32), base_dark)

    alpha = inside.astype(np.float32) * alpha_mul
    out = np.zeros((Hf, Wf, 4), dtype=np.float32)
    out[..., :3] = np.clip(col, 0, 255)
    out[..., 3] = alpha * 255.0
    return out

def add_pines(rgba, rng, n, min_h=8, max_h=30):
    Hf, Wf = rgba.shape[:2]
    img = Image.fromarray(rgba.astype(np.uint8), "RGBA")
    d = ImageDraw.Draw(img, "RGBA")
    palette = [(16, 34, 28), (22, 44, 31), (28, 56, 37), (34, 68, 43)]
    k = Hf / 768.0
    row_alpha = rgba[Hf - 3, :, 3]
    solid = np.where(row_alpha > 120)[0]
    if solid.size < 10:
        return rgba
    x_lo, x_hi = int(solid.min()) + int(Wf * 0.02), int(solid.max()) - int(Wf * 0.02)
    if x_hi <= x_lo:
        return rgba
    for i in range(n):
        tx = rng.uniform(max(0, x_lo), min(Wf - 1, x_hi))
        by = Hf * rng.uniform(0.86, 0.985)
        th = rng.uniform(min_h, max_h) * k
        tw = th * rng.uniform(0.30, 0.42)
        col = palette[rng.randrange(len(palette))]
        tiers = 3
        for t in range(tiers):
            f0 = t / float(tiers)
            y0 = by - th + th * f0 * 0.70
            y1 = y0 + th * 0.46
            hw = tw * (0.30 + 0.70 * (f0 + 0.6) / tiers)
            d.polygon([(tx, y0), (tx - hw, y1), (tx + hw, y1)], fill=(col[0], col[1], col[2], 255))
            hi = (min(255, col[0] + 14), min(255, col[1] + 28), min(255, col[2] + 15), 255)
            d.line([(tx, y0 + 1.5 * k), (tx - hw * 0.70, y1)], fill=hi, width=max(1, int(round(1.4 * k))))
        d.line([(tx, by - th * 0.10), (tx, by)], fill=(22, 18, 14, 255), width=max(1, int(round(1.6 * k))))
    return np.array(img, dtype=np.float32)

def make_mountain(seed, variant=0):
    rng = np.random.default_rng(seed)
    Wf, Hf = W * SS, H * SS
    base = (0.50, 0.54, 0.62)
    layouts = [
        [(0.48, 0.86, 0.34), (0.22, 0.62, 0.32), (0.78, 0.68, 0.32), (0.04, 0.40, 0.20), (0.96, 0.42, 0.20)],
        [(0.40, 0.88, 0.34), (0.64, 0.74, 0.34), (0.20, 0.62, 0.30), (0.86, 0.50, 0.24), (0.02, 0.38, 0.20)],
        [(0.56, 0.86, 0.35), (0.30, 0.72, 0.32), (0.80, 0.64, 0.30), (0.10, 0.46, 0.22), (0.96, 0.38, 0.18)],
        [(0.36, 0.84, 0.33), (0.62, 0.90, 0.33), (0.84, 0.66, 0.30), (0.16, 0.52, 0.24), (0.02, 0.36, 0.18)],
        [(0.50, 0.82, 0.38), (0.20, 0.68, 0.32), (0.78, 0.70, 0.32), (0.93, 0.52, 0.22), (0.06, 0.48, 0.22)],
    ]
    lay = [base] + layouts[variant % len(layouts)]
    # broad rolling shoulders (not isolated needles)
    subs = []
    for _ in range(3):
        subs.append((rng.uniform(0.18, 0.82), rng.uniform(0.44, 0.60), rng.uniform(0.18, 0.28)))
    lay = lay + subs
    peaks_main = [(cx * W, amp * H, w * W) for (cx, amp, w) in lay]
    # front spurs (lower overlapping ridges, no snow) to break the wall and add depth
    sp1 = [(0.50 * W, 0.44 * H, 0.58 * W), (0.18 * W, 0.40 * H, 0.30 * W), (0.82 * W, 0.38 * H, 0.30 * W)]
    sp2 = [(0.50 * W, 0.34 * H, 0.64 * W), (0.14 * W, 0.30 * H, 0.28 * W), (0.86 * W, 0.28 * H, 0.28 * W)]
    peaks_back = [
        (0.28 * W + rng.uniform(-0.05, 0.05) * W, 0.52 * H, 0.25 * W),
        (0.60 * W + rng.uniform(-0.05, 0.05) * W, 0.58 * H, 0.28 * W),
        (0.86 * W, 0.42 * H, 0.20 * W),
    ]
    front_pal = {
        "dark": [44, 52, 60], "mid": [106, 110, 110], "lit": [182, 178, 160],
        "snow_lit": [246, 250, 255], "snow_sh": [174, 196, 220],
    }
    spur_pal = {
        "dark": [36, 48, 44], "mid": [78, 90, 82], "lit": [132, 140, 118],
        "snow_lit": [230, 236, 236], "snow_sh": [164, 182, 192],
    }
    back_pal = {
        "dark": [58, 78, 100], "mid": [90, 112, 132], "lit": [134, 154, 170],
        "snow_lit": [214, 226, 236], "snow_sh": [152, 172, 194],
        "haze": [108, 138, 164],
    }
    back = render_layer(Wf, Hf, peaks_back, rng, back_pal, snowline=0.66, snow_amt=0.38,
                        trees=False, back=True, lit_dir=1.0, haze=0.52, noise_seed=seed + 1)
    main = render_layer(Wf, Hf, peaks_main, rng, front_pal, snowline=0.59, snow_amt=0.97,
                        trees=True, back=False, lit_dir=1.0, noise_seed=seed + 2)
    sp1_img = render_layer(Wf, Hf, sp1, rng, spur_pal, snowline=0.95, snow_amt=0.0,
                           trees=True, back=False, lit_dir=1.0, noise_seed=seed + 3)
    sp2_img = render_layer(Wf, Hf, sp2, rng, spur_pal, snowline=0.98, snow_amt=0.0,
                           trees=True, back=False, lit_dir=1.0, noise_seed=seed + 4)
    out = np.zeros((Hf, Wf, 4), dtype=np.float32)
    for layer in (back, main, sp1_img, sp2_img):
        a = layer[..., 3:4] / 255.0
        out[..., :3] = layer[..., :3] * a + out[..., :3] * (1.0 - a)
        out[..., 3:4] = a * 255.0 + out[..., 3:4] * (1.0 - a)
    out = add_pines(out, random.Random(seed + 12345), 360, min_h=8, max_h=24)

    img = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")
    img = img.resize((W, H), Image.LANCZOS)
    arr = np.array(img, dtype=np.float32)
    # 左右及底部羽化，避免看上去像一张方形贴图贴在地图上（山脚自然融入林地）
    fx = np.arange(W, dtype=np.float32)[None, :]
    fy = np.arange(H, dtype=np.float32)[:, None]
    edge = smoothstep(0.0, 34.0, fx) * smoothstep(0.0, 34.0, W - 1 - fx)
    # 山脚羽化，带一点不规则
    rngf = np.random.default_rng(seed + 777)
    bottom_noise = (rngf.random(W).astype(np.float32) - 0.5) * 16.0
    bottom = np.clip((H - 1 - fy - bottom_noise[None, :]) / 26.0, 0.0, 1.0)
    bottom = bottom * bottom * (3 - 2 * bottom)
    arr[..., 3] = arr[..., 3] * edge * bottom
    a = arr[..., 3]
    a[a < 10] = 0
    arr[..., 3] = a
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")

if __name__ == "__main__":
    import os, sys
    outdir = os.path.join(os.path.dirname(__file__), "..", "..", "assets", "sprites")
    os.makedirs(outdir, exist_ok=True)
    variants = [int(x) for x in sys.argv[1:]] or list(range(5))
    for v in variants:
        im = make_mountain(7000 + v * 31, v)
        im.save(os.path.join(outdir, "mountain_range_hi_%d.png" % v))
        print("mountain", v)
