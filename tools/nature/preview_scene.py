# -*- coding: utf-8 -*-
"""离线仿照 GameView 合成地图预览（用于检查海/河/山画面，不是游戏截图）。"""
import math, os, sys
from collections import deque
import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SP = os.path.join(ROOT, "assets", "sprites")
PREV = os.path.join(ROOT, "tools", "preview")
COLS, ROWS, TILE, F = 320, 200, 24, 3
DEEP, OCEAN, SHALLOW, RIVER, BEACH, GRASS, FOREST, ROCK, GRAVE, BRIDGE, LAKE = range(11)

def is_sea(t): return t in (DEEP, OCEAN, SHALLOW, LAKE)
def smooth01(t):
    t = np.clip(t, 0.0, 1.0)
    return t * t * (3 - 2 * t)

def load_png(name):
    return Image.open(os.path.join(SP, name)).convert("RGBA")

def bilinear_cells(arr, yy, xx):
    """arr[rows,cols] sampled at cell coords (xx,yy) where cell center is c+0.5."""
    h, w = arr.shape
    sx = xx - 0.5; sy = yy - 0.5
    x0 = np.floor(sx).astype(np.int32); y0 = np.floor(sy).astype(np.int32)
    fx = sx - x0; fy = sy - y0
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
    def get(xi, yi):
        ok = (xi >= 0) & (xi < w) & (yi >= 0) & (yi < h)
        xi2 = np.clip(xi, 0, w - 1); yi2 = np.clip(yi, 0, h - 1)
        return np.where(ok, arr[yi2, xi2], 0).astype(np.float32)
    return (get(x0, y0) * (1 - fx) * (1 - fy) + get(x0 + 1, y0) * fx * (1 - fy)
            + get(x0, y0 + 1) * (1 - fx) * fy + get(x0 + 1, y0 + 1) * fx * fy)

def bilinear_color(colors, weights, yy, xx):
    """colors[rows,cols] float (r,g,b) or int; here use 3 separate arrays weighted."""
    pass

