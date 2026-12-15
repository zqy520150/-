#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""快速预演游戏画面（草地瓦片 + 两条弯曲河 + 土路 + 广场 + 精灵）。仅用于看风格，不代表最终 UI。"""
import math, random, os, sys
from PIL import Image, ImageDraw
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sp = os.path.join(root, "assets", "sprites")
W, H = 600, 1000
def wr(y): return 58 + 17*math.sin(y*0.0115+0.6) + 6*math.sin(y*0.029+1.9)
def rre(y): return 600 - (54 + 15*math.sin(y*0.0125+2.2) + 5*math.sin(y*0.033+0.4))
def path_x(y): return 300 + 34*math.sin(y*0.011) + 12*math.sin(y*0.027+1.7)
def h01(x, y):
    n = (x*374761393 + y*668265263) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
def lerp(a, b, t): return tuple(int(a[i] + (b[i]-a[i])*t) for i in range(3))
grass = [Image.open(f"{sp}/tile_grass_{i}.png").resize((32, 32), Image.NEAREST) for i in range(5)]
img = Image.new("RGB", (W, H), (91, 148, 64))
for ty in range(0, H, 32):
    for tx in range(0, W, 32):
        v = int(h01(tx//32+11, ty//32+7)*5) % 5
        img.paste(grass[v].convert("RGB"), (tx, ty), grass[v].split()[3])
px = img.load()
CW = [(111,192,207),(86,172,194),(63,146,174),(40,108,137)]
CS = [(140,123,90),(168,146,106),(190,170,128),(160,142,104)]
CD = [(150,120,82),(132,104,70),(168,138,96),(188,160,115)]
CT = [(140,144,136),(120,124,118),(160,164,154),(104,108,102)]
def dirt_band(cf, hf, y0, y1):
    for y in range(int(y0), int(y1)):
        cx = cf(y); hw = hf(y)
        for x in range(int(cx-hw-3), int(cx+hw+4)):
            if x < 0 or x >= W: continue
            edge = hw - abs(x-cx)
            if edge < -2 + 3*h01(x//3+5, y//3+9): continue
            v = h01(x//2+3, y//2+1)
            col = CD[0] if v < 0.55 else (CD[1] if v < 0.78 else (CD[2] if v < 0.93 else CD[3]))
            if edge < 1.5 and h01(x+1, y+2) < 0.4: col = (120, 96, 64)
            px[x, y] = col
dirt_band(path_x, lambda y: 24 + 5*math.sin(y*0.04), 290, H)
for (px1, py1) in [(190, H-30), (420, H-30)]:
    px0, py0 = 300, H-140
    ctrlx = (px0+px1)/2 + (60 if px1 > 300 else -60); ctrly = (py0+py1)/2
    n = int((py1-py0)*1.2)
    for i in range(n):
        t = i/n
        x = (1-t)**2*px0 + 2*(1-t)*t*ctrlx + t*t*px1
        y = (1-t)**2*py0 + 2*(1-t)*t*ctrly + t*t*py1
        for dy in range(-9, 10):
            for dx in range(-9, 10):
                if dx*dx+dy*dy > 81: continue
                xx, yy = int(x+dx), int(y+dy)
                if 0 <= xx < W and 0 <= yy < H and h01(xx//2, yy//2) < 0.92:
                    px[xx, yy] = CD[0] if h01(xx+3, yy+5) < 0.6 else CD[1]
for y in range(220, 360):
    for x in range(190, 410):
        dx = (x-300)/100; dy = (y-282)/62
        if dx*dx+dy*dy > 1 + 0.08*h01(x//4, y//4): continue
        row = y//8; off = (row % 2)*8
        if y % 8 == 0 or (x+off) % 16 == 0: px[x, y] = CT[3]
        else:
            v = h01(x//3, y//3); px[x, y] = CT[0] if v < 0.6 else (CT[1] if v < 0.82 else CT[2])
# 随机墓地位置（左侧/中间/右侧）
GRAVES = [(190, H-36), (300, H-24), (420, H-34)]
for (gx, gy) in GRAVES:
    for y in range(int(gy-40), int(gy+22)):
        for x in range(int(gx-50), int(gx+50)):
            if x < 0 or x >= W or y < 0 or y >= H: continue
            dx = (x-gx)/44; dy = (y-(gy-12))/24
            if dx*dx+dy*dy > 1 + 0.14*h01(x//3, y//3): continue
            v = h01(x//2+1, y//2+2)
            px[x, y] = (58,52,44) if v < 0.55 else ((46,42,36) if v < 0.82 else (78,69,56))
# 两条河
for y in range(H):
    b = wr(y); re = rre(y)
    for x in range(0, int(b+20)+2):
        if x >= W: break
        if x < b:
            depth = b - x; t = min(1.0, depth/46.0)
            wob = 0.06*math.sin(x*0.07+y*0.05) + 0.04*math.sin(y*0.11-x*0.03)
            t = max(0.0, min(1.0, t+wob))
            col = lerp(CW[0], CW[1], min(1, t*3))
            if t > 0.33: col = lerp(CW[1], CW[2], (t-0.33)*3)
            if t > 0.66: col = lerp(CW[2], CW[3], (t-0.66)*3)
            if depth < 1.6 and h01(x, y//2) < 0.8: col = (214,240,240)
            elif depth < 3.2: col = (150,210,219)
            px[x, y] = tuple(col)
        else:
            e = x - b; wob = 1.2*math.sin(y*0.09+1) + 0.8*math.sin(y*0.23)
            if e > 16 + wob: continue
            if e < 2.2: col = (122,108,80)
            elif e < 6: col = CS[0] if h01(x, y//2) < 0.7 else (158,138,100)
            elif e < 11: col = CS[1] if h01(x//2, y//2) < 0.65 else CS[2]
            else:
                v = h01(x//2+7, y//2+3); col = (134,118,84) if v < 0.45 else ((100,140,66) if v < 0.8 else (166,148,108))
            if 3 < e < 14 and h01(x//4+9, y//4+2) < 0.12:
                col = (144,140,130) if h01(x, y) < 0.5 else (108,106,98)
            px[x, y] = col
    for x in range(max(0, int(re-20)), W):
        if x > re:
            depth = x - re; t = min(1.0, depth/46.0)
            wob = 0.06*math.sin(x*0.07-y*0.05+1.3) + 0.04*math.sin(y*0.11+x*0.03)
            t = max(0.0, min(1.0, t+wob))
            col = lerp(CW[0], CW[1], min(1, t*3))
            if t > 0.33: col = lerp(CW[1], CW[2], (t-0.33)*3)
            if t > 0.66: col = lerp(CW[2], CW[3], (t-0.66)*3)
            if depth < 1.6 and h01(x, y//2) < 0.8: col = (214,240,240)
            elif depth < 3.2: col = (150,210,219)
            px[x, y] = tuple(col)
        else:
            e = re - x; wob = 1.2*math.sin(y*0.11+2.1) + 0.8*math.sin(y*0.27+0.6)
            if e > 16 + wob: continue
            if e < 2.2: col = (122,108,80)
            elif e < 6: col = CS[0] if h01(x, y//2) < 0.7 else (158,138,100)
            elif e < 11: col = CS[1] if h01(x//2, y//2) < 0.65 else CS[2]
            else:
                v = h01(x//2+17, y//2+13); col = (134,118,84) if v < 0.45 else ((100,140,66) if v < 0.8 else (166,148,108))
            if 3 < e < 14 and h01(x//4+19, y//4+12) < 0.12:
                col = (144,140,130) if h01(x, y) < 0.5 else (108,106,98)
            px[x, y] = col
# 水波
d = ImageDraw.Draw(img, "RGBA")
for k in range(120):
    y = int(h01(k, 91)*(H-80)) + 20
    x0 = 10 if k % 2 == 0 else int(rre(y)) + 10
    lim = int(max(0, (wr(y) if k % 2 == 0 else W - rre(y)) - 36))
    if lim < 8: continue
    x = x0 + int(h01(k, 37)*lim); ln = int(6 + h01(k, 53)*12)
    pts = [(x+i, y+round(1.2*math.sin(i*0.9+k))) for i in range(ln)]
    for i in range(len(pts)-1): d.line([pts[i], pts[i+1]], fill=(176,224,234,150), width=1)
out = img.convert("RGBA")
def put(name, wx, wy, h, shadow=True):
    im = Image.open(f"{sp}/{name}.png").convert("RGBA")
    hh = int(h); ww = int(hh*im.width/im.height)
    if shadow:
        sh = Image.new("RGBA", (max(2, int(ww*0.8)), max(4, int(hh*0.18))), (0, 0, 0, 0))
        ImageDraw.Draw(sh).ellipse([0, 0, sh.width-1, sh.height-1], fill=(0, 0, 0, 80))
        out.alpha_composite(sh, (int(wx-sh.width/2), int(wy-sh.height/2)))
    out.alpha_composite(im.resize((ww, hh), Image.NEAREST), (int(wx-ww/2), int(wy-hh)))
for (gx, gy) in GRAVES: put("graveyard", gx, gy, 70, False)
for name, x, y, h in [("tree_big", 86, 160, 76), ("tree_big", 516, 430, 76), ("tree_small", 500, 760, 52),
                      ("tree_small", 125, 690, 52), ("bush", 500, 210, 26), ("rock", 238, 660, 22),
                      ("stump", 380, 120, 22), ("bones", 400, 905, 18)]:
    put(name, x, y, h)
for name, x, y, h in [("townhall", 300, 300, 96), ("tower", 190, 430, 84), ("barracks", 410, 455, 72),
                      ("house", 190, 540, 58), ("house", 415, 575, 58), ("farm", 180, 700, 56),
                      ("farm", 425, 710, 56), ("lumber_camp", 150, 840, 50), ("barricade", 300, 780, 34),
                      ("brazier", 350, 840, 42)]:
    put(name, x, y, h)
for name, x, y, h in [("soldier_0_a", 255, 530, 34), ("soldier_2_b", 230, 640, 34),
                      ("villager_1_a", 345, 470, 32), ("villager_3_b", 170, 600, 32), ("villager_2_a", 455, 500, 32),
                      ("zombie_walker_v0_a", 280, 955, 34), ("zombie_walker_v1_b", 330, 930, 34),
                      ("zombie_runner_v2_a", 235, 945, 33), ("zombie_brute_v1", 380, 955, 52),
                      ("zombie_spitter_v0", 465, 930, 34)]:
    put(name, x, y, h)
out.convert("RGB").save(os.path.join(root, "tools", "preview", "game_preview.png"))
print("saved game_preview.png")
