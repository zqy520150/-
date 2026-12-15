# 用与 GameView 相同的思路预演真实游戏地形（草地+土路+广场+河流+墓地）
import math, random, sys, os
from PIL import Image, ImageDraw

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sp = os.path.join(root, "assets", "sprites")
W, H = 600, 1000
rng = random.Random(7)

def water_right(y):
    return 58 + 17*math.sin(y*0.0115+0.6) + 6*math.sin(y*0.029+1.9)
def path_x(y):
    return 300 + 34*math.sin(y*0.011) + 12*math.sin(y*0.027+1.7)
def hash01(x, y):
    n = (x*374761393 + y*668265263) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
def lerp(a, b, t):
    return tuple(int(a[i] + (b[i]-a[i])*t) for i in range(3))

# 1) 草地瓦片
grass = [Image.open(os.path.join(sp, "tile_grass_%d.png" % i)).resize((32, 32), Image.NEAREST) for i in range(5)]
img = Image.new("RGB", (W, H), (91, 148, 64))
for ty in range(0, H, 32):
    for tx in range(0, W, 32):
        v = int(hash01(tx // 32 + 11, ty // 32 + 7) * 5) % 5
        img.paste(grass[v].convert("RGB"), (tx, ty), grass[v].split()[3])
px = img.load()

C_WATER = [(111, 192, 207), (86, 172, 194), (63, 146, 174), (48, 123, 152), (40, 108, 137)]
C_SAND = [(140, 123, 90), (168, 146, 106), (190, 170, 128), (160, 142, 104)]
C_DIRT = [(150, 120, 82), (132, 104, 70), (168, 138, 96), (188, 160, 115)]
C_STONE = [(140, 144, 136), (120, 124, 118), (160, 164, 154), (104, 108, 102)]

# 2) 小路（从镇子通到下方，再分岔到三个墓地）
def paint_band(cx_fn, half_fn, palette, y0, y1, kind):
    for y in range(int(y0), int(y1)):
        cx = cx_fn(y)
        hw = half_fn(y)
        for x in range(int(cx - hw - 3), int(cx + hw + 4)):
            if x < 0 or x >= W: continue
            edge = (hw - abs(x - cx))
            if edge < -2 + 3 * hash01(x // 3 + 5, y // 3 + 9): continue
            if kind == "dirt":
                val = hash01(x // 2 + 3, y // 2 + 1)
                col = C_DIRT[0] if val < 0.55 else (C_DIRT[1] if val < 0.78 else (C_DIRT[2] if val < 0.93 else C_DIRT[3]))
                if edge < 1.5 and hash01(x + 1, y + 2) < 0.4: col = (120, 96, 64)
            else:
                val = hash01(x // 4 + 3, y // 2 + 1)
                row = y // 8; off = (row % 2) * 8
                if y % 8 == 0 or (x + off) % 16 == 0: col = C_STONE[3]
                else: col = C_STONE[0] if val < 0.55 else (C_STONE[1] if val < 0.8 else C_STONE[2])
            px[x, y] = col

# 先小径（不盖住广场）
paint_band(path_x, lambda y: 24 + 5 * math.sin(y * 0.04), C_DIRT, 290, H, "dirt")
# 分岔小径到左右墓地
def branch(px0, py0, px1, py1):
    ctrlx = (px0 + px1) / 2 + (60 if px1 > px0 else -60)
    ctrly = (py0 + py1) / 2
    def fx(t): return (1-t)**2*px0 + 2*(1-t)*t*ctrlx + t*t*px1
    def fy(t): return (1-t)**2*py0 + 2*(1-t)*t*ctrly + t*t*py1
    n = int((py1 - py0) * 1.2)
    for i in range(n):
        t = i / n
        x = fx(t); y = fy(t)
        for dy in range(-9, 10):
            for dx in range(-9, 10):
                if dx*dx + dy*dy > 81: continue
                xx = int(x + dx); yy = int(y + dy)
                if 0 <= xx < W and 0 <= yy < H and hash01(xx // 2, yy // 2) < 0.92:
                    px[xx, yy] = C_DIRT[0] if hash01(xx + 3, yy + 5) < 0.6 else C_DIRT[1]
for (px1, py1) in [(146, H - 40), (522, H - 40)]:
    branch(300, H - 140, px1, py1)

# 3) 广场（市政厅前石地）
tx0, ty0 = 300, 300
for y in range(int(ty0 - 80), int(ty0 + 50)):
    for x in range(int(tx0 - 110), int(tx0 + 110)):
        dx = (x - tx0) / 100.0; dy = (y - (ty0 - 18)) / 62.0
        d = dx*dx + dy*dy
        if d > 1.0 + 0.08 * hash01(x // 4, y // 4): continue
        row = y // 8; off = (row % 2) * 8
        if y % 8 == 0 or (x + off) % 16 == 0:
            px[x, y] = C_STONE[3]
        else:
            v = hash01(x // 3, y // 3)
            px[x, y] = C_STONE[0] if v < 0.6 else (C_STONE[1] if v < 0.82 else C_STONE[2])

# 4) 墓地泥地
for (gx, gy) in [(146, H - 34), (300, H - 24), (522, H - 34)]:
    for y in range(int(gy - 38), int(gy + 24)):
        for x in range(int(gx - 62), int(gx + 62)):
            if x < 0 or x >= W or y < 0 or y >= H: continue
            dx = (x - gx) / 56.0; dy = (y - (gy - 10)) / 30.0
            if dx*dx + dy*dy > 1.0 + 0.12 * hash01(x // 3, y // 3): continue
            v = hash01(x // 2 + 1, y // 2 + 2)
            px[x, y] = (52, 46, 40) if v < 0.6 else ((38, 34, 30) if v < 0.85 else (72, 64, 54))

# 5) 河流：平滑曲线 + 渐变浅深 + 岸线泡沫 + 沙岸
for y in range(H):
    wr = water_right(y)
    bank_end = wr + 16
    for x in range(0, int(bank_end) + 6):
        if x > W - 1: break
        if x < wr:
            depth = wr - x
            t = min(1.0, depth / 46.0)
            # 低频起伏让水色自然变化
            wob = 0.06 * math.sin(x * 0.07 + y * 0.05) + 0.04 * math.sin(y * 0.11 - x * 0.03)
            t = max(0.0, min(1.0, t + wob))
            col = lerp(C_WATER[0], C_WATER[1], min(1, t * 3))
            if t > 0.33: col = lerp(C_WATER[1], C_WATER[2], (t - 0.33) * 3)
            if t > 0.66: col = lerp(C_WATER[2], C_WATER[4], (t - 0.66) * 3)
            # 岸边泡沫/浅亮线
            if depth < 1.6 and hash01(x, y // 2) < 0.8:
                col = (214, 240, 240)
            elif depth < 3.2:
                col = (150, 210, 219)
            px[x, y] = col
        else:
            edge_dist = x - wr
            # 岸尾形状略不规则，边界处融入草地
            wob = 1.2 * math.sin(y * 0.09 + 1.0) + 0.8 * math.sin(y * 0.23)
            if edge_dist > 16 + wob:
                continue
            if edge_dist < 2.2:
                col = (122, 108, 80)          # 湿泥
            elif edge_dist < 6:
                col = C_SAND[0] if hash01(x, y // 2) < 0.7 else (158, 138, 100)
            elif edge_dist < 11:
                col = C_SAND[1] if hash01(x // 2, y // 2) < 0.65 else C_SAND[2]
            else:
                v = hash01(x // 2 + 7, y // 2 + 3)
                col = (134, 118, 84) if v < 0.45 else ((100, 140, 66) if v < 0.8 else (166, 148, 108))
            # 岸边小卵石
            if 3 < edge_dist < 14 and hash01(x // 4 + 9, y // 4 + 2) < 0.12:
                col = (144, 140, 130) if hash01(x, y) < 0.5 else (108, 106, 98)
            px[x, y] = col

out = img.copy()
d = ImageDraw.Draw(out, "RGBA")
# 6) 水波：细长弧线，而不是点
for k in range(90):
    y = int(hash01(k, 91) * (H - 80)) + 20
    wr = water_right(y)
    if wr < 30: continue
    x = int(10 + hash01(k, 37) * max(1, wr - 34))
    ln = int(6 + hash01(k, 53) * 12 * (wr / 80.0))
    amp = 1.2
    pts = []
    for i in range(ln):
        pts.append((x + i, y + int(round(amp * math.sin(i * 0.9 + k)))))
    for i in range(len(pts) - 1):
        d.line([pts[i], pts[i + 1]], fill=(176, 224, 234, 150), width=1)
    if k % 4 == 0:
        d.line([(x + 2, y + 2), (x + ln // 2, y + 2)], fill=(230, 248, 250, 170), width=1)

# 7) 河岸芦苇
for k in range(70):
    y = int(hash01(k, 71) * (H - 40)) + 20
    wr = water_right(y)
    bx = int(wr + 7 + hash01(k, 83) * 8)
    if hash01(k, 59) < 0.5:
        for i in range(4):
            d.point((bx, y - i), fill=(96, 146, 64) if i < 3 else (140, 186, 92))
    else:
        d.rectangle([bx, y - 2, bx + 2, y], fill=(120, 104, 74))

out.save(os.path.join(root, "tools", "preview", "terrain_real.png"))
print("saved terrain_real.png", out.size)