def main(seed=12345, tile_px=40, crop_w=36, crop_h=20):
    data = np.fromfile("/tmp/world_terrain.bin", dtype=np.uint8).reshape(ROWS, COLS)
    rdir = np.fromfile("/tmp/world_riverdir.bin", dtype=np.int8).reshape(ROWS, COLS)
    wdat = np.fromfile("/tmp/world_riverwidth.bin", dtype=np.uint8).reshape(ROWS, COLS).astype(np.float32) / 100.0
    ranges = []
    with open("/tmp/world_info.txt") as f:
        for line in f:
            if line.startswith("range"):
                ranges.append([int(v) for v in line.split()[1].split(",")])
    # ---- sea depth BFS ----
    depth = np.full((ROWS, COLS), 9999, dtype=np.int32)
    q = deque()
    for r in range(ROWS):
        for c in range(COLS):
            if not is_sea(data[r, c]):
                depth[r, c] = 0
                q.append((r, c))
    while q:
        r, c = q.popleft()
        d = depth[r, c]
        if d >= 60: continue
        for dr, dc in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nr, nc = r + dr, c + dc
            if 0 <= nr < ROWS and 0 <= nc < COLS and depth[nr, nc] > d + 1:
                depth[nr, nc] = d + 1
                q.append((nr, nc))
    # ---- choose crop with mountain + river + sea ----
    best = None
    for y0 in range(2, ROWS - crop_h - 2, 4):
        for x0 in range(2, COLS - crop_w - 2, 4):
            reg = data[y0:y0 + crop_h, x0:x0 + crop_w]
            score = 0
            if np.any(reg == RIVER): score += 20
            if np.any(reg == LAKE) or np.any(np.isin(reg, [DEEP, OCEAN, SHALLOW])): score += 20
            for rg in ranges:
                if rg[0] < x0 + crop_w and rg[0] + 10 > x0 and rg[1] < y0 + crop_h and rg[1] + 8 > y0:
                    score += 40
            score += int((reg == RIVER).sum() > 15) * 15
            if best is None or score > best[0]:
                best = (score, x0, y0)
    _, x0, y0 = best
    print("crop", x0, y0, "score", best[0])
    W = crop_w * tile_px; H = crop_h * tile_px
    xs = np.arange(W, dtype=np.float32); ys = np.arange(H, dtype=np.float32)
    ut = x0 + (xs + 0.5) / tile_px
    vt = y0 + (ys + 0.5) / tile_px
    UU, VV = np.meshgrid(ut, vt)
    FX = UU * F; FY = VV * F

    def bilinear_grid(arr, fy, fx):
        h, w = arr.shape
        x0i = np.floor(fx).astype(np.int32); y0i = np.floor(fy).astype(np.int32)
        txx = fx - x0i; tyy = fy - y0i
        def g(xi, yi):
            xi = np.clip(xi, 0, w - 1); yi = np.clip(yi, 0, h - 1)
            return arr[yi, xi]
        return (g(x0i, y0i) * (1 - txx) * (1 - tyy) + g(x0i + 1, y0i) * txx * (1 - tyy)
                + g(x0i, y0i + 1) * (1 - txx) * tyy + g(x0i + 1, y0i + 1) * txx * tyy)
    # ---- river distance field (same idea as GameView) ----
    RF_RES = 6
    rw_ = COLS * RF_RES + 1; rh_ = ROWS * RF_RES + 1
    dfld = np.full((rh_, rw_), 999.0, dtype=np.float32)
    def stamp(x0_, y0_, x1_, y1_):
        ln = math.hypot(x1_ - x0_, y1_ - y0_)
        steps = max(2, int(math.ceil(ln * RF_RES * 2.5)))
        for ss in range(steps + 1):
            tt = ss / float(steps)
            ix = int(round((x0_ + (x1_ - x0_) * tt) * RF_RES))
            iy = int(round((y0_ + (y1_ - y0_) * tt) * RF_RES))
            if 0 <= ix < rw_ and 0 <= iy < rh_:
                dfld[iy, ix] = 0.0
    dcs = [(1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)]
    def dir_delta(d):
        if d < 0: return 0, 0
        dc = 1 if d in (0, 1, 7) else (-1 if d in (3, 4, 5) else 0)
        dr = 1 if d in (1, 2, 3) else (-1 if d in (5, 6, 7) else 0)
        return dc, dr
    parent = {}
    for r in range(ROWS):
        for c in range(COLS):
            if data[r, c] != RIVER: continue
            d = int(rdir[r, c])
            if d < 0: continue
            dc_, dr_ = dir_delta(d)
            parent[(c, r)] = (c + dc_, r + dr_)
    child = {}
    for k, p_ in parent.items():
        if data[p_[1], p_[0]] == RIVER:
            child[p_] = child.get(p_, 0) + 1
    def chaikin(pts, it=2):
        for _ in range(it):
            nxt = [pts[0]]
            for i in range(len(pts) - 1):
                ax, ay = pts[i]; bx, by = pts[i + 1]
                nxt.append((ax * 0.75 + bx * 0.25, ay * 0.75 + by * 0.25))
                nxt.append((ax * 0.25 + bx * 0.75, ay * 0.25 + by * 0.75))
            nxt.append(pts[-1])
            pts = nxt
        return pts
    for r in range(ROWS):
        for c in range(COLS):
            if data[r, c] != RIVER: continue
            if child.get((c, r), 0) != 0: continue
            pts = [(c + 0.5, r + 0.5)]
            cur = (c, r); guard = 0
            while guard < 600:
                guard += 1
                p_ = parent.get(cur)
                if p_ is None: break
                px_, py_ = p_
                if not (0 <= px_ < COLS and 0 <= py_ < ROWS): break
                if data[py_, px_] == RIVER:
                    pts.append((px_ + 0.5, py_ + 0.5)); cur = p_; continue
                if is_sea(int(data[py_, px_])):
                    pts.append((px_ + 0.5, py_ + 0.5))
                break
            if len(pts) < 2: continue
            pts = chaikin(pts, 2)
            for i in range(len(pts) - 1):
                stamp(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1])
    big = 999.0
    for it in range(12):
        nxt = dfld.copy()
        nxt[1:, :] = np.minimum(nxt[1:, :], dfld[:-1, :] + 1)
        nxt[:-1, :] = np.minimum(nxt[:-1, :], dfld[1:, :] + 1)
        nxt[:, 1:] = np.minimum(nxt[:, 1:], dfld[:, :-1] + 1)
        nxt[:, :-1] = np.minimum(nxt[:, :-1], dfld[:, 1:] + 1)
        nxt[1:, 1:] = np.minimum(nxt[1:, 1:], dfld[:-1, :-1] + 1.4142)
        nxt[1:, :-1] = np.minimum(nxt[1:, :-1], dfld[:-1, 1:] + 1.4142)
        nxt[:-1, 1:] = np.minimum(nxt[:-1, 1:], dfld[1:, :-1] + 1.4142)
        nxt[:-1, :-1] = np.minimum(nxt[:-1, :-1], dfld[1:, 1:] + 1.4142)
        dfld = nxt
    rf_tiles = dfld / RF_RES
    # bilinear sample distance at pixel world tile coords
    # dilated width field (max filter radius 2 cells) sampled bilinearly
    wf = np.where(data == RIVER, wdat, 0.0)
    for _ in range(2):
        tmp = wf.copy()
        for dr_ in (-1, 0, 1):
            for dc_ in (-1, 0, 1):
                shifted = np.zeros_like(wf)
                ys0 = max(0, -dr_); ys1 = min(ROWS, ROWS - dr_)
                xs0 = max(0, -dc_); xs1 = min(COLS, COLS - dc_)
                shifted[ys0 + dr_:ys1 + dr_, xs0 + dc_:xs1 + dc_] = wf[ys0:ys1, xs0:xs1]
                tmp = np.maximum(tmp, shifted)
        wf = tmp
    RD = bilinear_grid(rf_tiles, VV * RF_RES, UU * RF_RES)
    WH = bilinear_cells(wf, VV, UU)

    # ---- land field / field color ----
    land_ind = (~np.isin(data, [DEEP, OCEAN, SHALLOW, LAKE])).astype(np.float32)
    land_sum = bilinear_cells(land_ind, VV, UU)
    # noise (approx, fine for preview)
    rng = np.random.default_rng(123)
    nz = (np.sin(UU * 1.7 + np.sin(VV * 1.3) * 2.0) * 0.5 + 0.5) * 0.65 + (np.sin(UU * 5.1 + VV * 4.3) * 0.5 + 0.5) * 0.35
    LF = np.clip(land_sum + (nz - 0.5) * 0.22, 0, 1)
    palette = {DEEP: (23, 63, 94), OCEAN: (34, 93, 128), SHALLOW: (62, 147, 168), RIVER: (62, 142, 154),
               BEACH: (204, 180, 134), GRASS: (78, 126, 60), FOREST: (50, 90, 48), ROCK: (100, 110, 104),
               GRAVE: (94, 102, 84), BRIDGE: (138, 106, 72), LAKE: (47, 127, 156)}
    col = np.zeros((ROWS, COLS, 3), dtype=np.float32)
    for t, c in palette.items():
        col[data == t] = c
    # weighted color of land cells
    wsum = np.zeros_like(VV); cr = np.zeros_like(VV); cg = np.zeros_like(VV); cb = np.zeros_like(VV)
    for dr in (0, 1):
        for dc in (0, 1):
            sy = VV - 0.5; sx = UU - 0.5
            yi = np.floor(sy).astype(int) + dr; xi = np.floor(sx).astype(int) + dc
            fy = sy - np.floor(sy); fx = sx - np.floor(sx)
            fy = fy * fy * (3 - 2 * fy); fx = fx * fx * (3 - 2 * fx)
            w = (fx if dc else 1 - fx) * (fy if dr else 1 - fy)
            ok = (xi >= 0) & (xi < COLS) & (yi >= 0) & (yi < ROWS)
            xi2 = np.clip(xi, 0, COLS - 1); yi2 = np.clip(yi, 0, ROWS - 1)
            li = land_ind[yi2, xi2]
            ww = np.where(ok & (li > 0), w, 0)
            wsum += ww
            for k, arr in enumerate((cr, cg, cb)):
                cc = col[:, :, k][yi2, xi2]
                arr += ww * cc
    raw = np.zeros((H, W, 3), dtype=np.float32)
    for k, arr in enumerate((cr, cg, cb)):
        raw[:, :, k] = np.where(wsum > 1e-4, arr / np.maximum(wsum, 1e-4), palette[BEACH][k])
    edge = 1 - smooth01((LF - 0.72) / 0.18)
    edge *= 0.82
    sand = np.array([204, 183, 134], dtype=np.float32)
    FC = raw * (1 - edge[..., None]) + sand[None, None, :] * edge[..., None]

    # ---- sea base ----
    df = bilinear_cells(depth.astype(np.float32), VV, UU)
    stops = [(112, 198, 188), (70, 166, 170), (44, 132, 152), (28, 100, 132), (18, 74, 110), (12, 52, 88), (8, 38, 70)]
    svals = [0, 1.5, 3, 5, 8, 13, 22]
    bg = np.zeros((H, W, 3), dtype=np.float32)
    for k in range(3):
        bg[:, :, k] = np.interp(df, svals, [s[k] for s in stops])
    wn = (np.sin(UU * 2.1 + VV * 1.7) * 0.5 + 0.5) - 0.5
    bg += wn[..., None] * np.array([14, 18, 22], dtype=np.float32)[None, None, :]

    # ---- wave overlay ----
    wave = np.array(load_png("sea_wave_0.png"), dtype=np.float32)
    ww_, wh_ = 640, 640
    # 640px covers 320 world units; screen pixels per world px = tile_px / TILE? texture px -> screen: tile_px/48 per tex px (since 48 tex px per tile)
    tx = ((uu := (np.arange(W) - (x0 * tile_px) * 0 + np.arange(W))) * 0)  # placeholder
    # map screen pixel to texture px: world x = UU*TILE; tex = world*2 -> but sample using tile px scale
    tex_x = ((UU * TILE * 2.0).astype(np.int64)) % ww_
    tex_y = ((VV * TILE * 2.0).astype(np.int64)) % wh_
    wv = wave[tex_y, tex_x]
    wa = wv[:, :, 3:4] / 255.0
    bg = bg * (1 - wa) + wv[:, :, :3] * wa

    # ---- land layer ----
    layer = np.zeros((H, W, 4), dtype=np.float32)
    tile_cache = {}
    def tile_img(ter):
        name = {BEACH: "beach", GRASS: "grass", FOREST: "forest", ROCK: "rock", BRIDGE: "bridge"}.get(int(ter), "grass")
        hmap = {"grass": 5, "beach": 2, "forest": 2, "rock": 4, "bridge": 2}
        key = (name, hmap[name])
        if key not in tile_cache:
            ims = [load_png("tile_%s_hi_%d.png" % (name, i)).resize((tile_px, tile_px), Image.LANCZOS) for i in range(hmap[name])]
            tile_cache[key] = ims
        return tile_cache[key]
    for tr in range(crop_h):
        for tc in range(crop_w):
            c = x0 + tc; r = y0 + tr
            t = int(data[r, c])
            if is_sea(t): continue
            if t == RIVER:
                cnt = {GRASS: 0, FOREST: 0, BEACH: 0}
                for dr in (-1, 0, 1):
                    for dc in (-1, 0, 1):
                        rr, cc = r + dr, c + dc
                        if 0 <= rr < ROWS and 0 <= cc < COLS and int(data[rr, cc]) in cnt:
                            cnt[int(data[rr, cc])] += 1
                gt = max(cnt, key=cnt.get)
                tb = tile_img(gt)
            elif t == ROCK:
                cnt = {GRASS: 0, FOREST: 0, BEACH: 0}
                for dr in (-1, 0, 1):
                    for dc in (-1, 0, 1):
                        rr, cc = r + dr, c + dc
                        if 0 <= rr < ROWS and 0 <= cc < COLS and int(data[rr, cc]) in cnt:
                            cnt[int(data[rr, cc])] += 1
                tb = tile_img(max(cnt, key=cnt.get))
            else:
                tb = tile_img(t)
            v = (c * 7 + r * 13 + 5) % 100
            im = np.array(tb[(c * 13 + r * 7 + 3) % len(tb)], dtype=np.float32)
            layer[tr * tile_px:(tr + 1) * tile_px, tc * tile_px:(tc + 1) * tile_px, :3] = im[:, :, :3]
            layer[tr * tile_px:(tr + 1) * tile_px, tc * tile_px:(tc + 1) * tile_px, 3] = 255

    # ---- coast + river smoothing (same rules as GameView) ----
    alpha = layer[:, :, 3]
    rgb = layer[:, :, :3]
    # coast
    ge = LF >= 0.5
    spill = ge & (alpha == 0)
    rgb[spill] = FC[spill]; alpha[spill] = 255
    em = 1 - smooth01((LF - 0.70) / 0.20)
    m = ge & (alpha > 0) & (LF < 0.9) & (em > 0)
    rgb[m] = rgb[m] * (1 - em[m, None]) + FC[m] * em[m, None]
    fm = (~ge) & (LF >= 0.36)
    t = (LF[fm] - 0.36) / 0.14
    noise = (np.sin(np.arange(t.size) * 1.3) * 0.5 + 0.5)
    a = np.clip(t * (0.55 + 0.40 * noise), 0, 0.9)
    rgb[fm] = np.array([233, 246, 245], dtype=np.float32)
    alpha[fm] = a * 255
    clear = LF < 0.36
    alpha[clear] = 0
    # river overlay by distance field
    BANK_MARGIN = 0.20
    tex = np.array(load_png("river_water.png"), dtype=np.float32)[:, :, :3]
    rt = tex[((VV * TILE * 2).astype(np.int64)) % tex.shape[0], ((UU * TILE * 2).astype(np.int64)) % tex.shape[1]]
    hasW = WH > 0.02
    wm = hasW & (RD < WH)
    edgef = smooth01((WH - RD) / 0.10)
    wcol = rt * (0.70 + 0.30 * edgef[..., None])
    wcol[:, :, 1] *= 0.74 + 0.26 * edgef
    wcol[:, :, 2] *= 0.78 + 0.22 * edgef
    wa2 = smooth01((WH - RD) / 0.03)
    outa = wa2 + (alpha / 255.0) * (1 - wa2)
    nrgb = (wcol * wa2[..., None] + rgb * (alpha / 255.0)[..., None] * (1 - wa2[..., None])) / np.maximum(outa, 1e-4)[..., None]
    rgb = np.where(wm[..., None], nrgb, rgb)
    alpha = np.where(wm, outa * 255, alpha)
    bm = hasW & (RD >= WH) & (RD < WH + BANK_MARGIN)
    bt = smooth01((WH + BANK_MARGIN - RD) / BANK_MARGIN)
    ba = bt * 0.88
    bcol = np.array([106, 92, 64], dtype=np.float32)
    outa2 = ba + (alpha / 255.0) * (1 - ba)
    nrgb2 = (bcol[None, None, :] * ba[..., None] + rgb * (alpha / 255.0)[..., None] * (1 - ba[..., None])) / np.maximum(outa2, 1e-4)[..., None]
    rgb = np.where(bm[..., None], nrgb2, rgb)
    alpha = np.where(bm, outa2 * 255, alpha)
    # composite land over sea
    la = (alpha / 255.0)[..., None]
    img = bg * (1 - la) + rgb * la

    # ---- river flow overlay (frame 0, narrow rotated) ----
    flow = load_png("riverflow.png")
    pw = max(2, int(tile_px * 0.40)); pl = int(tile_px * 1.10)
    base = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    for tr in range(crop_h):
        for tc in range(crop_w):
            c = x0 + tc; r = y0 + tr
            if int(data[r, c]) != RIVER: continue
            d = int(rdir[r, c])
            if d < 0: d = 2
            fx0 = (c & 7) * 48; fy0 = (r & 7) * 48
            crop = flow.crop((fx0, fy0, fx0 + 48, fy0 + 48)).resize((pl, pw), Image.BICUBIC)
            crop = crop.rotate(-d * 45, expand=True, resample=Image.BICUBIC)
            px = tc * tile_px + tile_px // 2 - crop.width // 2
            py = tr * tile_px + tile_px // 2 - crop.height // 2
            base.alpha_composite(crop, (px, py))
    img_pil = base.convert("RGB")
    # ---- mountains ----
    for rg in ranges:
        rc, rr, variant, flip = rg
        # range pixel pos
        px = (rc - x0) * tile_px; py = (rr - y0) * tile_px
        if px > W or py > H or px + 10 * tile_px < 0 or py + 8 * tile_px < 0: continue
        m = load_png("mountain_range_hi_%d.png" % variant).resize((10 * tile_px, 8 * tile_px), Image.LANCZOS)
        if flip:
            m = m.transpose(Image.FLIP_LEFT_RIGHT)
        img_pil.paste(m, (px, py), m)
    img_pil.save(os.path.join(PREV, "scene_preview.png"))
    print("saved scene_preview.png", img_pil.size, "rivers", int((data == RIVER).sum()), "ranges", len(ranges))

if __name__ == "__main__":
    main()
