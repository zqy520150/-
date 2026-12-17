#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成《僵尸与帝国》的全部像素素材（PNG，1 素材像素 = 1 PNG 像素，放大由游戏负责）。

所有生物、建筑、地形都是手写像素矩阵，不使用圆点/色块占位。
运行：python3 tools/make_art.py
输出：assets/sprites/*.png、res/mipmap-*/ic_launcher.png、tools/preview/*.png
"""
import os
import random
import math
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "assets", "sprites")
PREV = os.path.join(HERE, "preview")
os.makedirs(OUT, exist_ok=True)
os.makedirs(PREV, exist_ok=True)

# 调色板：字符 -> RGBA
PAL = {
    '.': None,
    'o': (27, 20, 22, 255),      # 描边
    '1': (44, 34, 38, 255),      # 次描边
    # 僵尸
    'a': (110, 160, 66, 255),    # 僵尸皮肤
    'b': (158, 202, 98, 255),    # 僵尸高光
    'c': (70, 112, 40, 255),     # 僵尸暗部
    'd': (240, 228, 92, 255),    # 僵尸眼
    'e': (48, 20, 18, 255),      # 嘴
    'f': (74, 91, 120, 255),     # 破布衣
    'g': (107, 127, 158, 255),   # 破布衣亮
    'h': (52, 67, 92, 255),      # 破布衣暗
    'i': (90, 70, 52, 255),      # 裤子
    'j': (122, 98, 72, 255),     # 裤子亮
    'k': (46, 33, 24, 255),      # 靴子
    'l': (168, 50, 46, 255),     # 红布/血
    'm': (122, 37, 32, 255),     # 暗红
    # 人类
    'n': (224, 176, 136, 255),   # 人类皮肤
    'p': (196, 144, 106, 255),   # 皮肤暗部
    'q': (74, 51, 36, 255),      # 头发
    'r': (217, 178, 90, 255),    # 麦子/金
    's': (168, 131, 47, 255),    # 暗金
    't': (154, 167, 180, 255),   # 盔甲
    'u': (199, 211, 221, 255),   # 盔甲亮
    'v': (95, 106, 117, 255),    # 盔甲暗
    'w': (51, 85, 122, 255),     # 士兵蓝
    'x': (36, 64, 94, 255),      # 士兵蓝暗
    'R': (74, 122, 168, 255),    # 村民蓝
    'S': (47, 79, 110, 255),     # 村民蓝暗
    # 石头/建筑
    'y': (138, 143, 150, 255),   # 石
    'z': (107, 112, 120, 255),   # 石暗
    'A': (181, 188, 196, 255),   # 石亮
    'B': (162, 60, 46, 255),     # 屋顶红
    'C': (122, 42, 34, 255),     # 屋顶暗
    'D': (217, 199, 163, 255),   # 灰泥墙
    'E': (168, 118, 69, 255),    # 木头亮
    'F': (122, 82, 48, 255),     # 木头
    'G': (91, 58, 34, 255),      # 木头最暗
    'H': (255, 210, 122, 255),   # 窗光
    'I': (181, 138, 47, 255),    # 麦暗
    'J': (107, 74, 46, 255),     # 土
    'K': (63, 47, 34, 255),      # 土暗
    'P': (201, 184, 153, 255),   # 骨头/灰
    'Q': (138, 133, 120, 255),   # 骨头暗
    'T': (122, 74, 58, 255),     # 皮革
    'U': (58, 61, 66, 255),      # 铁
    'V': (232, 226, 208, 255),   # 白布
    'W': (244, 241, 230, 255),   # 亮白
    'X': (242, 184, 74, 255),    # 火亮
    'Y': (232, 116, 42, 255),    # 火暗
    'Z': (107, 154, 58, 255),    # 树叶中
    '0': (74, 122, 46, 255),     # 树叶暗
    '1': (143, 194, 74, 255),    # 树叶亮
    '2': (58, 42, 30, 255),      # 树干暗
    '3': (90, 64, 48, 255),      # 树干
    '4': (217, 194, 122, 255),   # 枯草
    '5': (122, 138, 74, 255),    # 草花
    '6': (182, 60, 80, 255),     # 花红
    '7': (232, 208, 94, 255),    # 花黄
    '8': (88, 140, 72, 255),     # 草皮亮
    '9': (63, 116, 48, 255),     # 草皮暗
    # 酸液
    'L': (201, 232, 90, 255),
    'M': (159, 207, 58, 255),
    'N': (95, 143, 42, 255),
    'O': (192, 57, 43, 255),
    '#': (24, 36, 44, 255),
    '@': (34, 52, 62, 255),
    '$': (226, 170, 60, 255),
}


def grid_new(w, h):
    return [['.'] * w for _ in range(h)]


def g_fill(g, x0, y0, x1, y1, ch):
    h = len(g); w = len(g[0])
    for y in range(max(0, y0), min(h - 1, y1) + 1):
        for x in range(max(0, x0), min(w - 1, x1) + 1):
            g[y][x] = ch


def g_px(g, x, y, ch):
    if 0 <= y < len(g) and 0 <= x < len(g[0]):
        g[y][x] = ch


def g_line(g, x0, y0, x1, y1, ch):
    dx = abs(x1 - x0); dy = abs(y1 - y0)
    sx = 1 if x0 < x1 else -1
    sy = 1 if y0 < y1 else -1
    err = dx - dy
    while True:
        g_px(g, x0, y0, ch)
        if x0 == x1 and y0 == y1:
            break
        e2 = 2 * err
        if e2 > -dy:
            err -= dy; x0 += sx
        if e2 < dx:
            err += dx; y0 += sy


def g_outline(g, ch='o'):
    h = len(g); w = len(g[0])
    add = []
    for y in range(h):
        for x in range(w):
            if g[y][x] != '.':
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < w and 0 <= ny < h and g[ny][nx] != '.':
                    add.append((x, y)); break
    for x, y in add:
        g[y][x] = ch


def g_rows(g):
    return [''.join(r) for r in g]


def g_img(g):
    return sprite(g_rows(g))


def stone_rows(g, x0, y0, x1, y1, rng, mortar_every=4, brick_w=6):
    """在矩形里画带错缝的像素砖墙。"""
    for y in range(y0, y1 + 1):
        row = (y - y0)
        for x in range(x0, x1 + 1):
            if row % mortar_every == 0 or ((x - x0 + (row // mortar_every) * (brick_w // 2)) % brick_w == 0):
                g[y][x] = 'z'
            else:
                g[y][x] = 'y'
            r = rng.random()
            if r < 0.10:
                g[y][x] = 'A'
            elif r < 0.20:
                g[y][x] = 'z'


def make_townhall2():
    import random as _r
    rng = _r.Random(11)
    g = grid_new(48, 48)
    # 屋顶（红色大坡顶）
    for y in range(2, 17):
        half = int(3 + (y - 2) * 18 / 14.0)
        x0 = 24 - half; x1 = 23 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'B'
            if y == 2 or (x - x0) % 7 == 3:
                g[y][x] = 'C'
            elif (x + y * 3) % 11 == 0:
                g[y][x] = 'C'
    # 屋脊金饰
    g_fill(g, 22, 1, 25, 1, 'r')
    g_fill(g, 24, 0, 24, 0, '$')
    for y in range(2, 17):
        half = int(3 + (y - 2) * 18 / 14.0)
        g_px(g, 24 - half, y, 'C'); g_px(g, 23 + half, y, 'C')
        if y >= 15:
            g_px(g, 24 - half - 1, y, 'C'); g_px(g, 24 + half, y, 'C')
    # 屋檐下的木梁
    g_fill(g, 3, 17, 44, 17, 'G')
    g_fill(g, 3, 18, 44, 18, 'F')
    # 石墙
    stone_rows(g, 3, 19, 44, 46, rng, 5, 7)
    # 墙角石
    for y in range(19, 47):
        if ((y - 19) // 2) % 2 == 0:
            g_px(g, 3, y, 'A'); g_px(g, 44, y, 'A')
        else:
            g_px(g, 3, y, 'z'); g_px(g, 44, y, 'z')
    # 两侧窄窗（竖长条，避免像脸）
    for wx in (8, 35):
        g_fill(g, wx, 25, wx + 4, 32, 'o')
        g_fill(g, wx + 1, 26, wx + 3, 31, 'H')
        g_fill(g, wx + 2, 26, wx + 2, 31, 'G')
        g_fill(g, wx + 1, 28, wx + 3, 28, 'o')
        g_fill(g, wx, 32, wx + 4, 33, 'A')
    # 中央大门（拱形木门）
    for y in range(34, 47):
        x0 = 20 if y >= 36 else (21 if y == 35 else 22)
        x1 = 27 if y >= 36 else (26 if y == 35 else 25)
        g_fill(g, x0, y, x1, y, 'G')
    for x in range(23, 27):
        for y in range(34, 47):
            if g[y][x] == 'G' and ((x - 20) % 2 == 0):
                g[y][x] = 'F'
    g_px(g, 25, 41, '$'); g_px(g, 25, 42, 'r')
    # 门框 / 台阶
    for y in range(33, 47):
        g_px(g, 19, y, 'o'); g_px(g, 28, y, 'o')
    g_fill(g, 18, 47, 29, 47, 'z')
    g_fill(g, 19, 46, 28, 46, 'A')
    # 门上方帝国旗帜
    g_fill(g, 21, 21, 26, 27, 'B')
    for y in range(21, 28):
        g_px(g, 21, y, 'C'); g_px(g, 26, y, 'C')
    g_fill(g, 23, 23, 24, 24, '$')
    g_px(g, 23, 26, '.'); g_px(g, 24, 26, '.')
    # 外轮廓
    g_outline(g, 'o')
    return g_img(g)


def make_tower2():
    import random as _r
    rng = _r.Random(23)
    g = grid_new(28, 44)
    # 尖屋顶
    for y in range(1, 10):
        half = int(1 + (y - 1) * 10 / 8.0)
        x0 = 14 - half; x1 = 13 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'B'
            if (x - x0) % 5 == 2 or y == 1:
                g[y][x] = 'C'
        g_px(g, x0, y, 'C'); g_px(g, x1, y, 'C')
    g_fill(g, 13, 0, 14, 0, 'r')
    # 木制瞭望台
    g_fill(g, 2, 10, 25, 13, 'E')
    for x in range(2, 26):
        if (x - 2) % 3 == 1:
            for y in range(10, 14):
                g[y][x] = 'F'
        if (x - 2) % 3 == 2 and x % 2 == 0:
            for y in range(10, 14):
                g[y][x] = 'G'
    g_fill(g, 2, 13, 25, 13, 'G')
    # 木台上垛口
    for x in range(3, 25, 3):
        g_fill(g, x, 9, x + 1, 9, 'E')
    # 石塔身
    stone_rows(g, 5, 14, 22, 41, rng, 4, 5)
    for y in range(14, 42):
        g_px(g, 22, y, 'z'); g_px(g, 23, y, 'z')
        if ((y - 14) // 2) % 2 == 0:
            g_px(g, 5, y, 'A')
    # 箭孔
    g_fill(g, 12, 17, 15, 22, 'o')
    g_fill(g, 13, 18, 14, 21, 'e')
    g_px(g, 13, 19, 'H'); g_px(g, 14, 20, 'H')
    # 下方小窗
    g_fill(g, 11, 30, 16, 35, 'o')
    g_fill(g, 12, 31, 15, 34, 'H')
    g_fill(g, 13, 31, 13, 34, 'G'); g_fill(g, 14, 31, 14, 34, 'G')
    g_fill(g, 11, 35, 16, 36, 'A')
    # 小旗
    g_fill(g, 19, 24, 21, 29, 'B')
    g_fill(g, 20, 24, 20, 29, 'C')
    g_fill(g, 19, 30, 21, 30, 'o')
    # 塔基
    g_fill(g, 3, 40, 24, 42, 'y')
    for x in range(3, 25):
        if (x - 3) % 4 == 0:
            g_fill(g, x, 40, x, 42, 'z')
    g_fill(g, 3, 42, 24, 42, 'z')
    g_fill(g, 4, 43, 23, 43, 'o')
    g_outline(g, 'o')
    return g_img(g)


def make_farm2():
    import random as _r
    rng = _r.Random(37)
    g = grid_new(46, 32)
    # 左上谷仓
    for y in range(2, 8):
        half = int(1 + (y - 2) * 7 / 5.0)
        x0 = 9 - half; x1 = 8 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'B' if (x - x0) % 4 != 2 else 'C'
        g_px(g, x0, y, 'C'); g_px(g, x1, y, 'C')
    g_fill(g, 1, 8, 17, 16, 'E')
    for x in range(1, 18):
        if (x - 1) % 3 == 0:
            for y in range(8, 17):
                g[y][x] = 'F'
    g_fill(g, 1, 16, 17, 16, 'G')
    g_fill(g, 1, 8, 17, 8, 'G')
    # 谷仓门
    g_fill(g, 7, 10, 11, 16, 'G')
    g_fill(g, 8, 11, 10, 16, 'F')
    g_px(g, 9, 10, 'o'); g_px(g, 9, 13, 'K')
    g_fill(g, 6, 9, 12, 9, 'o')
    # 阁楼小窗
    g_fill(g, 8, 5, 10, 6, 'H')
    # 稻草人
    g_fill(g, 35, 3, 38, 4, 'r')  # 草帽
    g_fill(g, 36, 5, 37, 6, 'n')  # 头
    g_px(g, 36, 5, 'K')
    g_fill(g, 34, 7, 39, 10, 'R')
    g_fill(g, 33, 7, 33, 8, 'R'); g_fill(g, 40, 7, 40, 8, 'R')
    for x in range(34, 40):
        if x % 2 == 0:
            g[11][x] = 'r'
    g_fill(g, 36, 11, 36, 15, 'F')
    g_fill(g, 34, 15, 38, 15, 'r')
    g_fill(g, 36, 16, 36, 17, 'G')
    # 麦田
    g_fill(g, 1, 18, 44, 29, 'K')
    for y in range(18, 30):
        for x in range(1, 45):
            r = rng.random()
            if y % 4 == 0:
                g[y][x] = 'K'
            elif y % 4 == 1:
                g[y][x] = 'J' if r < 0.5 else 'K'
            else:
                if r < 0.68:
                    g[y][x] = 'r'
                elif r < 0.86:
                    g[y][x] = 'I'
                elif r < 0.94:
                    g[y][x] = 's'
                else:
                    g[y][x] = '4'
    # 田垄的竖向麦束阴影
    for x in range(3, 44, 5):
        for y in range(18, 30):
            if g[y][x] in ('r', 'I', '4'):
                g[y][x] = 's' if g[y][x] == 'r' else 'I'
    # 田边木栅栏
    for x in range(1, 45):
        g[29][x] = 'F' if x % 6 not in (0, 1) else 'G'
    for x in range(3, 45, 6):
        for y in range(26, 31):
            g[y][x] = 'E' if y > 27 else 'F'
        g_px(g, x, 26, 'r')
    g_fill(g, 1, 30, 44, 30, 'o')
    g_outline(g, 'o')
    return g_img(g)


def make_graveyard2():
    import random as _r
    rng = _r.Random(51)
    g = grid_new(46, 36)
    # 枯树（左上）
    g_fill(g, 7, 8, 9, 22, '2')
    for y in range(8, 23):
        g_px(g, 8, y, '3')
    # 树枝
    for (x0, y0, x1, y1) in [(8, 12, 2, 6), (8, 10, 14, 3), (8, 14, 3, 10), (8, 8, 12, 0), (8, 9, 17, 8), (4, 8, 1, 3), (12, 5, 15, 0)]:
        g_line(g, x0, y0, x1, y1, '2')
        g_line(g, x0 + 1, y0, x1 + 1, y1, '3')
    for (x, y) in [(1, 3), (15, 0), (18, 8), (2, 6), (12, 0)]:
        g_px(g, x, y, '2'); g_px(g, x, y + 1, '2')
    # 墓碑 1
    g_fill(g, 15, 12, 22, 24, 'y')
    g_fill(g, 16, 11, 21, 11, 'y')
    g_fill(g, 17, 10, 20, 10, 'y')
    g_fill(g, 16, 12, 16, 24, 'A')
    g_fill(g, 21, 13, 21, 24, 'z')
    g_fill(g, 18, 13, 19, 17, 'Q'); g_fill(g, 18, 15, 19, 16, 'P')
    g_line(g, 18, 19, 18, 22, 'Q'); g_line(g, 19, 20, 19, 22, 'Q')
    # 墓碑 2（中间最高）
    g_fill(g, 25, 8, 32, 23, 'y')
    g_fill(g, 26, 7, 31, 7, 'y')
    g_fill(g, 27, 6, 30, 6, 'y')
    g_fill(g, 26, 8, 26, 23, 'A')
    g_fill(g, 31, 9, 31, 23, 'z')
    g_fill(g, 28, 9, 29, 13, 'P'); g_fill(g, 28, 11, 29, 12, 'W')
    g_line(g, 28, 15, 28, 18, 'Q'); g_line(g, 29, 15, 29, 17, 'Q')
    # 墓碑 3（右侧略歪）
    g_fill(g, 35, 13, 42, 23, 'y')
    g_fill(g, 36, 12, 41, 12, 'y')
    g_fill(g, 37, 11, 40, 11, 'y')
    g_fill(g, 36, 13, 36, 23, 'A')
    g_fill(g, 41, 14, 41, 23, 'z')
    g_fill(g, 38, 14, 39, 16, 'P'); g_line(g, 38, 18, 38, 21, 'Q'); g_line(g, 39, 18, 39, 20, 'Q')
    # 坟地泥土
    for y in range(22, 33):
        t = (y - 22) / 10.0
        half = int(6 + t * 16)
        for x in range(23 - half, 24 + half):
            if 0 <= x < 46 and g[y][x] == '.':
                g[y][x] = 'K' if rng.random() < 0.72 else 'J'
    for y in range(24, 33):
        for x in range(46):
            if g[y][x] == 'K' and rng.random() < 0.16:
                g[y][x] = 'J'
            elif g[y][x] == 'K' and rng.random() < 0.06:
                g[y][x] = 'Q'
    # 中央幽绿裂口
    for i, (x, h0) in enumerate([(17, 25), (19, 23), (21, 26), (23, 22), (25, 24), (27, 26), (29, 23)]):
        for y in range(h0, 31):
            if g[y][x] in ('K', 'J', '.'):
                g[y][x] = 'N' if y == h0 else ('L' if (x + y) % 3 == 0 else 'M')
    for (x, y) in [(18, 21), (22, 20), (26, 21), (20, 19), (25, 18)]:
        g_px(g, x, y, 'L')
    # 骨头
    for (x, y) in [(12, 29), (33, 30), (30, 28)]:
        g_px(g, x, y, 'P'); g_px(g, x + 1, y, 'P'); g_px(g, x, y + 1, 'Q')
    g_outline(g, 'o')
    return g_img(g)


def make_ruin(w, h, seed):
    import random as _r
    rng = _r.Random(seed)
    g = grid_new(w, h)
    base = h - 2
    # 断墙残垣
    side = rng.choice((0, 1))
    wall_w = max(6, int(w * rng.uniform(0.30, 0.42)))
    wx0 = 2 if side == 0 else w - 2 - wall_w
    wh = max(5, int(h * rng.uniform(0.5, 0.8)))
    tops = [base - wh + rng.randint(-2, 2) for _ in range(wall_w)]
    for i in range(wall_w):
        top = max(0, tops[i])
        for y in range(top, base + 1):
            ch = 'y'
            if y % 3 == 0 or (i + y // 3) % 5 == 0:
                ch = 'z'
            if i == 0 or y == top:
                ch = 'A' if (i + y) % 2 == 0 else 'y'
            g[y][wx0 + i] = ch
    # 断墙上残留的屋顶红瓦
    for _ in range(rng.randint(2, 5)):
        x = wx0 + rng.randrange(wall_w)
        y = max(0, tops[x - wx0])
        g_px(g, x, y - 1, 'B')
        if rng.random() < 0.5:
            g_px(g, x + 1, y - 1, 'C')
    # 碎砖堆
    for _ in range(max(5, w // 4)):
        bw = rng.randint(2, 4); bh = rng.randint(2, 3)
        bx = rng.randrange(1, max(2, w - bw - 1))
        by = base - rng.randint(0, 2)
        for y in range(by, min(h - 1, by + bh) + 1):
            for x in range(bx, min(w - 1, bx + bw) + 1):
                if g[y][x] == '.':
                    g[y][x] = 'A' if y == by else ('y' if rng.random() < 0.7 else 'z')
    # 焦木梁
    for _ in range(rng.randint(1, 3)):
        x0 = rng.randrange(2, w - 8); y0 = base - rng.randint(1, 3)
        x1 = min(w - 2, x0 + rng.randint(4, 9)); y1 = max(0, y0 - rng.randint(0, 3))
        g_line(g, x0, y0, x1, y1, 'G')
        g_line(g, x0, y0 + 1, x1, y1 + 1, 'F')
    # 地面轮廓
    for x in range(1, w - 1):
        if g[base + 1][x] == '.':
            g[base + 1][x] = 'o' if rng.random() < 0.6 else '.'
    g_outline(g, 'o')
    return g_img(g)


def make_villager(frame):
    """更硬朗方正比例的村民（头不再圆鼓鼓，有肩、手臂、双腿）。"""
    g = grid_new(14, 20)
    # 方块头 + 平顶头发
    g_fill(g, 4, 1, 9, 6, 'n')
    g_fill(g, 4, 1, 9, 2, 'q')
    g_fill(g, 3, 2, 3, 3, 'q'); g_fill(g, 10, 2, 10, 3, 'q')
    g_fill(g, 4, 3, 4, 5, 'p')
    g_px(g, 5, 4, 'e'); g_px(g, 8, 4, 'e')
    g_px(g, 6, 6, 'p'); g_px(g, 7, 6, 'p')
    g_fill(g, 5, 7, 8, 7, 'p')
    # 躯干
    g_fill(g, 4, 8, 9, 12, 'R')
    g_fill(g, 9, 9, 9, 12, 'S')
    g_fill(g, 5, 9, 6, 9, 'S')
    g_fill(g, 4, 13, 9, 13, 'q')
    g_px(g, 6, 13, 'r'); g_px(g, 7, 13, 'r')
    if frame == 0:
        g_fill(g, 2, 8, 3, 11, 'R'); g_fill(g, 2, 12, 3, 12, 'n')
        g_fill(g, 10, 8, 11, 11, 'S'); g_fill(g, 10, 12, 11, 12, 'n')
        g_fill(g, 4, 14, 5, 18, 'i'); g_fill(g, 8, 14, 9, 18, 'i')
        g_fill(g, 4, 19, 5, 19, 'k'); g_fill(g, 8, 19, 9, 19, 'k')
        g_fill(g, 5, 15, 5, 17, 'j'); g_fill(g, 8, 15, 8, 17, 'j')
    else:
        g_fill(g, 2, 9, 3, 11, 'R'); g_fill(g, 1, 12, 2, 12, 'n')
        g_fill(g, 10, 8, 11, 10, 'S'); g_fill(g, 11, 11, 12, 11, 'n')
        g_fill(g, 3, 14, 5, 18, 'i'); g_fill(g, 8, 14, 10, 18, 'i')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 8, 19, 10, 19, 'k')
        g_fill(g, 4, 15, 4, 17, 'j'); g_fill(g, 8, 15, 8, 17, 'j')
    g_outline(g, 'o')
    return g_img(g)


def make_soldier(frame):
    """更硬朗的士兵：平顶铁盔、胸甲、盾、长剑、分开的双腿。"""
    g = grid_new(16, 20)
    # 铁盔
    g_fill(g, 5, 0, 10, 0, 't')
    g_fill(g, 4, 1, 11, 3, 't')
    g_fill(g, 5, 1, 10, 1, 'u')
    g_fill(g, 3, 3, 12, 3, 'v')
    g_fill(g, 5, 4, 10, 6, 'n')
    g_fill(g, 4, 4, 4, 6, 't'); g_fill(g, 11, 4, 11, 6, 't')
    g_fill(g, 7, 3, 8, 6, 'v')
    g_px(g, 5, 5, 'e'); g_px(g, 10, 5, 'e')
    g_fill(g, 6, 7, 9, 7, 'p')
    # 身体 + 蓝罩衫 + 胸甲
    g_fill(g, 4, 8, 11, 13, 'w')
    g_fill(g, 5, 9, 10, 12, 't')
    g_fill(g, 6, 9, 9, 10, 'u')
    g_fill(g, 5, 11, 10, 11, 'v')
    g_fill(g, 4, 13, 11, 13, 'G')
    g_fill(g, 7, 13, 8, 13, 'r')
    # 右侧长剑
    g_fill(g, 14, 3, 14, 10, 'A')
    g_px(g, 14, 2, 'u'); g_px(g, 14, 3, 'W')
    g_fill(g, 13, 10, 15, 10, 'r')
    g_fill(g, 14, 11, 14, 12, 'G')
    # 左臂 + 圆角方盾
    g_fill(g, 2, 9, 3, 11, 'w'); g_fill(g, 2, 12, 3, 12, 'n')
    g_fill(g, 0, 10, 0, 13, 'A') if False else None
    g_fill(g, 1, 9, 1, 14, 't')
    g_fill(g, 0, 11, 0, 13, 'A')
    g_fill(g, 11, 9, 12, 11, 'u'); g_fill(g, 12, 12, 13, 12, 'n')
    g_px(g, 2, 11, 'B'); g_px(g, 2, 12, 'B')
    # 双腿
    if frame == 0:
        g_fill(g, 4, 14, 6, 18, 'x'); g_fill(g, 9, 14, 11, 18, 'x')
        g_fill(g, 4, 19, 6, 19, 'k'); g_fill(g, 9, 19, 11, 19, 'k')
    else:
        g_fill(g, 3, 14, 5, 18, 'x'); g_fill(g, 9, 14, 12, 18, 'x')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 9, 19, 12, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)

def make_soldier_era(frame, era):
    """按时代换装的士兵：旧石器木棒/兽皮 → 新石器石矛/麻布 → 青铜剑甲 → 铁器（原铁甲造型）。"""
    if era >= 3:
        return make_soldier(frame)
    g = grid_new(16, 20)
    if era == 0:
        # 旧石器时代：兽皮帽、兽皮衣、石矛、木盾
        g_fill(g, 5, 0, 10, 0, 'T')
        g_fill(g, 4, 1, 11, 3, 'T')
        g_fill(g, 5, 1, 10, 1, 'E')
        g_fill(g, 3, 3, 12, 3, 'G')
        g_fill(g, 5, 4, 10, 6, 'n')
        g_fill(g, 4, 4, 4, 6, 'T'); g_fill(g, 11, 4, 11, 6, 'T')
        g_fill(g, 5, 7, 10, 7, 'q')
        g_px(g, 5, 5, 'e'); g_px(g, 10, 5, 'e')
        g_fill(g, 4, 8, 11, 13, 'T')
        g_fill(g, 5, 9, 10, 11, 'E')
        g_fill(g, 5, 12, 10, 13, 'G')
        g_fill(g, 4, 13, 11, 13, 'G'); g_fill(g, 7, 13, 8, 13, 'r')
        # 石矛（木杆 + 打制石尖）
        g_fill(g, 14, 3, 14, 13, 'F')
        g_px(g, 13, 1, 'y'); g_px(g, 14, 0, 'A'); g_px(g, 15, 1, 'y'); g_fill(g, 14, 1, 14, 2, 'A')
        g_px(g, 14, 6, 'G'); g_px(g, 14, 10, 'G')
        # 木盾 + 手臂
        g_fill(g, 2, 9, 3, 11, 'T'); g_fill(g, 2, 12, 3, 12, 'n')
        g_fill(g, 0, 10, 1, 14, 'F'); g_fill(g, 1, 9, 1, 14, 'G'); g_px(g, 0, 12, 'y')
        g_fill(g, 11, 9, 12, 11, 'E'); g_fill(g, 12, 12, 13, 12, 'n')
    elif era == 1:
        # 新石器时代：麻布衣、头带、磨制石矛
        g_fill(g, 5, 0, 10, 1, 'q')
        g_fill(g, 4, 2, 11, 3, 'q')
        g_fill(g, 4, 3, 11, 3, 'r')
        g_fill(g, 5, 4, 10, 6, 'n')
        g_fill(g, 4, 4, 4, 6, 'q'); g_fill(g, 11, 4, 11, 6, 'q')
        g_px(g, 5, 5, 'e'); g_px(g, 10, 5, 'e')
        g_fill(g, 6, 7, 9, 7, 'p')
        g_fill(g, 4, 8, 11, 13, 'R')
        g_fill(g, 9, 9, 11, 12, 'S')
        g_fill(g, 4, 13, 11, 13, 'T'); g_fill(g, 7, 13, 8, 13, 'r')
        # 磨制石矛
        g_fill(g, 14, 3, 14, 13, 'F')
        g_px(g, 14, 0, 'W'); g_fill(g, 13, 1, 15, 1, 'A'); g_fill(g, 14, 2, 14, 2, 'A')
        g_px(g, 14, 6, 'G'); g_px(g, 14, 10, 'G')
        g_fill(g, 2, 9, 3, 11, 'R'); g_fill(g, 2, 12, 3, 12, 'n')
        g_fill(g, 0, 10, 1, 14, 'G'); g_fill(g, 1, 9, 1, 14, 'F')
        g_fill(g, 0, 12, 0, 13, 'A'); g_px(g, 1, 11, 'y')
        g_fill(g, 11, 9, 12, 11, 'S'); g_fill(g, 12, 12, 13, 12, 'n')
    else:
        # 青铜时代：青铜盔甲、青铜剑、青铜盾
        g_fill(g, 5, 0, 10, 0, 'E')
        g_fill(g, 4, 1, 11, 3, 'E')
        g_fill(g, 5, 1, 10, 1, 'r')
        g_fill(g, 3, 3, 12, 3, 's')
        g_fill(g, 5, 4, 10, 6, 'n')
        g_fill(g, 4, 4, 4, 6, 'E'); g_fill(g, 11, 4, 11, 6, 'E')
        g_fill(g, 7, 3, 8, 6, 's')
        g_px(g, 5, 5, 'e'); g_px(g, 10, 5, 'e')
        g_fill(g, 6, 7, 9, 7, 'p')
        g_fill(g, 4, 8, 11, 13, 'w')
        g_fill(g, 5, 9, 10, 12, 'E')
        g_fill(g, 6, 9, 9, 10, 'r')
        g_fill(g, 5, 11, 10, 11, 's')
        g_fill(g, 4, 13, 11, 13, 'G')
        g_fill(g, 7, 13, 8, 13, 'r')
        g_fill(g, 14, 3, 14, 10, 'r')
        g_px(g, 14, 2, 'W'); g_px(g, 14, 3, 'r')
        g_fill(g, 13, 10, 15, 10, 'E')
        g_fill(g, 14, 11, 14, 12, 'G')
        g_fill(g, 2, 9, 3, 11, 'w'); g_fill(g, 2, 12, 3, 12, 'n')
        g_fill(g, 1, 9, 1, 14, 'E'); g_fill(g, 0, 11, 0, 13, 'r')
        g_px(g, 2, 11, 'B'); g_px(g, 2, 12, 'B')
        g_fill(g, 11, 9, 12, 11, 'r'); g_fill(g, 12, 12, 13, 12, 'n')
    if frame == 0:
        g_fill(g, 4, 14, 6, 18, 'i'); g_fill(g, 9, 14, 11, 18, 'i')
        g_fill(g, 4, 19, 6, 19, 'k'); g_fill(g, 9, 19, 11, 19, 'k')
    else:
        g_fill(g, 3, 14, 5, 18, 'i'); g_fill(g, 9, 14, 12, 18, 'i')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 9, 19, 12, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)

def make_soldier_stone(frame):
    """旧石器最开始（科技树未点木柄长矛）：兽皮衣 + 手里只有一块尖锐石头。"""
    g = grid_new(16, 20)
    g_fill(g, 5, 0, 10, 0, 'T')
    g_fill(g, 4, 1, 11, 3, 'T')
    g_fill(g, 5, 1, 10, 1, 'E')
    g_fill(g, 3, 3, 12, 3, 'G')
    g_fill(g, 5, 4, 10, 6, 'n')
    g_fill(g, 4, 4, 4, 6, 'T'); g_fill(g, 11, 4, 11, 6, 'T')
    g_fill(g, 5, 7, 10, 7, 'q')
    g_px(g, 5, 5, 'e'); g_px(g, 10, 5, 'e')
    g_fill(g, 4, 8, 11, 13, 'T')
    g_fill(g, 5, 9, 10, 11, 'E')
    g_fill(g, 5, 12, 10, 13, 'G')
    g_fill(g, 4, 13, 11, 13, 'G'); g_fill(g, 7, 13, 8, 13, 'r')
    # 左臂 + 木盾
    g_fill(g, 2, 9, 3, 11, 'T'); g_fill(g, 2, 12, 3, 12, 'n')
    g_fill(g, 0, 10, 1, 14, 'F'); g_fill(g, 1, 9, 1, 14, 'G'); g_px(g, 0, 12, 'y')
    # 右手举着打制出来的尖锐石块（不是长矛）
    g_fill(g, 11, 8, 12, 11, 'T'); g_fill(g, 12, 12, 13, 12, 'n')
    g_fill(g, 14, 7, 14, 10, 'y'); g_px(g, 14, 6, 'A'); g_px(g, 15, 8, 'A'); g_px(g, 14, 11, 'z')
    if frame == 0:
        g_fill(g, 4, 14, 6, 18, 'i'); g_fill(g, 9, 14, 11, 18, 'i')
        g_fill(g, 4, 19, 6, 19, 'k'); g_fill(g, 9, 19, 11, 19, 'k')
    else:
        g_fill(g, 3, 14, 5, 18, 'i'); g_fill(g, 9, 14, 12, 18, 'i')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 9, 19, 12, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)

def make_scholar(frame, era):
    """各时代的科研人员（长老/巫祝/史官/学者），长袍与手里研究工具不同。"""
    g = grid_new(14, 20)
    robe = [('T', 'G', 'E'), ('R', 'S', 'r'), ('w', 'x', 'r'), ('V', 'W', 's')][era]
    trim = ['r', 'r', 'r', 's'][era]
    # 头
    g_fill(g, 4, 1, 9, 6, 'n')
    g_fill(g, 4, 1, 9, 2, ['q', 'q', 'q', 'q'][era])
    if era == 0:
        g_fill(g, 3, 2, 10, 3, 'G')  # 兽皮兜帽
        g_fill(g, 5, 6, 8, 7, 'q')   # 长胡子
    elif era == 1:
        g_fill(g, 4, 2, 9, 2, trim)  # 头带
    elif era == 2:
        g_fill(g, 3, 0, 10, 1, 's'); g_fill(g, 4, 1, 9, 1, 'r')  # 冠
    else:
        g_fill(g, 4, 1, 9, 2, 'W'); g_fill(g, 5, 2, 8, 2, trim)  # 布巾
    g_px(g, 5, 4, 'e'); g_px(g, 8, 4, 'e')
    g_fill(g, 5, 6, 8, 6, 'p')
    # 长袍
    g_fill(g, 3, 8, 10, 17, robe[0])
    g_fill(g, 8, 9, 10, 16, robe[1])
    g_fill(g, 3, 8, 10, 8, trim)
    g_fill(g, 6, 9, 7, 16, robe[1])
    # 手臂 + 手里研究物品
    if frame == 0:
        g_fill(g, 1, 9, 2, 12, robe[0]); g_fill(g, 1, 13, 2, 13, 'n')
        g_fill(g, 11, 9, 12, 12, robe[1]); g_fill(g, 11, 13, 12, 13, 'n')
    else:
        g_fill(g, 1, 10, 2, 12, robe[0]); g_fill(g, 0, 13, 1, 13, 'n')
        g_fill(g, 11, 9, 12, 11, robe[1]); g_fill(g, 12, 12, 13, 12, 'n')
    if era == 0:
        g_fill(g, 12, 11, 12, 13, 'y'); g_px(g, 12, 10, 'A')
    elif era == 1:
        g_line(g, 12, 9, 12, 14, 'r'); g_px(g, 11, 11, 's'); g_px(g, 13, 12, 's')
    elif era == 2:
        g_fill(g, 12, 10, 12, 14, 'E'); g_fill(g, 11, 11, 13, 11, 'F')
    else:
        g_fill(g, 11, 11, 12, 14, 'W'); g_fill(g, 12, 9, 12, 11, 'F'); g_px(g, 12, 15, 'q')
    if frame == 0:
        g_fill(g, 4, 18, 4, 19, 'k'); g_fill(g, 8, 18, 8, 19, 'k')
    else:
        g_fill(g, 3, 18, 4, 19, 'k'); g_fill(g, 8, 18, 9, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)

def make_academy2():
    """学宫/祭坛/书院（各时代共用建筑外观，石基+木梁+书卷招牌）。"""
    g = grid_new(34, 30)
    # 屋顶（红瓦/茅草色）
    for i in range(11):
        y = 3 + i
        x0 = 6 + i * 2
        x1 = 27 - i * 2
        if x1 >= x0:
            g_fill(g, x0, y, x1, y, 'B')
            g_fill(g, x0 + 1, y, x1 - 1, y, 'C' if i % 2 == 0 else 'B')
    g_fill(g, 5, 13, 28, 13, 'C')
    # 墙体
    g_fill(g, 5, 14, 28, 25, 'D')
    g_fill(g, 5, 14, 28, 14, 'F')
    g_fill(g, 5, 14, 5, 25, 'F'); g_fill(g, 28, 14, 28, 25, 'F')
    g_fill(g, 10, 14, 11, 25, 'E'); g_fill(g, 22, 14, 23, 25, 'E')
    # 门
    g_fill(g, 15, 18, 18, 25, 'G'); g_fill(g, 16, 19, 17, 23, 'K')
    # 窗
    g_fill(g, 7, 17, 9, 20, 'H'); g_fill(g, 24, 17, 26, 20, 'H')
    # 书卷招牌
    g_fill(g, 15, 9, 18, 12, 'V'); g_fill(g, 15, 9, 18, 9, 'F'); g_fill(g, 15, 12, 18, 12, 'F')
    g_px(g, 16, 10, 'q'); g_px(g, 17, 10, 'q'); g_px(g, 16, 11, 'q'); g_px(g, 17, 11, 'q')
    # 台基
    g_fill(g, 3, 25, 30, 26, 'y'); g_fill(g, 2, 26, 31, 27, 'z')
    g_fill(g, 6, 27, 27, 27, 'y'); g_fill(g, 4, 28, 29, 28, 'z')
    g_outline(g, 'o')
    return g_img(g)


def make_walker(frame):
    """更硬朗的行尸：方下巴、烂牙、伸出的手臂、分开的破裤腿。"""
    g = grid_new(16, 20)
    g_fill(g, 4, 1, 11, 6, 'a')
    g_fill(g, 5, 0, 7, 0, 'c'); g_px(g, 9, 0, 'c'); g_px(g, 10, 0, 'a')
    g_fill(g, 5, 1, 10, 1, 'b')
    g_fill(g, 11, 2, 11, 5, 'c')
    g_fill(g, 5, 4, 5, 4, 'c'); g_px(g, 6, 4, 'd'); g_fill(g, 9, 4, 10, 4, 'c'); g_px(g, 9, 4, 'd')
    g_fill(g, 6, 6, 10, 6, 'e')
    g_px(g, 6, 6, 'W'); g_px(g, 8, 6, 'W'); g_px(g, 10, 6, 'W')
    g_fill(g, 4, 7, 11, 7, 'c')
    # 破上衣
    g_fill(g, 3, 8, 12, 13, 't')
    g_fill(g, 4, 8, 7, 9, 'g')
    g_fill(g, 5, 12, 8, 13, 'c')
    g_fill(g, 9, 9, 11, 13, 'h')
    g_fill(g, 3, 13, 12, 13, 'h')
    if frame == 0:
        g_fill(g, 0, 10, 2, 11, 'a'); g_px(g, 0, 11, 'b'); g_fill(g, 2, 9, 3, 11, 't')
        g_fill(g, 12, 9, 13, 13, 't'); g_fill(g, 12, 14, 13, 14, 'a')
        g_fill(g, 4, 14, 6, 18, 'i'); g_fill(g, 9, 14, 11, 18, 'i')
        g_fill(g, 4, 19, 6, 19, 'k'); g_fill(g, 9, 19, 11, 19, 'k')
        g_fill(g, 10, 16, 10, 17, 'a')
    else:
        g_fill(g, 1, 11, 2, 12, 'a'); g_fill(g, 2, 10, 3, 12, 't')
        g_fill(g, 12, 10, 13, 14, 't'); g_fill(g, 12, 15, 13, 15, 'a')
        g_fill(g, 3, 14, 5, 18, 'i'); g_fill(g, 10, 14, 12, 18, 'i')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 10, 19, 12, 19, 'k')
        g_fill(g, 4, 16, 4, 17, 'a')
    g_outline(g, 'o')
    return g_img(g)


def make_runner(frame):
    g = grid_new(16, 20)
    g_fill(g, 4, 2, 11, 7, 'b')
    g_fill(g, 5, 1, 8, 1, 'a'); g_px(g, 9, 1, 'c'); g_fill(g, 10, 2, 10, 2, 'c')
    g_fill(g, 5, 2, 9, 2, 'b')
    g_fill(g, 5, 5, 5, 5, 'c'); g_px(g, 6, 5, 'd'); g_px(g, 9, 5, 'd')
    g_fill(g, 6, 7, 10, 7, 'e'); g_px(g, 7, 7, 'W'); g_px(g, 9, 7, 'W')
    g_fill(g, 4, 8, 11, 8, 'c')
    # 破红布
    g_fill(g, 3, 9, 12, 13, 'l')
    g_fill(g, 4, 9, 7, 10, 'm'); g_fill(g, 8, 12, 11, 13, 'm')
    g_fill(g, 5, 12, 6, 13, 'c')
    if frame == 0:
        g_fill(g, 0, 9, 2, 10, 'b'); g_px(g, 0, 10, 'a'); g_fill(g, 2, 9, 3, 11, 'l')
        g_fill(g, 12, 10, 13, 13, 'l'); g_fill(g, 12, 14, 13, 14, 'a')
        g_fill(g, 3, 14, 5, 17, 'i'); g_fill(g, 7, 14, 8, 16, 'j'); g_fill(g, 10, 14, 12, 18, 'i')
        g_fill(g, 3, 18, 5, 19, 'k'); g_fill(g, 10, 19, 12, 19, 'k')
    else:
        g_fill(g, 1, 10, 2, 11, 'b'); g_fill(g, 2, 9, 3, 11, 'l')
        g_fill(g, 12, 9, 13, 13, 'l'); g_fill(g, 11, 14, 12, 14, 'a')
        g_fill(g, 4, 14, 6, 18, 'i'); g_fill(g, 9, 14, 10, 16, 'j'); g_fill(g, 11, 15, 12, 18, 'i')
        g_fill(g, 4, 19, 6, 19, 'k'); g_fill(g, 11, 18, 12, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)


def make_lumber_camp():
    g = grid_new(30, 24)
    # 后面的小棚屋：红瓦顶 + 木柱
    for y in range(2, 8):
        half = int(2 + (y - 2) * 7 / 5.0)
        x0 = 21 - half; x1 = 20 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'B' if (x - x0) % 4 != 2 else 'C'
        g_px(g, x0, y, 'C'); g_px(g, x1, y, 'C')
    g_fill(g, 12, 8, 29, 9, 'G')
    for x in (13, 18, 24, 28):
        g_fill(g, x, 9, x, 18, 'F' if x % 2 else 'E')
    # 棚下木板
    for y in range(12, 18):
        g_fill(g, 14, y, 27, y, 'E' if y % 2 == 0 else 'F')
        if y % 3 == 0:
            g_fill(g, 14, y, 27, y, 'G')
    # 左边堆叠的原木（露出年轮）
    logs = [(4, 18, 5), (10, 18, 5), (7, 14, 5), (13, 14, 5), (10, 10, 5)]
    for (cx, cy, rr) in logs:
        for y in range(cy - 3, cy + 4):
            for x in range(cx - 4, cx + 5):
                if (x - cx) ** 2 + ((y - cy) * 1.25) ** 2 <= rr * rr:
                    g[y][x] = 'G' if (x - cx) ** 2 + (y - cy) ** 2 > (rr - 1.2) ** 2 else 'E'
                if abs(x - cx) + abs(y - cy) == 1:
                    g[y][x] = 'F'
        # 年轮
        g_px(g, cx, cy, 's'); g_px(g, cx - 1, cy, 'F'); g_px(g, cx + 1, cy, 'F')
        g_px(g, cx, cy - 1, 'F'); g_px(g, cx, cy + 1, 'F')
    # 插在地上的斧头
    g_line(g, 22, 12, 25, 4, 'F')
    g_line(g, 23, 12, 26, 4, 'E')
    g_fill(g, 24, 3, 27, 5, 't'); g_fill(g, 25, 3, 27, 3, 'A')
    g_outline(g, 'o')
    return g_img(g)


def make_quarry():
    g = grid_new(32, 26)
    # 阶梯状采石坑
    stone_rows(g, 2, 12, 30, 22, __import__('random').Random(61), 4, 6)
    for step in range(3):
        x0 = 4 + step * 4; x1 = 28 - step * 4
        y0 = 12 + step * 3
        g_fill(g, x0, y0, x1, y0, 'A')
        for x in range(x0, x1 + 1):
            if (x - x0) % 7 == 3:
                g_fill(g, x, y0, x, y0 + 1, 'z')
    # 坑底
    g_fill(g, 10, 20, 22, 22, 'z')
    g_fill(g, 12, 21, 20, 21, 'y')
    # 木制吊架
    g_fill(g, 24, 4, 25, 17, 'F')
    g_line(g, 24, 5, 20, 5, 'G'); g_line(g, 24, 5, 28, 7, 'E')
    g_fill(g, 20, 6, 20, 11, 'o')
    # 吊起的石块
    g_fill(g, 18, 11, 22, 15, 'A')
    g_fill(g, 19, 12, 21, 14, 'y')
    g_fill(g, 22, 13, 22, 15, 'z')
    # 轨道 + 矿车
    for x in range(2, 30):
        if x % 4 < 2:
            g[23][x] = 'U'
    g_fill(g, 3, 19, 10, 22, 'z')
    g_fill(g, 4, 20, 9, 22, 'A')
    g_fill(g, 5, 20, 8, 20, 'r')
    g_fill(g, 4, 18, 9, 18, 'o')
    g_fill(g, 3, 22, 3, 23, 'U'); g_fill(g, 10, 22, 10, 23, 'U')
    # 散落石块
    for (x, y) in [(14, 23), (16, 22), (27, 22)]:
        g_fill(g, x, y, x + 2, y + 1, 'y')
        g_px(g, x, y, 'A')
    g_outline(g, 'o')
    return g_img(g)


def make_barricade():
    g = grid_new(22, 16)
    # 交叉木桩拒马
    for (x0, y0, x1, y1) in [(2, 14, 18, 3), (19, 14, 4, 3)]:
        g_line(g, x0, y0, x1, y1, 'F')
        g_line(g, x0 + 1, y0, x1 + 1, y1, 'E')
        g_line(g, x0, y0 - 1, x1, y1 - 1, 'G')
        # 削尖的木头端点
        g_px(g, x1, y1, 'A'); g_px(g, x1 + 1, y1, 'A'); g_px(g, x1, y1 - 1, 'A')
    # 横木
    g_line(g, 1, 10, 20, 7, 'F')
    g_line(g, 1, 9, 20, 6, 'G')
    g_line(g, 1, 11, 20, 8, 'E')
    # 中间的支撑架
    g_fill(g, 9, 6, 12, 13, 'G')
    g_fill(g, 10, 7, 11, 12, 'F')
    # 铁箍/绳索
    for x in (6, 15):
        g_fill(g, x, 8, x, 10, 'Q')
    # 底脚
    g_line(g, 1, 15, 8, 13, 'F'); g_line(g, 14, 13, 20, 15, 'F')
    g_outline(g, 'o')
    return g_img(g)


def make_brazier():
    g = grid_new(20, 24)
    # 火焰（静态像素材质，游戏里再叠加闪动）
    for y in range(2, 10):
        half = max(1, (y - 1) // 2)
        for x in range(10 - half, 10 + half + 1):
            g[y][x] = 'X' if (x + y) % 3 else 'r'
        g_px(g, 10, y, 'W' if y < 7 and (y % 2 == 0) else 'Y')
    for y in range(5, 10):
        half = max(2, (y - 4) // 2 + 2)
        for x in range(10 - half, 10 + half + 1):
            if g[y][x] == '.' or y >= 7:
                g[y][x] = 'Y' if (x + y) % 2 == 0 else 'X'
    # 灰烬
    g_fill(g, 6, 9, 13, 10, 'K'); g_fill(g, 7, 9, 12, 9, 'e')
    for (x, y) in [(8, 9), (11, 9), (10, 8)]:
        g_px(g, x, y, 'X')
    # 铁火盆
    g_fill(g, 4, 11, 15, 14, 'U')
    g_fill(g, 5, 11, 14, 11, 'A')
    g_fill(g, 5, 14, 14, 14, 'z')
    for x in range(5, 15, 3):
        g_px(g, x, 12, 'v' if x % 2 else 'u')
    g_fill(g, 6, 15, 13, 15, 'G')
    # 石座
    g_fill(g, 7, 16, 12, 22, 'y')
    for y in range(16, 23):
        g_px(g, 7, y, 'z'); g_px(g, 12, y, 'z')
        if y % 3 == 0:
            g_fill(g, 7, y, 12, y, 'z')
    g_fill(g, 5, 22, 14, 23, 'y'); g_fill(g, 5, 23, 14, 23, 'z')
    g_outline(g, 'o')
    return g_img(g)


def make_hammer():
    g = grid_new(16, 16)
    # 木柄
    g_line(g, 3, 13, 11, 5, 'F')
    g_line(g, 4, 13, 12, 5, 'E')
    g_line(g, 2, 13, 10, 5, 'G')
    # 铁锤头
    g_fill(g, 8, 2, 14, 6, 't')
    g_fill(g, 9, 2, 13, 2, 'u')
    g_fill(g, 13, 3, 14, 6, 'v')
    g_fill(g, 8, 6, 14, 6, 'v')
    g_fill(g, 10, 3, 12, 4, 'A')
    g_fill(g, 11, 3, 12, 4, 'u')
    g_px(g, 13, 2, 'o')
    g_outline(g, 'o')
    return g_img(g)


def make_wood():
    g = grid_new(14, 12)
    # 一捆木板
    g_fill(g, 2, 3, 11, 9, 'E')
    for y in range(3, 10, 2):
        g_fill(g, 2, y, 11, y, 'F')
    g_fill(g, 2, 3, 11, 3, 'G')
    # 端面年轮
    for (cx, cy) in [(4, 4), (9, 6), (5, 8)]:
        g_px(g, cx, cy, 'G'); g_px(g, cx + 1, cy, 's'); g_px(g, cx, cy + 1, 'F')
    # 绑绳
    g_fill(g, 6, 2, 7, 10, 'T'); g_fill(g, 6, 5, 7, 5, 'Q')
    g_outline(g, 'o')
    return g_img(g)


def make_icon():
    g = grid_new(32, 32)
    # 夜色底
    g_fill(g, 0, 0, 31, 31, '#')
    # 星点 & 月亮
    for (x, y) in [(20, 3), (26, 2), (29, 7), (17, 5), (23, 8), (4, 3)]:
        g_px(g, x, y, 'P')
    for (x, y) in [(25, 4), (26, 4), (27, 4), (25, 5), (26, 5), (27, 5), (25, 6), (26, 6)]:
        g_px(g, x, y, 'W')
    # 右侧帝国石塔
    stone_rows(g, 20, 14, 29, 28, __import__('random').Random(5), 4, 5)
    for x in range(20, 30):
        g[13][x] = 'A' if x % 2 == 0 else 'y'
        if x % 2 == 0:
            g[12][x] = 'A'
        if x % 3 == 0:
            g[13][x] = 'y'
    g_fill(g, 21, 16, 23, 20, 'o'); g_fill(g, 22, 17, 22, 19, 'H')
    g_fill(g, 24, 12, 25, 12, 'o'); g_fill(g, 23, 11, 26, 11, 'B'); g_fill(g, 24, 10, 25, 10, 'C')
    # 僵尸大头
    # 头轮廓
    for y in range(7, 22):
        half = 8 if 9 <= y <= 18 else (7 if y in (8, 19) else 5)
        for x in range(12 - half, 12 + half + 1):
            g[y][x] = 'a'
    # 头顶破口/头发
    for x in range(9, 15):
        g[7][x] = '2' if x % 2 == 0 else 'c'
    g_fill(g, 10, 6, 12, 6, 'c')
    # 高光/阴影
    for (x, y) in [(6, 10), (7, 9), (8, 9), (6, 11), (7, 10), (8, 10), (9, 9), (10, 8), (11, 8)]:
        g_px(g, x, y, 'b')
    for y in range(15, 22):
        for x in range(4, 21):
            if 5 <= x <= 19 and g[y][x] == 'a' and (x > 15 or y > 19):
                g[y][x] = 'c'
    # 眼睛（左大右小，有神）
    g_fill(g, 7, 12, 10, 14, 'o'); g_fill(g, 8, 13, 9, 14, 'd')
    g_fill(g, 14, 12, 16, 14, 'o'); g_fill(g, 15, 13, 15, 14, 'd')
    g_px(g, 8, 13, 'W')
    # 嘴 + 牙
    g_fill(g, 8, 17, 16, 20, 'e')
    g_fill(g, 8, 17, 16, 17, 'c')
    for x in (9, 11, 13, 15):
        g_px(g, x, 17, 'W')
    for x in (10, 14):
        g_px(g, x, 19, 'W')
    g_fill(g, 9, 19, 12, 19, 'l')
    # 耳朵
    g_fill(g, 3, 13, 4, 15, 'a'); g_px(g, 3, 14, 'c')
    g_fill(g, 20, 13, 20, 15, 'a')
    # 破衣服肩膀
    g_fill(g, 3, 22, 21, 28, 'f')
    for x in range(3, 22):
        if x % 5 == 1:
            for y in range(22, 29):
                g[y][x] = 'h'
        if x % 5 == 3 and 23 <= x <= 19:
            for y in range(22, 26):
                g[y][x] = 'g'
    g_fill(g, 4, 22, 20, 22, 'g')
    for (x, y) in [(5, 28), (8, 28), (12, 28), (16, 28), (19, 28)]:
        g_px(g, x, y, 'h')
    g_fill(g, 9, 24, 12, 27, 'l')  # 衣上血渍
    g_px(g, 10, 25, 'm'); g_px(g, 11, 26, 'm')
    # 描边（主动画一次）
    g_outline(g, 'o')
    # 外框（覆盖边缘 2px）
    for x in range(32):
        for y in (0, 1, 30, 31):
            g[y][x] = 'B' if y in (0, 31) else 'C'
        for y in (0, 1, 30, 31):
            g[y][x] = 'C' if (y in (0, 1)) else 'B' if y == 30 else 'C'
    for y in range(32):
        for x in (0, 1, 30, 31):
            g[y][x] = 'B'
        g[y][0] = 'C'; g[y][31] = 'C'
    # 边框铆钉
    for (x, y) in [(0, 0), (1, 0), (0, 1), (31, 0), (30, 0), (31, 1), (0, 31), (0, 30), (31, 31), (31, 30), (30, 31)]:
        g_px(g, x, y, '$')
    return g_img(g)



def sprite(rows, pal=None):
    """把字符矩阵转成 RGBA 图片；短行自动在右侧补透明。"""
    p = PAL if pal is None else pal
    w = max(len(r) for r in rows)
    img = Image.new("RGBA", (w, len(rows)), (0, 0, 0, 0))
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch == '.' or ch == ' ':
                continue
            col = p.get(ch)
            if col is None:
                raise KeyError("unknown color %r in row %d: %r" % (ch, y, r))
            img.putpixel((x, y), col)
    return img


def save(name, img):
    img.save(os.path.join(OUT, name + ".png"))
    return img


# =====================================================================
# 生物
# =====================================================================

# 行尸：16x18，两帧（迈步）
walker_a = [
    ".....oooooo.....",
    "....obbbbbbo....",
    "...obbbbbbbbo...",
    "...obbbbbbbbo...",
    "...obcdcbcdco...",
    "...obbceecbbo...",
    "....obbccbbo....",
    "....oaaaaao.....",
    "...oaffffaao....",
    "..oaffffaffo....",
    ".oabfffaaffo....",
    ".oaofffaaffo....",
    "..offffaffo.....",
    "..ooffffoo......",
    "...oijijo.......",
    "...oijoijo......",
    "..okiookio......",
    "..oo...oo.......",
]
walker_b = [
    ".....oooooo.....",
    "....obbbbbbo....",
    "...obbbbbbbbo...",
    "...obbbbbbbbo...",
    "...obcdcbcdco...",
    "...obbceecbbo...",
    "....obbccbbo....",
    "....oaaaaao.....",
    "...oaffffaao....",
    "..oaffffaffo....",
    ".oabfffaaffo....",
    ".oaofffaaffo....",
    "..offffaffo.....",
    "...offffoo......",
    "...oijjio.......",
    "..oijoiio.......",
    "..okiooki.......",
    "...oo.ooo.......",
]

# 疾行者：更瘦、破红布、向前扑
runner_a = [
    ".....oooooo.....",
    "....obbbbbbo....",
    "...obbbbbbbbo...",
    "...obbbbbbbbo...",
    "...obcdcbcdco...",
    "...obbceecbbo...",
    "....obbccbbo....",
    "....occbbo......",
    "...omaaaao......",
    "..omllffaao.....",
    ".oamllfaaffo....",
    ".oaomllfaao.....",
    "..omllffao......",
    "...omlloo.......",
    "...oijio........",
    "..oij.ijo.......",
    "..oki..oki......",
    "..oo....oo......",
]
runner_b = [
    ".....oooooo.....",
    "....obbbbbbo....",
    "...obbbbbbbbo...",
    "...obbbbbbbbo...",
    "...obcdcbcdco...",
    "...obbceecbbo...",
    "....obbccbbo....",
    "....occbbo......",
    "...omaaaao......",
    "..omllffaao.....",
    ".oamllfaaffo....",
    ".oaomllfaao.....",
    "..omllffao......",
    "...omlloo.......",
    "....oijio.......",
    "...oij.oio......",
    "...oki..ki......",
    "...oo...oo......",
]

# 巨尸：24x26，大块头
brute = [
    "........oooooooo........",
    ".......obbbbbbbbo.......",
    "......obbbbbbbbbbo......",
    "......obbbbbbbbbbo......",
    "......obcddcbcddco......",
    "......obdddcbdddco......",
    "......obbceeeeecbbo.....",
    ".......obbccccbbo.......",
    "....ooooaccccccaooo.....",
    "...oaaaffffffffaaoaao...",
    "..oaabffffffffbfaaoaao..",
    "..oabfffffffffffaaoaaao.",
    "..oabffffhfffffffaoaaao.",
    "..oaaffffhffffffffaaaaao",
    "..oaaffffffffffffffaao..",
    "..oaaffffffffffffffao...",
    "...oaffffffffffffffo....",
    "....offfffffffffffao....",
    "....ooffffffffffffo.....",
    ".....oiiiiijjjjio.......",
    ".....oijjiiijjio........",
    ".....oiiio.oiio.........",
    "....okiio...oiio........",
    "....okiio...oiiko.......",
    "....okio.....oiko.......",
    "....oo.......oo.........",
]

# 喷吐者：背上是发亮的酸囊
spitter = [
    ".....oooooo.....",
    "....obbbbbbo....",
    "...obbbbbbbbo...",
    "...obbbbbbbbo...",
    "...obcdcbcdco...",
    "...obbceecbbo...",
    "....obbccbbo....",
    "...ooaLMaaoo....",
    "..oaaLMLLaao....",
    ".oaafLMLLffao...",
    ".oaaffLLffffo...",
    ".oaaffffffafo...",
    "..oafffffaffo...",
    "..ooffffaoo.....",
    "...oijjio.......",
    "...oijoijo......",
    "..okiookio......",
    "..oo...oo.......",
]

# 村民：14x18，两帧
villager_a = [
    "....oooooo....",
    "...oqqqqqqo...",
    "..oqnnnnnno...",
    "..onnnnnnno...",
    "..onennnneo...",
    "..onnnnnnno...",
    "..opnnnnnpo...",
    "...oRRRRRo....",
    "..oRRRRRRRo...",
    ".oRRRRRRRRRo..",
    ".oRRRRRRRRSSo.",
    ".onSRRRRRRSno.",
    "..oRRRRRRSSo..",
    "..oSSSSSSSSo..",
    "...oJJoJJo....",
    "...oJJoJJo....",
    "...oKKoKKo....",
    "...oo..oo.....",
]
villager_b = [
    "....oooooo....",
    "...oqqqqqqo...",
    "..oqnnnnnno...",
    "..onnnnnnno...",
    "..onennnneo...",
    "..onnnnnnno...",
    "..opnnnnnpo...",
    "...oRRRRRo....",
    "..oRRRRRRRo...",
    ".oRRRRRRRRRo..",
    ".oRRRRRRRRSSo.",
    ".onSRRRRRRSno.",
    "..oRRRRRRSSo..",
    "..oSSSSSSSSo..",
    "...oJJoJJo....",
    "..oJJo.oJJo...",
    "..oKKo.oKKo...",
    "..oo....oo....",
]

# 士兵：16x18，盔甲+盾+剑
soldier_a = [
    ".....oooooo.....",
    "....oVVVVVVo....",
    "...oVVuuuuVVo...",
    "...ouvvvvvuuo...",
    "...ovunnnnnuo...",
    "...ounnnnnnuo...",
    "....opnnnpo.....",
    "....oRRRRRo.....",
    "...otttttttto...",
    "..outtwRwtttuo..",
    "..outwRRRRwtuo..",
    "..oouvRRRRvuuo..",
    ".oXouttRRttuoX..",
    ".oXouUoRRoUuoX..",
    "..oouvRRRRvuoo..",
    "...ottttttto....",
    "...oiiioiio.....",
    "...okko.oko.....",
]
soldier_b = [
    ".....oooooo.....",
    "....oVVVVVVo....",
    "...oVVuuuuVVo...",
    "...ouvvvvvuuo...",
    "...ovunnnnnuo...",
    "...ounnnnnnuo...",
    "....opnnnpo.....",
    "....oRRRRRo.....",
    "...otttttttto...",
    "..outtwRwtttuo..",
    "..outwRRRRwtuo..",
    "..oouvRRRRvuuo..",
    ".oXouttRRttuoX..",
    ".oXouUoRRoUuoX..",
    "..oouvRRRRvuoo..",
    "...ottttttto....",
    "...oiiioiio.....",
    "..okko...oko....",
]

# 尸体（平躺）
corpse_human = [
    "....oooooo..........",
    "...oqqnnnno.........",
    "..oqnWnnnnoo........",
    "..onnnnRRRRRooooo...",
    "...opRRRRRSSSSSS0o..",
    ".....oJJJoJJJJo.....",
    "....oKKo.oKKo.......",
    "....oo...oo.........",
]
corpse_zombie = [
    "....oooooo..........",
    "...obbbbbbo.........",
    "..obdbbbccbo........",
    "..oaooffffffoooo....",
    "...ocfffgghhffgo....",
    ".....oJJJoJJo.......",
    "....oKKo.oKKo.......",
    "....oo...oo.........",
]

# =====================================================================
# 建筑
# =====================================================================

townhall = [
    "................oooooooooo................",
    "...............oBBBBBBBBBBo...............",
    "..............oBBBBBBBBBBBoo..............",
    ".............oBBBBBBBBBBBBBBo.............",
    "............oBBBBBCCBBBBBBBBBo............",
    "...........oBBBBCoCoBBBBBBBBBBo...........",
    "..........oBBBBBBBCCBBBBBBBBBBBo..........",
    ".........oBBBBBBBBCCBBBBBBBBBBBBo.........",
    "........oBBBBBBBBCCBBBBBBBBBBBBBBo........",
    ".......oBBBBBBBBCCBBBBBBBBBBBBBBBBo.......",
    "......oBBBBBBBBCCBBBBBBBBBBBBBBBBBBo......",
    ".....oBBBBBBBBCCBBBBBBBBBBBBBBBBBBBBo.....",
    "....oBBBBBBBBCCBBBBBBBBBBBBBBBBBBBBBBo....",
    "...oBBBBBBBBCCBBBBBBBBBBBBBBBBBBBBBBBBo...",
    "..oooooooooooooooooooooooooooooooooooooo..",
    "..oyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyo..",
    "..oyAAAyyyzzzyyyyAAAAyyyyzzzyyyyAAAAyyyo..",
    "..oyAAAyyyzzzyyyyAAAAyyyyzzzyyyyAAAAyyyo..",
    "..oyyyyzzzyyyyzzzyyyyzzzyyyyzzzyyyyyyyyo..",
    "..oyyzzzyyyyzzzyyyyzzzyyyyzzzyyyyzzzyyyo..",
    "..oyyyyyyyyyyHHHyyyyyyyyyHHHyyyyyyyyyyyo..",
    "..oyyyyAAAAyyyHHHHyyyyyyHHHHyyyAAAAyyyyo..",
    "..oyyyyAAAAyyyzHHHyyyyyyHHHzHHHAAAAyyyyo..",
    "..oyyyyAAAyyyooHHHoooyoooHHHoooyyAAAyyyo..",
    "..oyyyyAAyyyooyyyyyoooyyyyyooyyyyAAyyyo...",
    "..oyyyyyyyyoyyoyyyyooyyyyyoyyyoyyyyyyyyo..",
    "..oyyyyyyyoyyyoyyyyoooyyyyyoyyyoyyyyyyyo..",
    "..oyyyyyyyoyyyyoooooooyyyyoyyyyoyyyyyyyo..",
    "..oyyyyyyyoyyyyHHHHHyyyoyyyyoyyyoyyyyyyo..",
    "..oyyyyyyyoyyyyoHHHHHHHyoyyyoyyyoyyyyyyo..",
    "..oyyyyyyyoyyyyoHHHHHHHyoyyyoyyyoyyyyyyo..",
    "..oyyyyyyyoyyyyoHHHHHHHyoyyyoyyyoyyyyyyo..",
    "..oyyAAAAyoyyyyoHHHHHHHyoyyyoyyyoyAAAAyo..",
    "..oyyAAAAyoyyyyyoHHHHHyooyyyoyyyoyAAAAyo..",
    "..oyyAAAAyoyyyyyoooooooyoyyyoyyyoyAAAAyo..",
    "..oyyzzzzyoyyyyyyyyyyyyyoyyyoyyyoyzzyyyo..",
    "..oyyyyyyyoyyyyyyyyyyyyyoyyyoyyyoyyyyyyo..",
    "..oyyyyyyyoyyyyyOyyyyyyyoyyyoyyyoyyyyyyo..",
    "..oyyyyyyyoyyyyOOyyyyyyyoyyyoyyyoyyyyyyo..",
    "..oyzzzzzyoyyyOOyyyyyyyyoyyyoyyyoyzzzzzo..",
    "..oyAAAAAyoyyyOOyyyyyyyyoyyyoyyyoyAAAAyo...",
    "..oyAAAAAyoyyOOyyyyyyyyyoyyyoyyyoyAAAAyo...",
    "..oyyyyyyyoyyOOyyyyyyyyyyoyyoyyyoyyyyyyo...",
    "..oyyyyyyyoyOOyyyyyyyyyyyoyyoyyyoyyyyyyo...",
    "..oyyyyyyyoyOOOOOOOOOOOOOOyyoyyyoyyyyyyo...",
    "..oyzzzzzyoyyyyyyyyyyyyyyyoyyoyyyoyzzzzzo..",
    "..oyyyyyyyoyyyyyyyyyyyyyyyoyyyyyoyyyyyyo...",
    "..oooooooooooooooooooooooooooooooooooooo...",
]

tower = [
    "............oooooooo............",
    "...........oBBBBBBBBo...........",
    "..........oBBBBBBBBBBo..........",
    ".........oBBBBBBBBBBBBo.........",
    "........oBBBBBBBBBBBBBBo........",
    ".......oBBBBBBBBBBBBBBBBo.......",
    "......oBBBBBBBBBBBBBBBBBBo......",
    ".....oooooooooooooooooooooo.....",
    ".....oEEEEEEEEEEEEEEEEEEEEo.....",
    ".....oEEFFEEFFEEFFEEFFEEEEo.....",
    ".....oEEFFEEFFEEFFEEFFEEEEo.....",
    ".....oGGGGGGGGGGGGGGGGGGGGo.....",
    ".....oyyyyyyyyyyyyyyyyyyyyo.....",
    ".....oyyAAAAyyyyyzzzyyyyyyo.....",
    ".....oyyAAAyyzzzzzzzyyyyyyo.....",
    ".....oyyyyyyzzzyyyzzzyyyyyyo....",
    ".....oyyyyyyzzzyyyzzzyyyyyyo....",
    ".....oyyyyyyzzzoooHHyyyyyyyo....",
    ".....oyyyyyyzzzooyHHyyyyyyyo....",
    ".....oyyyyyyzzzooHHHyyyyyyyo....",
    ".....oyyyyyyzzzooHHyyyyyyyyyo...",
    ".....oyyyyyyzzzooHHyyyyyyyyyo...",
    ".....oyyyyyyzzzoooyyyyyyyyyyo...",
    ".....oyyyyyyzzzoooooooyyyyyyo...",
    ".....oyyyyyyzzzyyyyyyyyyyyyyo...",
    ".....oyyyyyyzzzyyyyyyyyyyyyyo...",
    ".....oyAAAyyzzzyyyyyyyyyyyyyo...",
    ".....oyAAAyyzzzyyyyyyyyyyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyyyzzzyyyyyyzzzyyyyo...",
    ".....oyyyyAAAAyyyzzzyyyyzzzyyo..",
    ".....oyyyyAAAAyyyzzzyyyyzzzyyo..",
    ".....oyyyyyyyyyyyyyyyyyyyyyyo...",
    ".....oyyyyyyyyyyyyyyyyyyyyyyo...",
    ".....oGGGGGGGGGGGGGGGGGGGGGGo...",
    "......oooooooooooooooooooooo....",
]

barracks = [
    "..............oooooo..................",
    "............ooBBBBBBoo................",
    "...........oBBBBBBBBBBo...............",
    "..........oBBBBBBBBBBBBo..............",
    ".........oBBBBBBBBBBBBBBo.............",
    "........oBBBBBBBBBBBBBBBBo............",
    ".......oBBBBBBBBBBBBBBBBBBo...........",
    "......oBBBBBBBBBBBBBBBBBBBBo..........",
    ".....oBBBBBBBBBBBBBBBBBBBBBBo.........",
    "....oBBBBBBBBBBBBBBBBBBBBBBBBo........",
    "...oBBBBBBBBBBBBBBBBBBBBBBBBBBo.......",
    "..oBBBBBBBBBBBBBBBBBBBBBBBBBBBBo......",
    ".oooooooooooooooooooooooooooooooo.....",
    ".oEEEEEEEEEEEEEEEEEEEEEEEEEEEEEEo.....",
    ".oEEFFEEEEFFEEEEFFEEEEFFEEEEFFEo.....",
    ".oEEFFEEEEFFEEEEFFEEEEFFEEEEFFEo.....",
    ".oGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGo.....",
    ".oDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDo.....",
    ".oDDDDHHHHHDDDDDDDDDDDDDHHHHHDDDo.....",
    ".oDDDHDDDDHDDDDDDDDDDDDDHDDDDHDDo.....",
    ".oDDDHHHDHHHDDDDDDDDDDDDHHHDHHHDo.....",
    ".oDDDDHHHHDDDDDDDDGGGGGDDHHHHHDDo.....",
    ".oDDDDDDDDDDDDDDDDGGGGGDDDDDDDDDo.....",
    ".oDDDDDDDDDDDDDDDDGGGGGDDDDDDDDDo.....",
    ".oDDDDDDDDDDDDDDDDGGGGGDDDDDDDDDo.....",
    ".oDDDDDDDDDDUUUUDDGGGGGDDDDUUUUDDo....",
    ".oDDDDDDDDDDUUUUDDGGGGGDDDDUUUUDDo....",
    ".oDDDDDDDDDDDUUDDGGGGGGGDDDDUUDDDo....",
    ".oDDDDDDDDDDDDDDDGGGGGGGDDDDDDDDDo....",
    ".oDDDDDDDDDDDDDDDGGGGGGGDDDDDDDDDo....",
    ".oDDDDDDDDDDDDDDDDGGGGGDDDDDDDDDDo....",
    ".oDDDDDDDDDDDDDDDDDGGGDDDDDDDDDDDo....",
    ".oDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDo....",
    ".oDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDo....",
    ".oyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyyo...",
    "..oooooooooooooooooooooooooooooooo...",
]

house = [
    "...........oooooooo...........",
    ".........ooBBBBBBBBoo.........",
    "........oBBBBBBBBBBBBo........",
    ".......oBBBBBBCCBBBBBBo.......",
    "......oBBBBBBCCBBBBBBBBo......",
    ".....oBBBBBBCCBBBBBBBBBBo.....",
    "....oBBBBBBCCBBBBBBBBBBBBo....",
    "...oBBBBBBCCBBBBBBBBBBBBBBo...",
    "..oBBBBBBCCBBBBBBBBBBBBBBBBo..",
    ".oBBBBBBCCBBBBBBBBBBBBBBBBBBo.",
    "oBBBBBBCCBBBBBBBBBBBBBBBBBBBBo",
    "oooooooooooooooooooooooooooooo",
    "oEEEEEEEEEEEEEEEEEEEEEEEEEEEEo",
    "oEEEEFFEEEEEEEEFFEEEEEEFFEEEEo",
    "oEEEEFFEEEEEEEEFFEEEEEEFFEEEEo",
    "oGGGGGGGGGGGGGGGGGGGGGGGGGGGGo",
    "oDDDDDDDDDDDDDDDDDDDDDDDDDDDDo",
    "oDDDDDDDDDDDDDDGGGGGGDDDDDDDDo",
    "oDDHHHDDDDDDDDDGGGGGGDDHHHDDDo",
    "oDHHHHHDDDDDDDDGGGGGGDDHHHHHDo",
    "oDHHHHHDDDDDDDDGGGGGGDDHHHHHDo",
    "oDDHHHDDDDDDDDDGGGGGGDDDHHHDDo",
    "oDDDDDDDDDDDDDDGGGGGGDDDDDDDDo",
    "oDDDDDDDDDDDDDDGGGGGGDDDDDDDDo",
    "oDDDDDDDDDDDDDDGGGGGGDDDDDDDDo",
    "oDDDDDDDDDDDDDDDGGGGDDDDDDDDDo",
    "oDDDDDDDDDDDDDDDDDDDDDDDDDDDDo",
    "oDDDDDDDDDDDDDDDDDDDDDDDDDDDDo",
    "oyyyyyyyyyyyyyyyyyyyyyyyyyyyyo",
    ".oooooooooooooooooooooooooooo.",
]

farm = [
    "............................................",
    "...oooooo...................................",
    "..oBBBBBBo..................................",
    "..oBBBBBBo..........o.o.....................",
    "...oEEEEo............ooo....................",
    "....oEEo.............oFo....................",
    "....oEEo............oFFFo...................",
    "....oEEo...........oFFoFFo..................",
    "....oEEo..........oFFo.oFFo.................",
    "....oEEo.........oFFo...oFFo................",
    "....oEEo........oFFo.....oFFo...............",
    "....oEEo.......oFFo.......oFFo..............",
    "....oEEo......oFFo.........oFFo.............",
    "....oEEo.....oFFo...........oFFo............",
    "....oEEo....oFFo.............oFFo...........",
    "....oEEo...oooooooooooooooooooooooo.........",
    "....oEEooooIrrrrrIIrrrrrIIrrrrrIIrrro.......",
    "....oEEoooorIrrrIIrrrrrIIrrrrrIIrrrIo.......",
    "....oEEoooorrIrrIIrrrrrIIrrrrrIIrrIIo.......",
    "....oEEoooorrrrrrIIrrrrrIIrrrrrIIrrIo.......",
    "....oEEoKoooooJooooooJooooooJooooooJo.......",
    "....oEEoKoooooJooooooJooooooJooooooJo.......",
    "....oGGGoKooooJooooooJooooooJooooooJo.......",
    ".....oooKoooooJooooooJooooooJooooooJo.......",
    "........KoooooJooooooJooooooJooooooJo.......",
    "........KoooooJooooooJooooooJooooooJo.......",
    "........KoooooJooooooJooooooJooooooJo.......",
    "........oooooooooooooooooooooooooooo.......",
]

graveyard = [
    "...............ooooo..................",
    "..............oo000oo.................",
    ".............o0010000o................",
    "............o0001000000o..............",
    "...........o000000000000o.............",
    "..........ooo000000000ooo.............",
    "............o000222000o...............",
    ".............o0022200o................",
    "..............oo0220o.................",
    "................o22o..................",
    "................o22o..................",
    "...........ooooo22ooooo...............",
    "..........oQQQQQ22QQQQQQo.............",
    "..........oQPPQQQ22QPPQQQo.............",
    "..........oQPPQQQ22QPPQQQo.............",
    "..........oQQQQQQ22QQQQQQo.............",
    "..........ooQQQQQ22QQQQQoo.............",
    ".........KoooooooooooooooK............",
    "........KKKKKKKKKKKKKKKKKKK...........",
    ".......KKKPK.KKKKK.KKKPKKKKK..........",
    "......KKKKKKKKKKKKKKKKKKKKKKK.........",
    ".....KKK.KKKKKLKKKKKKK.KKKKKKK........",
    "....KKKKKKKKKLMLKKKKKKKKKKKKKKK.......",
    "...KKKK.KKKKKLMLLKKKKK.KKKKKKKKK......",
    "..KKKKKKKKKKKLMLMKKKKKKKKKKKKKKKK.....",
    "..KKKKK.KKKKKLMLLKKKKKK.KKKKKKKKK.....",
    "..KKKKKKKKKKKKMLMKKKKKKKKKKKKKKKK.....",
    "...KKKKK.KKKKKKLLKKKKKK.KKKKKKKK......",
    "....KKKKKKKKKKKKKKKKKKKKKKKKKKK.......",
    ".....KKK.KKKKKKKKKKKK.KKKKKKK.........",
    "......KKKKKKKKKKKKKKKKKKKKKKK.........",
    "........KKKKKKKKKKKKKKKKKKK...........",
    "..........K.K.K.K.K.K.K.K.............",
]

# =====================================================================
# 废墟
# =====================================================================

ruin_townhall = [
    "..................oooooo................",
    "......oooo.......oBBBCCCo........oooo....",
    ".....oBBCo......ooBBCCoo.......ooCCCoo..",
    "....oBBCCoo....oGGoooGGo......oBBCBCCo..",
    "...oyyyzzyyo...oyyzzyyyyo....oyyzzyyyo..",
    "...oyAAzyzzyoooyyAAyzyzyoo..oyyAAzyzyyo.",
    "..oGoyzyzyyzGoyGoyzyzyzyyGoyGoyzyzyyyyo.",
    "..oooyyzzyyyoooyyyzzyyyyoooyyyzyyzzyyo..",
    "...oooGoyGGooooyyoGGyoGGooooyyGGGoyooo...",
    "....oGoyyoGGooyyyoGGooyyGooyyyGGooo.....",
    "..oooooyyyoGGooyoooGGoyyGGoyyoGGyoooo...",
    ".oGGooooyyGGoyyooGGooyyGGoyyyoGGoyyoo...",
    "..ooGGGoyyyoGoyoooGGoyyoGGoyoGGoyyoooo..",
    "...oGGoooyyoyyoGGooyyoGGooyyoGGooyyo....",
    "..oooGGGoyyoGGooyyoGGooyyoGGooyyoGGooo..",
    ".oGGooooyyGGoyyooGGooyyGGoyyyoGGoyyoo...",
    ".ooGGGoyyyoGoyoooGGoyyoGGoyoGGoyyoooo...",
    "..oGGoooyyoyyoGGooyyoGGooyyoGGooyyo.....",
]

ruin_tower = [
    "........oooooo..........",
    ".......oBBCCCo..........",
    "......ooBCCBBoo.........",
    ".....oyyoGGooyyo........",
    "....oyyzyyzzyyyyo.......",
    "....oyAyyzyyzyyyo.......",
    "..oooyyyyzyyyzyooo......",
    ".oGGooyyzyyyzzyyoGGoo...",
    "..oGGoyyzzyyyyyoGGGGo...",
    "...oooyyyzyyyyyoGooo....",
    "..oooyyyyzyzyyyyo.......",
    ".oGGoyyzzyyyzyyyo.......",
    "..ooyyyyzyyyyzyyyo......",
    "...oyyzzyyyzyyyyyo......",
    "..oyyyyyzyyyyzyyyyo.....",
    "..oyzyyyyyzyyyyyzyo.....",
    "...oyzzyyyyyzyyyyo......",
    "...oyyyzyyzyyyyzyo......",
]

ruin_barracks = [
    "........oooooo......................",
    "......ooBBCCCo......................",
    ".....oBBCCCCBBoo...........oooo.....",
    "....ooBBCCBBBBoo..........oBCCo.....",
    "...oGGooGGGooooo..........oyzyo.....",
    "..oyyyooyyyzzyyo....oooo.oGoyGGo....",
    "..oyzyoyyAzyzyyo...oyyyo.ooyyyoo....",
    ".oGoyyoyyzzyzyyoo.oyyzyyoooyyyyo....",
    ".oooyyoyyzzyyyyoooyyzzyyzoyyzyyyo...",
    "..oooGoyyzyyyzyooyyyzyyyzoyyzzyyyo..",
    "....oooyyzzyyyyooyyzzyyyzyoyyzyyyo..",
    "...oooyyyzyyyzyyoyyyzyzyyyyoyyyyyo..",
    "..oGGooyyyzzyyyyoyyzzyyyyyzyyyyyo...",
    "...oooyyzyyyzyyyoyyyyzyyzyyyyzyyo...",
    "..oooyyyzzyyyzyyoyzyyyyzyyyzyyyyo...",
    "..oyzyyyyzyyyzyyyoyzzyyyyzyyyzyyo...",
    "...oyzzyyyyzyyyyooyyyzyyzyyyyzyyo...",
]

ruin_house = [
    "........oooooo........",
    "......ooBBCCoo........",
    ".....oBBCCBBoo........",
    "....ooBCCBBooooo......",
    "...oyyooGGGooyyo......",
    "..oyzyooyyzooyzyo.....",
    "..oyyyooyzzyoyzyyo....",
    ".oGoyyoyyzyyoyyzyyo...",
    ".oooyyoyyzzyoyzzyyo...",
    "..oooyoyyzyyoyyzyyyo..",
    "...oooyyyzzyoyzzyyyo..",
    "..oooyyyyzyyoyyyzyyo..",
    "..oGoyyzzyyyyzyyyyyo..",
    "..oooyyyzyyzyyyzyyyo..",
    "..oyzyyyyzzyyyyzyyyo..",
    "...oyzzyyyyyzyyyyyo...",
]

ruin_farm = [
    "........oooooo..............",
    "......ooBBCCoo..............",
    ".....oBBCCBBoo.....oo.......",
    "....ooGGGoooGo....oBBo......",
    "...oyyoooyyooGGo..oCCo......",
    "..oyzyoooyzyoGGo.oyzyo......",
    "..oyyyooyzzyoGGo.oGoyGo.....",
    ".oooyyooyyzyooGo.ooyyoo.....",
    ".oGGooyoyyzzyooGo.oyzyo.....",
    "..oooyyyyzyyyooooooyzyoo....",
    "..oooyyzzyyyyyyyooyyzyyo....",
    "...ooyyyzzyyyzyyyoyzzyyo....",
    "...oyyyyzyyzyyyzzyoyyyyo....",
    "...oyzzyyyzyyyyzyooyzyyo....",
    "....oyyzyyyzzyyyyooyzyyo....",
]

# =====================================================================
# 装饰
# =====================================================================

tree_big = [
    "............oooooo...........",
    "..........oo011111oo.........",
    ".........o01111111Z0o.......",
    "........o0111111111Z0o......",
    ".......o011111111111ZZo.....",
    "......o01111111111111ZZo....",
    ".....o0111110101111111Z0o...",
    "....o0111110Z0Z01111111Z0o..",
    "....o0111110Z0Z01111111Z0o..",
    "...o01111110Z0Z011111111Z0o.",
    "...o01111110Z0Z011111111Z0o.",
    "..o011111110Z0Z0111111111Z0o",
    "..o011111110Z0Z0111111111Z0o",
    "..o0Z1111110Z0Z0111111111Z0o",
    "..o0Z1111110Z0Z0111111111Z0o",
    "..o0ZZ111110Z0111111111ZZ0o.",
    "...o0ZZ11111001111111ZZZ0o..",
    "...o00ZZZ1110001111ZZZZ00o..",
    "....o00ZZZZ000000ZZZZZ00o...",
    ".....oo00ZZZZZZZZZZZ000o....",
    ".......oo000000000000o......",
    ".........oo0033320oo........",
    "...........o0233220.........",
    "...........o0233220.........",
    "..........o023332220........",
    "..........o023322220........",
    "..........o023322220........",
    ".........oo023322220o.......",
    "........oo00233222200o......",
    ".......o00002332222000o.....",
    "......o0000023322200000o....",
    ".....o000000233220000000o...",
    ".....ooooooo333200ooooooo...",
    "...........o333220..........",
    "..........o3332220..........",
    "..........o3322220..........",
    ".........o332222220.........",
    "........o3322222220.........",
    "........oooooooooooo........",
]

tree_small = [
    ".........oooooo........",
    ".......oo01111Zoo......",
    "......o01111111ZZo.....",
    ".....o0111111111Z0o....",
    "....o0111101101111Z0o..",
    "...o0111110Z0Z111111Z0o",
    "...o0111110Z0Z111111Z0o",
    "..o01111110Z0Z1111111Zo",
    "..o0Z111110Z0Z1111111Zo",
    "..o0ZZ11111001111111Zo.",
    "...o0ZZ111110111111ZZo.",
    "....o00ZZZ0000011ZZ0o..",
    ".....oo00ZZZZZZZ000o...",
    ".......oo0333200oo.....",
    ".........o233220.......",
    ".........o233220.......",
    "........o23332220......",
    "........o23322220......",
    ".......o023332220o.....",
    "......o00233222200o....",
    "......oooo3332200oo....",
    ".........o233220.......",
    "........o2332220.......",
    "........o2322220.......",
    ".......o23322220.......",
    ".......oooooooooo......",
]

bush = [
    "....oooooo....",
    "..oo01111Zoo..",
    ".o011111111Zo.",
    "o011110110111Zo",
    "o011110Z0Z111Zo",
    "o011110Z0Z111Zo",
    "o011111000111Zo",
    ".o0111111111Zo",
    "..oo0ZZZZZ0oo.",
    "....oooooo....",
]

rock = [
    "....oooooo....",
    "..ooyyAAyyo...",
    ".oyyAAAAyyzo..",
    "oyAAyyyyyzzzo.",
    "oyAyyyyyzzzzyo",
    "oyyyyyzzzzyyyo",
    ".oyyzzzzyyyyo.",
    "..oozzyyyyyo..",
    "....oooyyoo...",
    "......ooo.....",
]

stump = [
    "..oooooooo..",
    ".oEEEEEEEEo.",
    "oEFFEEFFEFFo",
    "oFFGGFFGGFFo",
    "oGGGFFGGGGGo",
    ".oGGGGGGGGo.",
    "..oGGGGGGo..",
    "..oFGGGGFo..",
    "..oGGGGGGo..",
    "..oGGGGGGo..",
    ".ooGGGGGGoo.",
    "oooooooooooo",
]

bones = [
    "..ooo...ooo...",
    ".oPPPo.oPPPo..",
    ".oPQPo.oQPPo..",
    "..oPPooooPPo..",
    "...oPPQPPPo...",
    "..oPPoQoPPo...",
    ".oPPo..oPPo...",
    ".oQPo..oQPo...",
    "..oo....oo....",
]

# 箭、酸液、旗、金币
arrow = [
    "..oo........",
    "oWWoooooooUo",
    "oWggggggggUo",
    ".oWWooooooo.",
    "...oo.......",
]

acid_a = [
    "..oooo..",
    ".oLMLLo.",
    "oLMLMLLo",
    "oLLMLMNo",
    "oMLMLMNo",
    "oNMLMNN o",
    ".oNMNN o",
    "..oooo..",
]
acid_b = [
    "..oooo..",
    ".oLMLLo.",
    "oLMLLMLo",
    "oLLMLLNo",
    "oMLMLLNo",
    "oNMLMNN o",
    ".oNMNN..",
    "..oooo..",
]

flag = [
    "......oooo......",
    "......oBBBBo....",
    "......oBWWBBo...",
    "......oBWWBBBo..",
    "......oBBBBBBo..",
    "......oBBBBBo...",
    "......oBBBo.....",
    "......oBo.......",
    "......oBo.......",
    "......oGo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oEo.......",
    "......oGGGo.....",
    ".....ooGGGoo....",
    "....oooooooo....",
]

coin = [
    "....oooo....",
    "..ooXXXrro..",
    ".oXXrrrrrro.",
    "oXrrrWrrrsso",
    "oXrrWrrrrsso",
    "oXrrWrrrrsso",
    "oXrrrWrrsrso",
    "oXrrrrrssrso",
    "oXrrrsrrrsso",
    ".oXrrrrsrro.",
    "..oXrrsrro..",
    "....oooo....",
]

# 血渍
blood_red = [
    "...oo.......",
    "..oOloo.....",
    ".oOllOo..oo.",
    "oOllllOooOlo",
    "oOlllOoOlllo",
    ".oOllOoOllo.",
    "..ooOo.oOo..",
    "....o...o...",
]
blood_green = [
    "...oo.......",
    "..oNao.....",
    ".oaNaa..oo.",
    "oaNaaaaooNo",
    "oaannaoaNNa",
    ".oaNnaoaNno",
    "..ooao.oNo.",
    "....o...o...",
]

# 粒子：烟尘、火星、像素点（特效不是生物/建筑）
smoke = [
    "..oooo....",
    ".oPPPPoo..",
    "oPPQQPQo..",
    "oPQQQQPo..",
    "oPPQQQPo..",
    ".oPPPPo...",
    "..oooo....",
]
spark = [
    "...o...",
    "..oXo..",
    ".oXWXo.",
    "oXWWWXo",
    ".oXWXo.",
    "..oXo..",
    "...o...",
]

# =====================================================================
# 地形瓦片（16x16）
# =====================================================================

def tile_art(seed, base, dark, light, accents=()):
    """生成带像素噪点的 16x16 瓦片；不使用纯色块。"""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.10:
                img.putpixel((x, y), dark)
            elif r < 0.19:
                img.putpixel((x, y), light)
    # 小草簇
    for _ in range(2):
        x = rng.randrange(1, 13)
        y = rng.randrange(2, 14)
        img.putpixel((x, y), dark)
        img.putpixel((x + 1, y - 1), dark)
        img.putpixel((x + 2, y), dark)
    for ch, col, cnt in accents:
        for _ in range(cnt):
            x = rng.randrange(1, 15)
            y = rng.randrange(1, 15)
            img.putpixel((x, y), col)
            img.putpixel((x, y + 1), (40, 90, 40, 255))
    return img


def tile_dirt_art(seed, base, dark, light, pebble):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.13:
                img.putpixel((x, y), dark)
            elif r < 0.23:
                img.putpixel((x, y), light)
    for _ in range(3):
        x = rng.randrange(1, 14)
        y = rng.randrange(1, 14)
        img.putpixel((x, y), pebble)
        img.putpixel((x + 1, y), pebble)
        img.putpixel((x, y + 1), dark)
    return img


def tile_stone_art(seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (122, 126, 118, 255))
    # 石砖错缝
    mortar = (86, 90, 86, 255)
    light = (148, 152, 142, 255)
    dark = (104, 108, 102, 255)
    for y in range(16):
        row = y // 8
        off = 0 if ((y // 4) % 2 == 0) else 8
        for x in range(16):
            if y % 4 == 0 or (x + off) % 8 == 0:
                img.putpixel((x, y), mortar)
            else:
                r = rng.random()
                if r < 0.15:
                    img.putpixel((x, y), dark)
                elif r < 0.28:
                    img.putpixel((x, y), light)
    return img


def tile_grave_art(seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (52, 46, 40, 255))
    dark = (38, 34, 30, 255)
    light = (72, 64, 54, 255)
    bone = (168, 160, 140, 255)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.16:
                img.putpixel((x, y), dark)
            elif r < 0.24:
                img.putpixel((x, y), light)
    for _ in range(2):
        x = rng.randrange(1, 13)
        y = rng.randrange(1, 14)
        img.putpixel((x, y), bone)
        img.putpixel((x + 2, y), bone)
        img.putpixel((x + 1, y + 1), bone)
    x = rng.randrange(1, 12)
    y = rng.randrange(1, 12)
    for d in range(4):
        img.putpixel((x + d, y + (d % 2)), light)
    return img



# =====================================================================
# 细节版草地 / 河水 / 河岸（16x16，带草叶、花、水波）
# =====================================================================

GRASS_BASE = (91, 148, 64, 255)
GRASS_MID = (79, 132, 55, 255)
GRASS_DARK = (62, 110, 47, 255)
GRASS_DEEP = (52, 94, 41, 255)
GRASS_LIGHT = (111, 168, 72, 255)
GRASS_HI = (140, 196, 92, 255)
DIRT_LIGHT = (154, 122, 82, 255)


def _draw_blade(img, rng, x, y, dark=False, tall=False):
    """画一簇草叶（2~3 片，带根部阴影）。"""
    h = rng.randint(2, 4) if tall else rng.randint(1, 3)
    base = GRASS_DARK if dark else GRASS_MID
    tip = GRASS_LIGHT if dark else GRASS_HI
    for i in range(h):
        yy = y - i
        if 0 <= yy < 16 and 0 <= x < 16:
            img.putpixel((x, yy), base if i < h - 1 else tip)
    if rng.random() < 0.7:
        xx = (x + 1) % 16 if rng.random() < 0.5 else x
        if 0 <= xx < 16 and 0 <= y - 1 < 16:
            img.putpixel((xx, y - 1), base)
    # 根部一小块深色
    if 0 <= y + 1 < 16 and 0 <= x < 16:
        img.putpixel((x, y + 1), GRASS_DEEP)


def tile_grass_new(seed, variant):
    """清爽的草坪瓦片：大片底色 + 成簇草叶 + 偶尔小花，不再满屏噪点。"""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), GRASS_BASE)
    # 1) 一块柔和的深/浅色草皮（低频，不逐像素乱点）
    for _ in range(2):
        cx = rng.randrange(2, 13); cy = rng.randrange(3, 13)
        col = (84, 138, 59, 255) if rng.random() < 0.6 else (98, 156, 68, 255)
        w = rng.randint(3, 5); h = rng.randint(2, 3)
        for dx in range(w):
            for dy in range(h):
                if dx in (0, w - 1) and dy in (0, h - 1):
                    continue
                img.putpixel(((cx + dx) % 16, (cy + dy) % 16), col)
    # 2) 少量逐像素抖动
    for _ in range(5):
        x = rng.randrange(16); y = rng.randrange(16)
        if img.getpixel((x, y)) == GRASS_BASE:
            img.putpixel((x, y), (84, 138, 59, 255) if rng.random() < 0.5 else (98, 156, 68, 255))
    # 3) 草叶簇：每块 2~4 簇，每簇 2~4 片叶
    clusters = 2 + (variant % 3)
    for _ in range(clusters):
        x = rng.randrange(2, 14); y = rng.randrange(4, 15)
        # 根部阴影
        img.putpixel((x, min(15, y + 1)), (72, 124, 52, 255))
        img.putpixel(((x + 1) % 16, min(15, y + 1)), (72, 124, 52, 255))
        # 直立叶片
        h = rng.randint(2, 4)
        for i in range(h):
            yy = y - i
            if 0 <= yy < 16:
                img.putpixel((x, yy), (80, 134, 56, 255) if i < h - 1 else (132, 184, 88, 255))
        # 斜出的第二片叶
        if rng.random() < 0.75:
            img.putpixel(((x + 1) % 16, y), (62, 110, 46, 255))
            img.putpixel(((x + 2) % 16, y - 1), (80, 134, 56, 255))
            img.putpixel(((x + 2) % 16, y - 2), (112, 166, 76, 255))
    # 4) 花卉点缀（只在部分瓦片）
    if variant == 1:
        x = rng.randrange(2, 14); y = rng.randrange(3, 13)
        img.putpixel((x, y), (240, 236, 220, 255)); img.putpixel((x + 1, y), (222, 218, 202, 255))
        img.putpixel((x, y + 1), (232, 208, 94, 255)); img.putpixel((x, y + 2), (72, 124, 52, 255))
    elif variant == 2:
        x = rng.randrange(2, 14); y = rng.randrange(3, 13)
        img.putpixel((x, y), (232, 208, 94, 255)); img.putpixel((x + 1, y), (240, 226, 132, 255))
        img.putpixel((x, y + 1), (72, 124, 52, 255))
    elif variant == 3:
        x = rng.randrange(2, 13); y = rng.randrange(3, 13)
        img.putpixel((x, y), (204, 108, 122, 255)); img.putpixel((x + 1, y), (226, 150, 162, 255))
        img.putpixel((x, y + 1), (72, 124, 52, 255))
    elif variant == 4:
        # 小石子 + 一朵黄花
        x = rng.randrange(2, 12); y = rng.randrange(4, 13)
        img.putpixel((x, y), (176, 170, 152, 255)); img.putpixel((x + 1, y), (140, 134, 120, 255))
        img.putpixel((x, y + 1), (96, 92, 82, 255))
    return img


def tile_water_art(seed, frame):
    rng = random.Random(seed)
    base = (46, 111, 138, 255)
    dark = (37, 90, 115, 255)
    mid = (59, 134, 163, 255)
    hi = (127, 201, 221, 255)
    foam = (201, 237, 242, 255)
    img = Image.new("RGBA", (16, 16), base)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.22:
                img.putpixel((x, y), dark)
            elif r < 0.34:
                img.putpixel((x, y), mid)
    # 横向水波亮纹（两种帧错开位置）
    streaks = [
        (0, 3, 5), (8, 3, 4), (13, 5, 6),
        (2, 8, 4), (10, 8, 5), (5, 12, 6),
    ]
    for (sx, sy, ln) in streaks:
        if frame == 1:
            sx = (sx + 3) % 16
            sy = (sy + 1) % 16
        for i in range(ln):
            x = (sx + i) % 16
            if i == 0 or i == ln - 1:
                img.putpixel((x, sy), hi)
            elif i == ln // 2:
                img.putpixel((x, sy), foam)
            else:
                img.putpixel((x, sy), hi if (i + frame) % 2 == 0 else mid)
    # 小水花
    for _ in range(2):
        x = rng.randrange(16); y = rng.randrange(16)
        img.putpixel((x, y), foam)
        img.putpixel(((x + 1) % 16, y), hi)
    return img


def tile_bank_art(seed, frame):
    """河岸镶边（8x16 竖条）：左侧湿沙鹅卵石，右侧草皮与芦苇，贴在河边。"""
    rng = random.Random(seed)
    w, h = 8, 16
    soil = (104, 88, 62, 255)
    soil_d = (80, 68, 48, 255)
    sand = (148, 132, 98, 255)
    sand_l = (176, 160, 122, 255)
    pebble = (132, 130, 122, 255)
    pebble_d = (100, 98, 92, 255)
    grass = (91, 148, 64, 255)
    grass_d = (62, 110, 47, 255)
    reed = (132, 176, 86, 255)
    img = Image.new("RGBA", (w, h), soil)
    for y in range(h):
        for x in range(w):
            r = rng.random()
            # 右侧过渡到草地
            if x >= 5:
                img.putpixel((x, y), grass if r < 0.6 else grass_d)
            elif x <= 1:
                img.putpixel((x, y), sand_l if r < 0.5 else sand)
            else:
                img.putpixel((x, y), sand if r < 0.4 else (soil if r < 0.8 else soil_d))
    # 鹅卵石
    for _ in range(2):
        x = rng.randrange(1, 4); y = rng.randrange(2, 14)
        img.putpixel((x, y), pebble)
        img.putpixel((x + 1, y), pebble_d)
        if y + 1 < h:
            img.putpixel((x, y + 1), pebble_d)
    # 草叶/芦苇（向右上方伸出）
    for _ in range(2 if frame == 0 else 3):
        x = rng.randrange(4, 7); y = rng.randrange(5, 15)
        hh = rng.randint(2, 4)
        for i in range(hh):
            if 0 <= y - i < h and 0 <= x + (1 if i > 1 else 0) < w:
                img.putpixel((x + (1 if i > 1 else 0), y - i), reed if i < hh - 1 else grass_d)
    return img




def recolor_file(src, dst, mapping):
    """把已保存精灵里的若干颜色替换后另存（做服饰/肤色多样性变体）。"""
    img = Image.open(os.path.join(OUT, src + ".png")).convert("RGBA")
    px = img.load()
    m = {}
    for k, v in mapping.items():
        m[tuple(k)] = tuple(v)
    for y in range(img.height):
        for x in range(img.width):
            c = px[x, y]
            if c[:3] in m:
                r, g, b = m[c[:3]]
                px[x, y] = (r, g, b, 255)
    save(dst, img)
    return img



# =====================================================================
# v0.2 大世界素材：地形瓦片、动物、牧场/猎人小屋/码头/帆船、食物图标、猎人
# =====================================================================

def _noise_tile(seed, base, dark, light, motif, n_wave=3, wave_col=None):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.14: img.putpixel((x, y), dark)
            elif r < 0.25: img.putpixel((x, y), light)
    if motif == "water":
        wc = wave_col or light
        for _ in range(n_wave):
            x = rng.randrange(0, 12); y = rng.randrange(1, 15)
            ln = rng.randint(3, 6)
            for i in range(ln):
                if 0 <= x + i < 16:
                    img.putpixel((x + i, y + (1 if 0 < i < ln - 1 and ln > 4 else 0)), wc)
    elif motif == "sand":
        for _ in range(4):
            x = rng.randrange(1, 14); y = rng.randrange(2, 14)
            img.putpixel((x, y), (162, 140, 96, 255))
            img.putpixel((x + 1, y), (232, 214, 166, 255))
        if rng.random() < 0.5:
            x = rng.randrange(2, 12); y = rng.randrange(2, 12)
            img.putpixel((x, y), (150, 146, 136, 255)); img.putpixel((x, y + 1), (108, 104, 96, 255))
    elif motif == "forest":
        for _ in range(3):
            x = rng.randrange(1, 13); y = rng.randrange(2, 14)
            # 小树/灌木或落叶
            img.putpixel((x, y), (74, 118, 52, 255)); img.putpixel((x + 1, y), (56, 98, 42, 255))
            img.putpixel((x, y - 1), (98, 144, 68, 255)); img.putpixel((x + 1, y - 1), (74, 118, 52, 255))
            img.putpixel((x, y + 1), (64, 46, 32, 255))
        if rng.random() < 0.5:
            img.putpixel((rng.randrange(2, 14), rng.randrange(2, 14)), (170, 132, 60, 255))
    elif motif == "rock":
        for _ in range(3):
            x = rng.randrange(1, 12); y = rng.randrange(2, 13)
            ln = rng.randint(3, 6)
            for i in range(ln):
                if 0 <= x + i < 16 and 0 <= y + (i % 2) < 16:
                    img.putpixel((x + i, y + (i % 2)), dark)
            img.putpixel((x + 1, y - 1), light); img.putpixel((x + 2, y - 1), light)
    return img


def make_rock_tile(seed):
    """透明底的崎岖山体瓦片：不规则山脊 + 前坡/亮脊/背光/裂缝/苔藓，
    叠在草地/林地上形成连绵群山，不再是方格灰墙。"""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base = (104, 110, 116, 255)
    light = (146, 152, 154, 255)
    hi = (198, 204, 198, 255)
    snow = (224, 230, 226, 255)
    mid = (80, 86, 92, 255)
    dark = (46, 50, 56, 255)
    deep = (28, 32, 38, 255)
    moss = (66, 96, 52, 255)
    # 2~3 个高耸、不等高的山峰叠加出不规则山脊（避免变成一条平顶横带）
    peaks = []
    for _ in range(rng.randint(2, 3)):
        peaks.append((rng.uniform(-1, 16), rng.uniform(10, 16), rng.uniform(3.5, 7)))
    tops = []
    for x in range(16):
        env = 0.0
        for cx, h, w in peaks:
            env = max(env, h * max(0.0, 1.0 - abs(x - cx) / w))
        env += rng.uniform(-1.0, 1.0)
        y_top = max(0, min(9, int(round(16 - env))))
        tops.append(y_top)
    # 每列山脊上方的透明区域保持透明，底部连成整片山体
    for x in range(16):
        y_top = tops[x]
        for y in range(y_top, 16):
            dy = y - y_top
            col = base
            if dy == 0:
                col = snow if (x + seed) % 5 != 0 else hi
            elif dy == 1:
                col = hi
            elif dy == 2:
                col = light
            else:
                # 竖向岩理与左亮右暗的坡面
                if (x + seed) % 4 == 0:
                    col = light
                elif (x + seed) % 4 == 3:
                    col = mid
                if x >= 11:
                    col = mid
                if x >= 14:
                    col = dark
                if y >= 12:
                    col = mid if y < 15 else dark
                if y >= 13 and x >= 8:
                    col = dark
                # 裂缝
                if rng.random() < 0.08 and dy > 1:
                    col = dark
                if (x * 3 + y * 5 + seed) % 17 == 0:
                    col = deep
            img.putpixel((x, y), col)
        if y_top < 8 and rng.random() < 0.22:
            img.putpixel((x, y_top), moss)
    return img


# ==================== v0.9 高清素材：48px 地形 / 预渲染大山 / 天气特效 / 开始界面 ====================

def _wrap_dot(d, S, x, y, r, fill):
    for dx in (-S, 0, S):
        for dy in (-S, 0, S):
            d.ellipse([x + dx - r, y + dy - r, x + dx + r, y + dy + r], fill=fill)


def _wrap_line(d, S, x0, y0, x1, y1, fill, width=1):
    for dx in (-S, 0, S):
        for dy in (-S, 0, S):
            d.line([(x0 + dx, y0 + dy), (x1 + dx, y1 + dy)], fill=fill, width=width)


def make_hd_tile(kind, seed, S=48):
    """48x48 高清地形瓦片（离线生成 PNG，运行时只贴图，不再每帧画细节）。"""
    rng = random.Random(seed)
    pal = {
        "grass": ((74, 120, 54, 255), (58, 100, 42, 255), (96, 146, 68, 255)),
        "forest": ((49, 92, 42, 255), (34, 70, 32, 255), (78, 126, 54, 255)),
        "beach": ((205, 184, 130, 255), (176, 152, 102, 255), (232, 214, 164, 255)),
        "dirt": ((138, 108, 73, 255), (110, 84, 56, 255), (164, 132, 92, 255)),
        "grave": ((96, 104, 88, 255), (70, 78, 66, 255), (126, 132, 108, 255)),
        "rock": ((72, 86, 76, 255), (50, 62, 58, 255), (96, 110, 98, 255)),
        "deep": ((22, 52, 82, 255), (16, 40, 68, 255), (34, 70, 102, 255)),
        "ocean": ((40, 92, 128, 255), (28, 72, 106, 255), (60, 116, 150, 255)),
        "shallow": ((70, 156, 172, 255), (52, 130, 148, 255), (104, 192, 204, 255)),
        "river": ((74, 162, 186, 255), (54, 130, 154, 255), (116, 198, 212, 255)),
    }
    if kind == "bridge":
        img = Image.new("RGBA", (S, S), (104, 72, 42, 255))
        d = ImageDraw.Draw(img, "RGBA")
        for y in range(0, S, 8):
            d.rectangle([0, y, S, y + 7], fill=(146, 104, 62, 255))
            d.line([(0, y + 7), (S, y + 7)], fill=(70, 46, 28, 255), width=1)
            d.line([(0, y + 1), (S, y + 1)], fill=(172, 130, 82, 255), width=1)
            for x in range(4, S, 12):
                d.point((x, y + 4), fill=(54, 36, 24, 255))
        for x in (0, S - 2):
            d.rectangle([x, 0, x + 1, S], fill=(72, 48, 30, 255))
        return img.convert("RGB").convert("RGBA")
    base, dark, light = pal.get(kind, pal["grass"])
    img = Image.new("RGBA", (S, S), base)
    px = img.load()
    for y in range(S):
        for x in range(S):
            n = rng.random()
            if n < 0.16:
                px[x, y] = dark
            elif n > 0.88:
                px[x, y] = light
    d = ImageDraw.Draw(img, "RGBA")
    if kind == "grass":
        for _ in range(90):
            x, y = rng.randrange(S), rng.randrange(S)
            col = dark if rng.random() < 0.5 else light
            _wrap_line(d, S, x, y, x + rng.randint(-1, 1), y - rng.randint(2, 4), col)
        for _ in range(7):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), 1,
                      rng.choice([(236, 226, 142, 255), (226, 204, 220, 255), (240, 238, 214, 255)]))
        for _ in range(4):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), rng.randint(2, 4), (64, 108, 48, 200))
    elif kind == "forest":
        # 林下地面：深绿草地 + 草叶，少量落叶，不再满屏叶片图案
        for _ in range(120):
            x, y = rng.randrange(S), rng.randrange(S)
            col = rng.choice([(38, 74, 34, 255), (50, 88, 40, 255), (68, 106, 48, 255)])
            _wrap_line(d, S, x, y, x + rng.randint(-1, 1), y - rng.randint(2, 5), col)
        for _ in range(10):
            cx, cy = rng.randrange(S), rng.randrange(S)
            _wrap_dot(d, S, cx, cy, rng.randint(2, 4), (46, 82, 38, 170))
        for _ in range(8):
            x, y = rng.randrange(S), rng.randrange(S)
            col = rng.choice([(84, 112, 52, 255), (104, 90, 50, 255), (72, 100, 46, 255)])
            _wrap_line(d, S, x, y, x + rng.randint(1, 3), y + rng.randint(0, 2), col)
    elif kind in ("beach",):
        for _ in range(26):
            _wrap_line(d, S, rng.randrange(S), rng.randrange(S), rng.randrange(S), rng.randrange(S), (188, 166, 116, 120))
        for _ in range(18):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), rng.randint(1, 2),
                      rng.choice([(160, 140, 104, 255), (238, 222, 180, 255), (120, 104, 82, 255)]))
    elif kind == "dirt":
        for _ in range(30):
            x, y = rng.randrange(S), rng.randrange(S)
            _wrap_dot(d, S, x, y, rng.randint(1, 3), rng.choice([(176, 146, 104, 255), (104, 78, 52, 255), (120, 96, 66, 255)]))
        for _ in range(8):
            _wrap_line(d, S, rng.randrange(S), rng.randrange(S), rng.randrange(S), rng.randrange(S), (120, 92, 60, 90))
    elif kind == "grave":
        for _ in range(26):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), rng.randint(1, 3), rng.choice([(62, 70, 58, 255), (140, 146, 120, 255), (80, 88, 74, 255)]))
        for _ in range(6):
            x, y = rng.randrange(S), rng.randrange(S)
            _wrap_line(d, S, x, y, x + rng.randint(-6, 6), y + rng.randint(-6, 6), (68, 76, 64, 150))
    elif kind == "rock":
        for y0 in range(0, S, 6):
            yy = y0 + rng.randint(-1, 1)
            _wrap_line(d, S, 0, yy, S, yy + rng.randint(-2, 2), (54, 66, 70, 150))
        for _ in range(40):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), rng.randint(1, 3),
                      rng.choice([(150, 162, 158, 200), (70, 84, 88, 200), (112, 124, 122, 200)]))
        for _ in range(10):
            x, y = rng.randrange(S), rng.randrange(S)
            _wrap_line(d, S, x, y, x + rng.randint(-8, 8), y + rng.randint(4, 12), (42, 52, 56, 190))
        for _ in range(6):
            _wrap_dot(d, S, rng.randrange(S), rng.randrange(S), rng.randint(2, 4), (74, 104, 58, 170))
    else:  # 水面
        for y in range(S):
            band = math.sin((y + seed * 3) * 0.35)
            col = base if band > -0.2 else dark
            for x in range(S):
                if rng.random() < 0.12:
                    col2 = light if rng.random() < 0.55 else dark
                else:
                    col2 = col
                px[x, y] = col2
        for _ in range(18):
            y = rng.randrange(S)
            x = rng.randrange(S)
            ln = rng.randint(4, 14)
            _wrap_line(d, S, x, y, x + ln, y + rng.randint(-1, 1), (160, 214, 224, 120))
        for _ in range(5):
            _wrap_line(d, S, rng.randrange(S), rng.randrange(S), rng.randrange(S), rng.randrange(S), (226, 246, 250, 90))
    return img.convert("RGB").convert("RGBA")


def _mount_peak(d, cx, base_y, height, half_w, seed, lit, shadow, back, snow, snow_sh, snow_amt=0.24, trees=False, bounds_w=None):
    rng = random.Random(seed)
    if bounds_w is not None:
        half_w = min(half_w, cx, bounds_w - cx)
    top = base_y - height
    # 主峰轮廓左右锯齿
    left = []
    right = []
    for i in range(1, 4):
        t = i / 4.0
        lx = cx - half_w * t
        ly = base_y - height * t + rng.uniform(-height * 0.05, height * 0.05)
        rx = cx + half_w * t
        ry = base_y - height * t + rng.uniform(-height * 0.05, height * 0.05)
        left.append((lx, ly))
        right.append((rx, ry))
    left.insert(0, (cx - half_w, base_y))
    right.insert(0, (cx + half_w, base_y))
    ridge = (cx + rng.uniform(-half_w * 0.10, half_w * 0.10), base_y)
    # 亮面（左）
    d.polygon([(cx, top)] + left + [ridge], fill=lit)
    # 暗面（右）
    d.polygon([(cx, top)] + right + [ridge], fill=shadow)
    # 山脊亮线
    d.polygon([(cx, top), (ridge[0] + 2, base_y), (ridge[0] - 3, base_y), (cx - 2, top + height * 0.35)], fill=(172, 182, 176, 255))
    # 雪顶
    if snow_amt > 0:
        sy0 = top + height * snow_amt
        pts = [(cx, top)]
        pts.append((cx - half_w * 0.42, top + height * snow_amt * 1.05))
        for k in range(1, 5):
            t = k / 5.0
            pts.append((cx - half_w * 0.42 + half_w * 0.84 * t,
                        sy0 + (4 if k % 2 else -4) + rng.uniform(-2, 2)))
        pts.append((cx + half_w * 0.42, top + height * snow_amt * 1.05))
        d.polygon(pts, fill=snow)
        # 雪面右暗
        d.polygon([(cx, top), (cx + half_w * 0.42, top + height * snow_amt * 1.05),
                   (cx + half_w * 0.14, sy0 + 2), (cx + 2, sy0 - 2)], fill=snow_sh)
    # 岩层线 + 裂缝
    for k in range(1, 4):
        t = 0.30 + k * 0.16
        yy = top + height * t
        x0 = cx + half_w * 0.10
        x1 = cx + half_w * (0.55 + 0.10 * k)
        d.line([(x0, yy), (x1, yy + rng.randint(-3, 4))], fill=(52, 66, 72, 255), width=2)
    for _ in range(3):
        x = cx + rng.uniform(-half_w * 0.5, half_w * 0.5)
        y = top + height * rng.uniform(0.35, 0.8)
        d.line([(x, y), (x + rng.randint(-8, 8), y + rng.randint(10, 24))], fill=(40, 52, 58, 255), width=2)
    if trees:
        for _ in range(6):
            tx = cx + rng.uniform(-half_w * 0.75, half_w * 0.75)
            th = rng.uniform(10, 22)
            d.polygon([(tx, base_y - th), (tx + th * 0.36, base_y), (tx - th * 0.36, base_y)], fill=(26, 48, 36, 255))
            d.polygon([(tx, base_y - th * 0.62), (tx + th * 0.28, base_y), (tx - th * 0.28, base_y)], fill=(38, 66, 48, 255))


def _mixc(c1, c2, t):
    return (int(c1[0] + (c2[0] - c1[0]) * t),
            int(c1[1] + (c2[1] - c1[1]) * t),
            int(c1[2] + (c2[2] - c1[2]) * t), 255)


def _mountain_layer(seed, W, H, peaks, palette, snowline=0.55, trees=True, back=False):
    """用高度场逐像素生成一整座山脉：连续山脊、圆润山峰、坡面明暗、雪线、岩层与松林。"""
    rng = random.Random(seed)
    # 高度场
    tops = []
    for x in range(W):
        t = x / float(max(1, W - 1))
        edge = math.sin(math.pi * t) ** 0.45
        h = 0.0
        for cx, ph, pw in peaks:
            d = abs(x - cx) / pw
            if d < 1.0:
                # 尖锐山峰（不是圆顶沙丘），峰尖略收
                h = max(h, ph * ((1.0 - d) ** 0.95))
        h *= edge
        h += (rng.random() - 0.5) * H * 0.035
        h += math.sin(x * 0.8 + seed * 1.7) * H * 0.012
        tops.append(H - max(0.0, h))
    # 轻微平滑
    for _ in range(1):
        sm = []
        for x in range(W):
            sm.append((tops[max(0, x - 1)] + tops[x] * 2 + tops[min(W - 1, x + 1)]) / 4.0)
        tops = sm
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    rock_dark = palette["dark"]; rock_mid = palette["mid"]; rock_lit = palette["lit"]
    snow_lit = palette["snow_lit"]; snow_sh = palette["snow_sh"]
    for x in range(W):
        top = int(round(tops[x]))
        if top >= H:
            continue
        slope = (tops[max(0, x - 5)] - tops[min(W - 1, x + 5)]) / 10.0
        lit = max(0.0, min(1.0, 0.5 + slope * 0.13))
        if back:
            lit = lit * 0.55 + 0.15
        height = H - top
        snow_noise = 0.5 + 0.5 * math.sin(x * 0.27 + seed * 2.3)
        snow_depth = height * (0.11 + 0.15 * snow_noise)
        for y in range(top, H):
            d = (y - top) / float(max(1, height))
            # 雪线：只在较高的山头且顶部区域
            if back:
                snow = 0.0
            else:
                snow = 1.0 if (height > H * snowline and (y - top) < snow_depth) else 0.0
            n = (rng.random() - 0.5) * 0.10
            if snow > 0.0:
                col = _mixc(snow_sh, snow_lit, lit)
                col = _mixc(col, rock_dark, 0.08 * d)
            else:
                base = _mixc(rock_dark, rock_mid, lit)
                base = _mixc(base, rock_lit, lit * lit * 0.60)
                # 低对比岩石斑块与碎石（随机、无规则网格）
                if rng.random() < 0.045:
                    base = _mixc(base, rock_dark, 0.28)
                elif rng.random() < 0.035:
                    base = _mixc(base, rock_lit, 0.18)
                col = _mixc(_mixc(base, rock_dark, 0.22 * d), base,
                            max(0.0, min(1.0, 0.90 + n)))
                if lit > 0.62 and rng.random() < 0.05:
                    col = _mixc(col, rock_lit, 0.30)
            px[x, y] = col
        # 山脊高光/阴影线
        if not back:
            line_col = _mixc(rock_lit, (220, 228, 222, 255), 0.30)
            for y in range(top, min(H, top + max(2, int(height * 0.10)))):
                if rng.random() < 0.75:
                    px[x, y] = line_col
    if trees:
        # 山脚松林带（像素小三角）
        tree_n = max(10, W // 12)
        for _ in range(tree_n):
            tx = rng.randrange(2, W - 2)
            th = rng.randint(max(6, H // 16), max(10, H // 7))
            ty = H - 1
            for yy in range(ty - th, ty):
                half = max(1, int((yy - (ty - th)) * 0.35))
                for xx in range(max(0, tx - half), min(W, tx + half + 1)):
                    px[xx, yy] = (24, 44, 34, 255) if (yy + xx) % 5 else (34, 58, 42, 255)
        # 山脚暗部
        for x in range(W):
            top = int(round(tops[x]))
            for y in range(max(top, H - 3), H):
                px[x, y] = (20, 34, 28, 255)
    return img


def make_mountain_massif(seed, W=192, H=160):
    """预渲染的一整座大山（高度场逐像素）：前后两层、连续山脊、雪线、岩层、松林。"""
    rng = random.Random(seed)
    front = {"dark": (52, 68, 76, 255), "mid": (88, 104, 106, 255),
             "lit": (142, 156, 150, 255), "snow_lit": (224, 232, 228, 255),
             "snow_sh": (172, 190, 196, 255)}
    back_pal = {"dark": (36, 52, 62, 255), "mid": (54, 72, 82, 255),
                "lit": (84, 104, 112, 255), "snow_lit": (190, 204, 206, 255),
                "snow_sh": (146, 166, 176, 255)}
    # 后排山脊
    back_peaks = []
    for i in range(rng.randint(2, 3)):
        back_peaks.append((W * rng.uniform(0.18, 0.82), H * rng.uniform(0.55, 0.80), W * rng.uniform(0.20, 0.34)))
    back = _mountain_layer(seed * 7 + 1, W, H, back_peaks, back_pal, snowline=0.62, trees=False, back=True)
    # 前排主山脉：1~2 个宽厚主峰 + 肩峰，形成一整座大山
    front_peaks = []
    # 主峰与 2~3 座次峰/肩峰组成一条连绵山脊
    front_peaks.append((W * rng.uniform(0.40, 0.60), H * rng.uniform(0.86, 0.98), W * rng.uniform(0.30, 0.42)))
    for i in range(rng.randint(2, 3)):
        cx = W * (0.18 + i * 0.28) + rng.uniform(-W * 0.06, W * 0.06)
        front_peaks.append((cx, H * rng.uniform(0.58, 0.86), W * rng.uniform(0.20, 0.34)))
    fr = _mountain_layer(seed * 31 + 3, W, H, front_peaks, front, snowline=0.58, trees=True)
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    img.alpha_composite(back)
    img.alpha_composite(fr)
    return img


def make_mountain_ridge(seed, W=96, H=80):
    rng = random.Random(seed)
    pal = {"dark": (58, 74, 80, 255), "mid": (96, 112, 112, 255),
           "lit": (148, 162, 156, 255), "snow_lit": (224, 232, 228, 255),
           "snow_sh": (176, 192, 198, 255)}
    peaks = [(W * 0.5, H * rng.uniform(0.74, 0.92), W * rng.uniform(0.44, 0.58))]
    if rng.random() < 0.5:
        peaks.append((W * rng.uniform(0.25, 0.75), H * rng.uniform(0.45, 0.65), W * rng.uniform(0.26, 0.40)))
    return _mountain_layer(seed, W, H, peaks, pal, snowline=0.62, trees=True)


def _tileable_weather(size, kind, seed):
    rng = random.Random(seed)
    S = size
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    if kind == "rain":
        for _ in range(150):
            x = rng.randrange(S); y = rng.randrange(S)
            ln = rng.randint(10, 26); a = rng.randint(55, 145)
            _wrap_line(d, S, x, y, x - ln * 0.28, y + ln, (188, 214, 232, a), rng.choice([1, 1, 2]))
        for _ in range(20):
            x = rng.randrange(S); y = rng.randrange(S)
            _wrap_line(d, S, x, y, x - 2, y + 5, (230, 244, 252, 170), 1)
    elif kind == "snow":
        for _ in range(190):
            x = rng.randrange(S); y = rng.randrange(S)
            r = rng.choice([1, 1, 1, 2, 2, 3])
            a = rng.randint(120, 235)
            _wrap_dot(d, S, x, y, r, (238, 246, 252, a))
        for _ in range(14):
            x = rng.randrange(S); y = rng.randrange(S)
            _wrap_dot(d, S, x, y, rng.randint(4, 7), (236, 244, 250, 80))
    elif kind == "fog":
        layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer, "RGBA")
        for _ in range(60):
            cx = rng.randrange(S); cy = rng.randrange(S)
            rx = rng.randint(30, 90); ry = rng.randint(14, 38)
            for dx in (-S, 0, S):
                for dy in (-S, 0, S):
                    ld.ellipse([cx + dx - rx, cy + dy - ry, cx + dx + rx, cy + dy + ry],
                               fill=(218, 228, 234, rng.randint(10, 24)))
        img = layer
    elif kind == "wind":
        for _ in range(60):
            x = rng.randrange(S); y = rng.randrange(S)
            ln = rng.randint(30, 90)
            pts = [(x + i * 6, y + math.sin(i * 0.5 + rng.random()) * 4) for i in range(ln // 6)]
            for dx in (-S, 0, S):
                for dy in (-S, 0, S):
                    d.line([(px + dx, py + dy) for px, py in pts], fill=(232, 242, 246, rng.randint(20, 60)), width=1)
    elif kind == "heat":
        for _ in range(46):
            y = rng.randrange(S); x = rng.randrange(S); ln = rng.randint(40, 130)
            pts = []
            for i in range(10):
                pts.append((x + ln * i / 9.0, y + math.sin(i * 0.9 + seed) * 5))
            for dx in (-S, 0, S):
                for dy in (-S, 0, S):
                    d.line([(px + dx, py + dy) for px, py in pts], fill=(255, 190, 110, rng.randint(18, 46)), width=1)
    elif kind == "flood":
        for y in range(0, S, 6):
            _wrap_line(d, S, 0, y, S, y + rng.randint(-1, 1), (120, 176, 190, rng.randint(50, 90)), 2)
        for _ in range(40):
            _wrap_line(d, S, rng.randrange(S), rng.randrange(S), rng.randrange(S), rng.randrange(S), (80, 132, 146, 70))
        for _ in range(24):
            x = rng.randrange(S); y = rng.randrange(S)
            _wrap_line(d, S, x, y, x + rng.randint(10, 40), y, (196, 228, 232, 90))
    elif kind == "crack":
        for _ in range(70):
            x = rng.randrange(S); y = rng.randrange(S); a = rng.random() * 6.28
            ln = rng.randint(12, 34)
            x2 = x + math.cos(a) * ln; y2 = y + math.sin(a) * ln
            _wrap_line(d, S, x, y, x2, y2, (70, 44, 24, rng.randint(80, 150)))
            _wrap_line(d, S, x2, y2, x2 + math.cos(a + 1.0) * ln * 0.5, y2 + math.sin(a + 1.0) * ln * 0.5,
                       (70, 44, 24, rng.randint(60, 120)))
    elif kind == "ember":
        for _ in range(70):
            x = rng.randrange(S); y = rng.randrange(S)
            r = rng.choice([1, 1, 2, 2, 3])
            _wrap_dot(d, S, x, y, r, (255, rng.randint(130, 190), 70, rng.randint(120, 230)))
    return img


def make_weather_assets():
    out = {}
    for kind, seed in (("rain", 701), ("snow", 702), ("fog", 703), ("wind", 704),
                       ("heat", 705), ("flood", 706), ("crack", 707), ("ember", 708)):
        out["fx_" + kind] = _tileable_weather(384, kind, seed)
    # 全屏暗角（结霜 / 尸潮警报）
    S = 384
    for name, edge, mid, power in (("fx_frost", (200, 230, 250, 120), (140, 190, 230, 70), 0.55),
                                    ("fx_horde", (220, 30, 30, 150), (140, 20, 20, 80), 0.50)):
        img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        px = img.load()
        for y in range(S):
            for x in range(S):
                dx = abs(x - S / 2) / (S / 2)
                dy = abs(y - S / 2) / (S / 2)
                m = max(dx, dy)
                a = max(0.0, (m - power) / (1.0 - power))
                if a > 0:
                    a = a * a
                    col = edge if m > power + 0.22 else mid
                    px[x, y] = (col[0], col[1], col[2], int(col[3] * a))
        out[name] = img
    return out


def make_ui_button(primary):
    """预渲染按钮底图：金色/深色渐变、倒角、高光与描边。"""
    W, H = 512, 96
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    if primary:
        top, bot = (74, 116, 84), (30, 64, 48)
        border = (255, 215, 106, 255)
        inner = (118, 158, 126, 255)
    else:
        top, bot = (40, 58, 76), (14, 26, 38)
        border = (106, 132, 154, 255)
        inner = (84, 108, 128, 255)
    for y in range(H):
        t = y / float(H - 1)
        col = (int(top[0] + (bot[0] - top[0]) * t),
               int(top[1] + (bot[1] - top[1]) * t),
               int(top[2] + (bot[2] - top[2]) * t), 255)
        d.line([(8, y), (W - 9, y)], fill=col)
    # 圆角蒙版
    mask = Image.new("L", (W, H), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle([1, 1, W - 2, H - 2], radius=16, fill=255)
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    base.paste(img, (0, 0), mask)
    img = base
    d = ImageDraw.Draw(img, "RGBA")
    # 内高光条
    d.rounded_rectangle([6, 5, W - 7, 34], radius=12, fill=inner)
    # 描边
    d.rounded_rectangle([1, 1, W - 2, H - 2], radius=16, outline=border, width=3)
    d.rounded_rectangle([5, 5, W - 6, H - 6], radius=12, outline=(8, 14, 20, 255), width=1)
    # 两端装饰菱形
    for x in (28, W - 29):
        d.polygon([(x, H // 2 - 10), (x + 10, H // 2), (x, H // 2 + 10), (x - 10, H // 2)],
                  fill=border if primary else (150, 176, 196, 200))
    return img


def make_start_bg(made, W=1600, H=900):
    """预渲染开始界面大图：夜空/极光/星月/层叠山脉/海面/城镇与僵尸剪影/营火。"""
    rng = random.Random(9090)
    img = Image.new("RGBA", (W, H), (5, 13, 24, 255))
    d = ImageDraw.Draw(img, "RGBA")
    # 夜空渐变
    for y in range(H):
        t = y / float(H)
        if t < 0.68:
            tt = t / 0.68
            r = int(5 + (12 - 5) * tt); g = int(13 + (38 - 13) * tt); b = int(24 + (58 - 24) * tt)
        else:
            tt = (t - 0.68) / 0.32
            r = int(10 + (16 - 10) * tt); g = int(30 + (42 - 30) * tt); b = int(42 + (36 - 42) * tt)
        d.line([(0, y), (W, y)], fill=(r, g, b, 255))
    # 星星
    for _ in range(520):
        x = rng.randrange(W); y = rng.randrange(int(H * 0.62))
        a = rng.randint(70, 240); s = rng.choice([1, 1, 1, 2, 2, 3])
        d.rectangle([x, y, x + s - 1, y + s - 1], fill=(246, 235, 200, a))
    # 极光（画在单独图层再合成，避免留下透明洞）
    aurora = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ad = ImageDraw.Draw(aurora, "RGBA")
    for k in range(5):
        pts = []
        for x in range(0, W + 1, 20):
            y = H * (0.15 + k * 0.035) + math.sin(x * 0.0035 + k * 1.3) * H * 0.045
            pts.append((x, y))
        pts += [(W, H * 0.45), (0, H * 0.45)]
        ad.polygon(pts, fill=(80, 220, 170, 9) if k % 2 == 0 else (110, 120, 230, 8))
    img.alpha_composite(aurora)
    # 月亮与月晕
    mx, my = int(W * 0.80), int(H * 0.19)
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow, "RGBA")
    for r, a in ((180, 10), (130, 16), (90, 22)):
        gd.ellipse([mx - r, my - r, mx + r, my + r], fill=(242, 232, 204, a))
    img.alpha_composite(glow)
    d.ellipse([mx - 62, my - 62, mx + 62, my + 62], fill=(242, 232, 204, 255))
    d.ellipse([mx - 30, my - 30, mx + 30, my + 30], fill=(226, 214, 184, 255))
    d.ellipse([mx - 42, my - 20, mx + 6, my + 30], fill=(242, 232, 204, 255))
    # 远山三层（用预渲染山体素材铺满）
    def paste_scaled(name, x, y_bottom, width, tint=None, alpha=255):
        im = made.get(name)
        if im is None:
            return
        h = int(im.height * width / im.width)
        im2 = im.resize((width, h), Image.NEAREST).convert("RGBA")
        if tint is not None or alpha < 255:
            p = im2.load()
            for yy in range(im2.height):
                for xx in range(im2.width):
                    r0, g0, b0, a0 = p[xx, yy]
                    if a0 == 0:
                        continue
                    if tint is not None:
                        r0 = (r0 * tint[0]) // 255; g0 = (g0 * tint[1]) // 255; b0 = (b0 * tint[2]) // 255
                    p[xx, yy] = (r0, g0, b0, a0 * alpha // 255)
        img.alpha_composite(im2, (x, y_bottom - im2.height))
    for i in range(-1, 4):
        paste_scaled("mountain_range_%d" % (i % 4), i * 520 - 120, int(H * 0.68), 760,
                     tint=(120, 145, 160), alpha=170)
    for i in range(-1, 3):
        paste_scaled("mountain_range_%d" % ((i + 2) % 4), i * 620 - 220, int(H * 0.74), 900,
                     tint=(170, 190, 190), alpha=230)
    # 海面
    d.rectangle([0, int(H * 0.72), W, H], fill=(10, 30, 42, 255))
    sea = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sea, "RGBA")
    for y in range(int(H * 0.72), H, 3):
        for _ in range(6):
            x = rng.randrange(W)
            ln = rng.randint(20, 140)
            sd.line([(x, y), (x + ln, y)], fill=(34, 88, 92, rng.randint(30, 90)))
    img.alpha_composite(sea)
    # 前景山坡
    hill = [(0, H), (0, int(H * 0.80))]
    for x in range(0, W + 1, 40):
        hill.append((x, int(H * 0.80 + math.sin(x * 0.004 + 0.6) * 34 - math.sin(x * 0.0017) * 28)))
    hill += [(W, H)]
    d.polygon(hill, fill=(8, 24, 20, 255))
    # 营火暖光
    fire = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fire, "RGBA")
    for r, a in ((260, 12), (180, 18), (110, 26)):
        fd.ellipse([int(W * 0.24) - r, int(H * 0.73) - r // 2, int(W * 0.24) + r, int(H * 0.73) + r // 2],
                   fill=(255, 176, 64, a))
    img.alpha_composite(fire)
    # 建筑与角色（使用已有像素素材，最近邻放大）
    def paste(name, cx, bottom, height, tint=None):
        im = made.get(name)
        if im is None:
            return
        h = height; w = int(im.width * h / im.height)
        im2 = im.resize((w, h), Image.NEAREST).convert("RGBA")
        img.alpha_composite(im2, (int(cx - w * 0.5), int(bottom - h)))
    paste("tree_big", W * 0.06, H * 0.80, 190)
    paste("house", W * 0.135, H * 0.835, 160)
    paste("townhall", W * 0.255, H * 0.78, 290)
    paste("academy", W * 0.355, H * 0.84, 170)
    paste("tree_big", W * 0.41, H * 0.82, 180)
    paste("farm", W * 0.47, H * 0.88, 120)
    paste("soldier_e0_stone_v0_a", W * 0.58, H * 0.85, 150)
    paste("zombie_brute_v0", W * 0.86, H * 0.80, 230)
    paste("zombie_walker_v0_a", W * 0.74, H * 0.835, 170)
    paste("zombie_runner_v0_a", W * 0.93, H * 0.87, 150)
    # 火星
    sparks = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    spd = ImageDraw.Draw(sparks, "RGBA")
    for _ in range(120):
        x = int(W * 0.24 + rng.gauss(0, 120)); y = int(H * 0.72 - abs(rng.gauss(0, 120)))
        r = rng.choice([1, 1, 2, 2, 3]); a = rng.randint(80, 220)
        spd.ellipse([x - r, y - r, x + r, y + r], fill=(255, rng.randint(130, 200), 70, a))
    img.alpha_composite(sparks)
    # 保证背景完全不透明，避免在真机上透出底层
    return img.convert("RGB").convert("RGBA")


def make_water_frame(kind, variant, frame, S):
    """可平铺的动画水面帧（384px 大图，8 帧循环），周期波函数保证无缝。
    river 用细密横向流纹，和海洋的起伏波浪明显区分。"""
    pal = {
        "deep": ((16, 40, 68), (26, 60, 92), (46, 88, 122), (120, 172, 196)),
        "ocean": ((28, 72, 106), (42, 96, 132), (66, 124, 158), (150, 200, 214)),
        "shallow": ((50, 128, 146), (70, 156, 172), (104, 192, 204), (198, 236, 240)),
        "river": ((52, 126, 150), (74, 162, 186), (130, 208, 218), (224, 248, 248)),
    }
    dark, mid, light, foam = pal[kind]
    rng = random.Random({"deep": 11, "ocean": 23, "shallow": 37, "river": 53}[kind] + variant * 7 + frame * 131)
    img = Image.new("RGBA", (S, S), (mid[0], mid[1], mid[2], 255))
    px = img.load()
    ph = frame * (2.0 * math.pi / 8.0)
    for y in range(S):
        v = y / float(S)
        for x in range(S):
            u = x / float(S)
            if kind == "river":
                # 横向细密流纹（沿 x 方向流动），像溪流/河
                w = (math.sin(2 * math.pi * (v * 12 + u * 1) + ph) * 0.55
                     + math.sin(2 * math.pi * (v * 19 - u * 2) + ph * 1.6) * 0.25
                     + math.sin(2 * math.pi * (u * 3) + ph * 0.8) * 0.20)
            else:
                # 数层不同尺度的海浪，波长比旧版更大、更自然
                w = (math.sin(2 * math.pi * (v * 6 + u * 2) + ph) * 0.45
                     + math.sin(2 * math.pi * (v * 10 - u * 3) + ph * 1.6 + variant) * 0.25
                     + math.sin(2 * math.pi * (u * 4 + v * 2) + ph * 0.8) * 0.18
                     + math.sin(2 * math.pi * (v * 15 + u * 5) + ph * 2.1) * 0.12)
            t = max(0.0, min(1.0, 0.5 + 0.5 * w))
            if t < 0.36:
                col = _mixc(dark, mid, t / 0.36)
            elif t < 0.72:
                col = _mixc(mid, light, (t - 0.36) / 0.36)
            elif t < 0.88:
                col = _mixc(light, foam, (t - 0.72) / 0.16 * 0.55)
            else:
                col = _mixc(light, foam, min(1.0, (t - 0.72) / 0.28))
            # 很轻的泡沫点，只落在波峰
            if w > 0.74 and rng.random() < 0.004:
                col = (foam[0], foam[1], foam[2], 255)
            px[x, y] = col
    return img


def make_mountain_tile(mask, variant, seed):
    """48px 自动拼接山体瓦片：mask 位 up=1,right=2,down=4,left=8。
    顶边格有锯齿山脊/雪线，内部格是无缝岩体，底边格有松林；轮廓严格贴合岩石格，不会盖到可走地面。"""
    S = 48
    rng = random.Random(seed)
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = img.load()
    up = (mask & 1) != 0; right = (mask & 2) != 0
    down = (mask & 4) != 0; left = (mask & 8) != 0
    dark = (52, 66, 74); mid = (84, 100, 104); lit = (126, 140, 136)
    snow = (222, 231, 227); snow_sh = (172, 190, 196)
    if up:
        tops = [0] * S
    else:
        # 顶边山脊：两端与相邻岩石格对齐，中间 1~2 个尖峰
        edgeL = 22 if left else 38
        edgeR = 22 if right else 38
        peaks = []
        pc = 0.34 + (variant - 1.5) * 0.08
        peaks.append((pc, rng.uniform(42, 48), rng.uniform(0.34, 0.46)))
        if variant % 3 != 2:
            peaks.append((1.0 - pc + rng.uniform(-0.03, 0.03), rng.uniform(36, 46), rng.uniform(0.28, 0.40)))
        tops = []
        for x in range(S):
            t = x / float(S - 1)
            y = edgeL + (edgeR - edgeL) * t
            for cx, ph, pw in peaks:
                d = abs(t - cx) / pw
                if d < 1.0:
                    y = min(y, S - ph * ((1.0 - d) ** 0.95))
            y += (rng.random() - 0.5) * 2.2
            tops.append(int(round(max(1.0, min(40.0, y)))))
    # 外侧边缘切出斜坡透明角，避免山体变成竖直方块墙
    if not left:
        for x in range(0, 18):
            wedge = int(S * (0.70 - 0.34 * (x / 18.0)))
            if tops[x] < wedge: tops[x] = wedge
    if not right:
        for d in range(0, 18):
            x = S - 1 - d
            wedge = int(S * (0.70 - 0.34 * (d / 18.0)))
            if tops[x] < wedge: tops[x] = wedge
    for x in range(S):
        top = tops[x]
        if top >= S:
            continue
        # 坡度光照
        lx = max(0, x - 4); rx = min(S - 1, x + 4)
        slope = (tops[lx] - tops[rx]) / 8.0
        l = max(0.0, min(1.0, 0.50 + slope * 0.30))
        height = S - top
        for y in range(top, S):
            d = (y - top) / float(max(1, height))
            # 雪：只有顶边格的山脊线上方
            snowcap = (not up) and height > 26 and (y - top) < (8.0 + 3.5 * math.sin(x * 0.45 + seed) + 2.0)
            n = rng.random()
            if snowcap:
                c = _mixc(snow_sh, snow, l)
                c = _mixc(c, dark, 0.10 * d)
            else:
                l2 = min(1.0, l + (1.0 - d) * 0.20)
                base = _mixc(dark, mid, l2)
                base = _mixc(base, lit, min(1.0, l2 * l2 * 0.80))
                if n < 0.035:
                    base = _mixc(base, dark, 0.30)
                elif n > 0.965:
                    base = _mixc(base, lit, 0.25)
                # 少量裂隙
                if ((x * 11 + y * 7 + seed) % 173 == 0):
                    base = _mixc(base, dark, 0.55)
                c = _mixc(_mixc(base, dark, 0.24 * d), base,
                          max(0.0, min(1.0, 0.92 + (rng.random() - 0.5) * 0.12)))
            # 左右/底部边缘压暗，形成山体立面
            if not left and x < 3:
                c = _mixc(c, dark, 0.35)
            if not right and x >= S - 3:
                c = _mixc(c, dark, 0.35)
            px[x, y] = c
    if not down:
        # 山脚松林（像素树）
        for _ in range(6):
            tx = rng.randrange(3, S - 3)
            th = rng.randint(6, 12)
            for yy in range(S - 1 - th, S - 1):
                half = max(1, int((yy - (S - 1 - th)) * 0.38))
                for xx in range(max(0, tx - half), min(S, tx + half + 1)):
                    px[xx, yy] = (24, 44, 34, 255) if (yy + xx) % 5 else (34, 58, 42, 255)
        for x in range(S):
            px[x, S - 1] = (20, 34, 28, 255)
    return img


def make_world_tiles():
    out = {}
    out["tile_deep_0"] = _noise_tile(301, (23, 54, 86, 255), (20, 48, 78, 255), (28, 62, 96, 255), "water", 1, (38, 78, 112, 255))
    out["tile_deep_1"] = _noise_tile(302, (24, 56, 88, 255), (20, 48, 78, 255), (28, 62, 96, 255), "water", 1, (38, 78, 112, 255))
    out["tile_ocean_0"] = _noise_tile(303, (36, 88, 124, 255), (29, 74, 108, 255), (46, 100, 138, 255), "water", 2, (76, 130, 162, 255))
    out["tile_ocean_1"] = _noise_tile(304, (36, 88, 124, 255), (29, 74, 108, 255), (46, 100, 138, 255), "water", 2, (76, 130, 162, 255))
    out["tile_shallow_0"] = _noise_tile(305, (64, 152, 170, 255), (50, 128, 146, 255), (92, 182, 196, 255), "water", 3, (196, 234, 238, 255))
    out["tile_shallow_1"] = _noise_tile(306, (64, 152, 170, 255), (50, 128, 146, 255), (92, 182, 196, 255), "water", 3, (196, 234, 238, 255))
    out["tile_river_0"] = _noise_tile(307, (72, 160, 184, 255), (52, 128, 152, 255), (104, 190, 206, 255), "water", 4, (186, 232, 238, 255))
    out["tile_river_1"] = _noise_tile(308, (72, 160, 184, 255), (52, 128, 152, 255), (104, 190, 206, 255), "water", 4, (186, 232, 238, 255))
    out["tile_beach_0"] = _noise_tile(309, (203, 180, 126, 255), (176, 152, 100, 255), (226, 206, 154, 255), "sand")
    out["tile_beach_1"] = _noise_tile(310, (203, 180, 126, 255), (176, 152, 100, 255), (226, 206, 154, 255), "sand")
    out["tile_forest_0"] = _noise_tile(311, (62, 114, 50, 255), (46, 92, 38, 255), (82, 136, 62, 255), "forest")
    out["tile_forest_1"] = _noise_tile(312, (62, 114, 50, 255), (46, 92, 38, 255), (82, 136, 62, 255), "forest")
    out["tile_rock_0"] = make_rock_tile(313)
    out["tile_rock_1"] = make_rock_tile(314)
    out["tile_rock_2"] = make_rock_tile(315)
    out["tile_rock_3"] = make_rock_tile(316)
    # 木桥
    for fr in range(2):
        g = grid_new(16, 16)
        g_fill(g, 0, 0, 15, 15, 'F')
        for y in range(0, 16, 4):
            g_fill(g, 0, y, 15, y, 'G')
            g_fill(g, 0, y + 1, 15, y + 1, 'E')
        for x in (2, 13):
            g_fill(g, x, 0, x + 1, 15, 'G')
            g_px(g, x, 3 + fr, 'A'); g_px(g, x + 1, 11 - fr, 'A')
        for x in range(16):
            if x % 4 == 1:
                g_px(g, x, 6, 'G')
        out["tile_bridge_%d" % fr] = g_img(g)
    return out


def make_deer():
    g = grid_new(24, 20)
    # 身体
    g_fill(g, 4, 8, 17, 13, 'E')
    g_fill(g, 5, 8, 15, 9, 'F')
    g_fill(g, 6, 13, 16, 14, 'D')
    # 脖子 + 头（朝右）
    g_fill(g, 16, 5, 19, 10, 'E')
    g_fill(g, 18, 4, 22, 8, 'E')
    g_fill(g, 20, 5, 23, 6, 'E')
    g_px(g, 22, 7, 'G'); g_px(g, 21, 7, 'o')
    g_px(g, 20, 5, 'o')
    # 鹿角
    for (x0, y0, x1, y1) in [(18, 4, 16, 0), (19, 4, 21, 0), (16, 2, 14, 1), (21, 2, 23, 1), (17, 1, 16, 0)]:
        g_line(g, x0, y0, x1, y1, 'r')
    # 四条细腿
    for x in (5, 9, 14, 17):
        g_fill(g, x, 14, x + 1, 18, '2')
        g_px(g, x, 19, 'o')
    # 尾巴
    g_fill(g, 2, 8, 3, 9, 'V')
    g_outline(g, 'o')
    return g_img(g)


def make_boar():
    g = grid_new(22, 16)
    g_fill(g, 3, 5, 17, 12, 'T')
    g_fill(g, 4, 5, 15, 6, '2')
    g_fill(g, 5, 12, 15, 13, 'G')
    # 头 + 獠牙
    g_fill(g, 16, 6, 20, 11, 'T')
    g_fill(g, 20, 8, 22, 10, 'F')
    g_px(g, 18, 7, 'r'); g_px(g, 19, 7, 'o')
    g_px(g, 20, 11, 'V'); g_px(g, 21, 10, 'V')
    g_px(g, 19, 4, '2'); g_px(g, 20, 4, 'G')
    # 鬃毛
    for x in range(5, 15, 2):
        g_px(g, x, 4, '2')
    # 腿
    for x in (5, 9, 13, 17):
        g_fill(g, x, 13, x + 1, 15, 'G')
    g_fill(g, 1, 6, 2, 7, 'G')
    g_outline(g, 'o')
    return g_img(g)


def make_rabbit():
    g = grid_new(14, 12)
    g_fill(g, 2, 6, 8, 10, 'P')
    g_fill(g, 3, 5, 6, 8, 'E')
    g_fill(g, 7, 3, 10, 7, 'P')
    g_fill(g, 8, 0, 9, 3, 'P'); g_fill(g, 10, 1, 11, 3, 'E')
    g_px(g, 9, 4, 'e'); g_px(g, 10, 5, 'e')
    g_px(g, 1, 7, 'W')
    g_fill(g, 6, 11, 9, 11, 'G')
    g_outline(g, 'o')
    return g_img(g)


def make_cow():
    g = grid_new(24, 18)
    g_fill(g, 3, 5, 19, 12, 'W')
    # 黑斑
    g_fill(g, 5, 6, 8, 9, 'o'); g_fill(g, 12, 8, 15, 11, 'o'); g_fill(g, 16, 5, 18, 7, 'o')
    g_fill(g, 6, 12, 18, 13, 'P')
    # 头
    g_fill(g, 18, 6, 22, 11, 'W')
    g_fill(g, 20, 9, 23, 11, 'T')
    g_px(g, 21, 7, 'e'); g_px(g, 19, 4, 'Q'); g_px(g, 22, 4, 'Q')
    g_fill(g, 20, 12, 21, 13, 'l')
    # 腿
    for x in (5, 9, 14, 18):
        g_fill(g, x, 14, x + 1, 16, 'w')
        g_fill(g, x, 17, x + 1, 17, 'o')
    g_fill(g, 1, 6, 2, 9, 'P')
    g_outline(g, 'o')
    return g_img(g)


def make_sheep():
    g = grid_new(20, 16)
    # 蓬松羊毛
    for (x0, y0, x1, y1) in [(3, 4, 15, 10), (4, 2, 13, 5), (2, 6, 5, 9), (14, 5, 16, 9), (5, 10, 13, 11)]:
        g_fill(g, x0, y0, x1, y1, 'V')
    g_fill(g, 5, 5, 13, 9, 'W')
    # 羊头（黑脸）
    g_fill(g, 15, 5, 18, 9, 'U')
    g_px(g, 17, 7, 'e')
    g_px(g, 14, 6, 'P'); g_px(g, 16, 4, 'Q')
    # 腿
    for x in (5, 8, 11, 14):
        g_fill(g, x, 12, x + 1, 14, 'U')
    g_outline(g, 'o')
    return g_img(g)


def make_chicken():
    g = grid_new(14, 13)
    g_fill(g, 4, 5, 10, 10, 'W')
    g_fill(g, 8, 2, 11, 5, 'W')
    g_px(g, 8, 1, 'l'); g_px(g, 9, 1, 'l'); g_px(g, 10, 2, 'l')
    g_px(g, 11, 4, 'r'); g_px(g, 12, 4, 'X'); g_px(g, 10, 4, 'e')
    g_px(g, 3, 7, 'V'); g_px(g, 2, 6, 'V')
    g_fill(g, 6, 11, 6, 12, 'X'); g_fill(g, 9, 11, 9, 12, 'X')
    g_px(g, 5, 8, 'P')
    g_outline(g, 'o')
    return g_img(g)


def make_ranch():
    g = grid_new(30, 24)
    # 后侧木棚
    for y in range(2, 8):
        half = int(2 + (y - 2) * 6 / 5.0)
        x0 = 14 - half; x1 = 13 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'B' if (x - x0) % 4 != 2 else 'C'
    g_fill(g, 7, 8, 21, 14, 'E')
    for x in range(7, 22):
        if (x - 7) % 3 == 0:
            g_fill(g, x, 8, x, 14, 'F')
    g_fill(g, 7, 8, 21, 8, 'G'); g_fill(g, 7, 14, 21, 14, 'G')
    g_fill(g, 12, 10, 15, 14, 'G'); g_px(g, 13, 11, 'F'); g_px(g, 14, 11, 'F')
    # 干草堆
    g_fill(g, 22, 12, 28, 17, 'r')
    g_fill(g, 23, 10, 27, 12, 'r')
    for x in range(23, 28):
        if x % 2: g_fill(g, x, 11, x, 16, 's')
    g_fill(g, 22, 17, 28, 17, 's')
    # 围栏
    for x in range(1, 29):
        if g[18][x] == '.': g[18][x] = 'F'
        if g[19][x] == '.': g[19][x] = 'E'
        if g[20][x] == '.': g[20][x] = 'G'
    for x in range(2, 30, 5):
        g_fill(g, x, 15, x, 22, 'F'); g_fill(g, x + 1, 15, x + 1, 22, 'E')
        g_px(g, x, 22, 'G')
    for x in range(1, 29, 5):
        if g[21][x] == '.': g[21][x] = 'F'
    # 草地与动物点缀
    for (x, y) in [(6, 17), (11, 21), (18, 16), (24, 21)]:
        g_fill(g, x, y, x + 1, y + 1, 'r')
    g_outline(g, 'o')
    return g_img(g)


def make_hunter_lodge():
    g = grid_new(28, 24)
    # 斜屋顶（毛皮色）
    for y in range(2, 10):
        x0 = max(1, 12 - (y - 2)); x1 = min(26, 15 + (y - 2))
        for x in range(x0, x1 + 1):
            g[y][x] = 'T' if (x + y) % 4 != 0 else 'G'
    g_fill(g, 3, 10, 24, 21, 'E')
    for x in range(3, 25):
        if (x - 3) % 4 == 0:
            g_fill(g, x, 10, x, 21, 'F')
    g_fill(g, 3, 10, 24, 10, 'G'); g_fill(g, 3, 15, 24, 15, 'F'); g_fill(g, 3, 21, 24, 21, 'G')
    # 门
    g_fill(g, 11, 14, 15, 21, 'G'); g_px(g, 14, 18, 'r'); g_px(g, 13, 16, 'F')
    # 鹿角标志
    g_fill(g, 18, 11, 22, 12, 'D'); g_px(g, 19, 9, 'V'); g_px(g, 21, 9, 'V'); g_px(g, 20, 10, 'V')
    # 烟囱
    g_fill(g, 20, 3, 22, 7, 'y'); g_fill(g, 20, 3, 22, 3, 'z')
    # 靠在墙边的弓
    g_line(g, 5, 12, 7, 19, 'G'); g_line(g, 7, 12, 5, 19, 'F')
    g_fill(g, 2, 20, 25, 22, 'F'); g_fill(g, 2, 22, 25, 22, 'G')
    g_outline(g, 'o')
    return g_img(g)


def make_dock():
    g = grid_new(28, 24)
    # 岸边木栈桥面向下延伸
    g_fill(g, 3, 2, 24, 8, 'E')
    for x in range(3, 25):
        if (x - 3) % 3 == 0:
            g_fill(g, x, 2, x, 8, 'F')
    g_fill(g, 3, 2, 24, 2, 'G')
    g_fill(g, 3, 8, 24, 8, 'G')
    for x in range(3, 25, 4):
        g_fill(g, x, 9, x + 1, 21, 'F')
        g_fill(g, x, 21, x + 1, 21, 'G')
    # 栈桥面
    g_fill(g, 4, 10, 23, 20, 'E')
    for y in range(10, 21, 3):
        g_fill(g, 4, y, 23, y, 'F')
    for x in range(4, 24):
        g_px(g, x, 11 + (x % 2) * 3, 'F')
    # 系船柱与绳索
    g_fill(g, 6, 9, 7, 11, 'G'); g_fill(g, 21, 9, 22, 11, 'G')
    g_line(g, 7, 10, 12, 13, 'Q'); g_line(g, 22, 10, 18, 13, 'Q')
    # 木箱
    g_fill(g, 18, 15, 22, 19, 'F'); g_fill(g, 19, 16, 21, 18, 'E'); g_px(g, 20, 17, 'G')
    g_outline(g, 'o')
    return g_img(g)


def make_ship():
    g = grid_new(30, 28)
    # 船帆
    g_fill(g, 14, 1, 15, 18, 'G')
    for y in range(3, 17):
        half = (y - 3) // 2 + 1
        for x in range(15 - half, 15 + half + 1):
            g[y][x] = 'W' if (x + y) % 5 != 0 else 'V'
    g_fill(g, 15, 0, 15, 0, 'r')
    g_fill(g, 16, 1, 20, 4, 'B')
    g_fill(g, 16, 1, 20, 2, 'B')
    # 船身
    for y in range(18, 25):
        half = 12 - (y - 18) // 2
        x0 = 15 - half; x1 = 15 + half
        for x in range(x0, x1 + 1):
            g[y][x] = 'F' if y < 21 else 'G'
        if y == 19 or y == 22:
            for x in range(x0, x1 + 1):
                if (x + y) % 3 == 0: g[y][x] = 'E'
    g_fill(g, 3, 18, 27, 18, 'E')
    g_fill(g, 4, 19, 26, 19, 'G')
    # 舷窗与船头
    for x in (7, 11, 19, 23):
        g_px(g, x, 21, 'd')
    g_fill(g, 26, 17, 28, 19, 'F')
    # 浪花
    for x in (2, 5, 9, 16, 22, 27):
        g_px(g, x, 25, 'W'); g_px(g, x + 1, 25, 'W')
    g_outline(g, 'o')
    return g_img(g)


def make_berry_bush():
    g = grid_new(18, 16)
    # 灌木丛
    for (x0, y0, x1, y1) in [(3, 6, 14, 12), (5, 4, 12, 7), (2, 8, 5, 11), (13, 8, 15, 11)]:
        g_fill(g, x0, y0, x1, y1, 'Z')
    for (x, y) in [(5, 5), (8, 4), (11, 5), (4, 8), (7, 7), (10, 8), (13, 7), (6, 10), (11, 10)]:
        g_px(g, x, y, '0')
    # 红浆果
    for (x, y) in [(6, 7), (9, 6), (12, 9), (5, 10), (8, 11), (10, 5), (13, 11)]:
        g_px(g, x, y, 'l'); g_px(g, x + 1, y, '6'); g_px(g, x, y + 1, 'm')
    # 枝干 / 根部
    g_fill(g, 8, 13, 9, 15, '2')
    g_fill(g, 6, 12, 11, 12, 'G')
    g_outline(g, 'o')
    return g_img(g)


def make_zombie_totem():
    g = grid_new(16, 30)
    # 骨头立柱
    g_fill(g, 6, 6, 9, 26, 'P')
    g_fill(g, 8, 7, 9, 26, 'Q')
    # 骷髅头
    g_fill(g, 4, 2, 11, 8, 'P')
    g_fill(g, 5, 1, 10, 2, 'P')
    g_fill(g, 6, 4, 6, 5, 'e'); g_fill(g, 9, 4, 9, 5, 'e')
    g_px(g, 6, 4, 'l'); g_px(g, 9, 4, 'l')
    g_fill(g, 7, 7, 8, 7, 'K'); g_px(g, 6, 7, 'P'); g_px(g, 9, 7, 'P')
    # 横木与挂骨
    g_fill(g, 2, 11, 13, 12, '2'); g_fill(g, 2, 12, 13, 12, '3')
    g_fill(g, 1, 14, 2, 20, 'P'); g_fill(g, 13, 13, 14, 19, 'P')
    g_px(g, 1, 20, 'Q'); g_px(g, 14, 19, 'Q')
    # 破布
    g_fill(g, 4, 15, 5, 21, 'l'); g_fill(g, 10, 16, 11, 22, 'm')
    # 底座
    g_fill(g, 3, 26, 12, 28, 'G'); g_fill(g, 2, 28, 13, 29, 'y')
    g_outline(g, 'o')
    return g_img(g)


def make_seed():
    g = grid_new(8, 8)
    g_fill(g, 2, 3, 5, 6, 'T')
    g_fill(g, 3, 2, 4, 3, 'E')
    g_px(g, 4, 4, 'r'); g_px(g, 2, 5, 'G'); g_px(g, 5, 6, 'G')
    g_px(g, 1, 5, 'V'); g_px(g, 2, 4, 'V')
    g_px(g, 6, 3, 'Z'); g_px(g, 7, 2, 'Z'); g_px(g, 7, 3, '0')
    g_outline(g, 'o')
    return g_img(g)


def make_hunter(frame):
    g = grid_new(14, 20)
    g_fill(g, 4, 1, 9, 6, 'n')
    # 皮帽
    g_fill(g, 3, 1, 10, 2, 'T')
    g_fill(g, 4, 0, 9, 0, 'G')
    g_fill(g, 3, 3, 10, 3, 'G')
    g_px(g, 5, 4, 'e'); g_px(g, 8, 4, 'e')
    g_px(g, 6, 6, 'p'); g_px(g, 7, 6, 'p')
    g_fill(g, 5, 7, 8, 7, 'p')
    g_fill(g, 4, 8, 9, 12, 'Z')
    g_fill(g, 9, 9, 9, 12, '0')
    g_fill(g, 4, 13, 9, 13, 'T')
    g_px(g, 6, 13, 'r'); g_px(g, 7, 13, 'r')
    # 背上的弓
    g_line(g, 11, 3, 12, 11, 'F'); g_line(g, 10, 4, 11, 10, 'G')
    g_line(g, 11, 3, 9, 5, 's'); g_line(g, 12, 11, 9, 9, 's')
    if frame == 0:
        g_fill(g, 2, 8, 3, 11, 'Z'); g_fill(g, 2, 12, 3, 12, 'n')
        g_fill(g, 10, 8, 11, 11, '0'); g_fill(g, 10, 12, 11, 12, 'n')
        g_fill(g, 4, 14, 5, 18, 'i'); g_fill(g, 8, 14, 9, 18, 'i')
        g_fill(g, 4, 19, 5, 19, 'k'); g_fill(g, 8, 19, 9, 19, 'k')
    else:
        g_fill(g, 2, 9, 3, 11, 'Z'); g_fill(g, 1, 12, 2, 12, 'n')
        g_fill(g, 10, 8, 11, 10, '0'); g_fill(g, 11, 11, 12, 11, 'n')
        g_fill(g, 3, 14, 5, 18, 'i'); g_fill(g, 8, 14, 10, 18, 'i')
        g_fill(g, 3, 19, 5, 19, 'k'); g_fill(g, 8, 19, 10, 19, 'k')
    g_outline(g, 'o')
    return g_img(g)


def make_food():
    g = grid_new(14, 14)
    # 烤肉腿
    g_fill(g, 5, 5, 11, 10, 'l')
    g_fill(g, 6, 4, 10, 4, 'O')
    g_fill(g, 7, 6, 10, 8, 'O')
    g_fill(g, 8, 7, 9, 8, 'r')
    # 骨头
    g_line(g, 2, 11, 6, 7, 'W'); g_line(g, 3, 12, 7, 8, 'V')
    g_px(g, 1, 10, 'W'); g_px(g, 2, 12, 'W'); g_px(g, 1, 12, 'V')
    g_outline(g, 'o')
    return g_img(g)


def make_variants():
    # 人类：4 种服饰 + 4 种发色/肤色组合（按变体号一致）
    shirt = [((74, 122, 168), (47, 79, 110)),
             ((196, 150, 74), (142, 106, 50)),
             ((95, 140, 80), (64, 102, 54)),
             ((148, 86, 128), (104, 58, 92))]
    hair = [(74, 51, 36), (36, 30, 28), (198, 164, 96), (140, 140, 140)]
    skin = [((224, 176, 136), (196, 144, 106)),
            ((196, 148, 112), (164, 118, 86)),
            ((150, 106, 78), (118, 82, 60)),
            ((236, 200, 170), (204, 164, 134))]
    for v in range(4):
        mp = {}
        mp[shirt[v][0]] = shirt[v][0]; mp[shirt[v][1]] = shirt[v][1]
        hair_orig = (74, 51, 36)
        # 头发与肤色覆盖（保留原配色为 0 号）
        if v > 0:
            mp[hair_orig] = hair[v]
        # 原 shirt 颜色统一按 v 号替换
        if v > 0:
            mp[(74, 122, 168)] = shirt[v][0]
            mp[(47, 79, 110)] = shirt[v][1]
            mp[(224, 176, 136)] = skin[v][0]
            mp[(196, 144, 106)] = skin[v][1]
        for suf in ("_a", "_b"):
            recolor_file("villager" + suf, "villager_%d%s" % (v, suf), mp)
    # 士兵：4 种盔甲/罩衫变体
    armor = [((154, 167, 180), (199, 211, 221), (95, 106, 117)),
             ((168, 124, 70), (208, 168, 102), (112, 80, 46)),
             ((92, 102, 112), (136, 146, 156), (58, 66, 74)),
             ((150, 160, 140), (192, 202, 178), (96, 106, 88))]
    tunic = [((51, 85, 122), (36, 64, 94)),
             ((142, 52, 52), (96, 34, 34)),
             ((56, 112, 74), (36, 76, 48)),
             ((96, 70, 130), (64, 44, 92))]
    for v in range(4):
        mp = {}
        if v > 0:
            mp[(154, 167, 180)] = armor[v][0]; mp[(199, 211, 221)] = armor[v][1]; mp[(95, 106, 117)] = armor[v][2]
            mp[(51, 85, 122)] = tunic[v][0]; mp[(36, 64, 94)] = tunic[v][1]
        for suf in ("_a", "_b"):
            recolor_file("soldier" + suf, "soldier_%d%s" % (v, suf), mp)
    # 按时代换装的士兵：每个时代 4 个服饰变体（soldier_e{era}_v{v}_{a,b}）
    hide = [((122, 74, 58), (91, 58, 34)),
            ((150, 112, 78), (108, 78, 50)),
            ((102, 118, 84), (70, 84, 58)),
            ((152, 86, 70), (106, 56, 44))]
    for era in range(4):
        for v in range(4):
            mp = {}
            if era == 0 and v > 0:
                mp[hide[0][0]] = hide[v][0]
                mp[hide[0][1]] = hide[v][1]
            elif era == 1 and v > 0:
                mp[(74, 122, 168)] = shirt[v][0]
                mp[(47, 79, 110)] = shirt[v][1]
            elif era == 2 and v > 0:
                mp[(51, 85, 122)] = tunic[v][0]
                mp[(36, 64, 94)] = tunic[v][1]
            elif era == 3 and v > 0:
                mp[(154, 167, 180)] = armor[v][0]
                mp[(199, 211, 221)] = armor[v][1]
                mp[(95, 106, 117)] = armor[v][2]
                mp[(51, 85, 122)] = tunic[v][0]
                mp[(36, 64, 94)] = tunic[v][1]
            for suf in ("_a", "_b"):
                recolor_file("soldier_e%d%s" % (era, suf),
                             "soldier_e%d_v%d%s" % (era, v, suf), mp)
    # 初始尖锐石块士兵（默认旧石器）4 个兽皮色变体
    for v in range(4):
        mp = {}
        if v > 0:
            mp[hide[0][0]] = hide[v][0]
            mp[hide[0][1]] = hide[v][1]
        for suf in ("_a", "_b"):
            recolor_file("soldier_e0_stone" + suf, "soldier_e0_stone_v%d%s" % (v, suf), mp)
    # 僵尸：3 种肤色/衣服变体（行尸、疾行者、巨尸、喷吐者）
    zskin = [((110, 160, 66), (158, 202, 98), (70, 112, 40)),
             ((128, 158, 102), (168, 198, 142), (86, 112, 64)),
             ((160, 156, 72), (200, 196, 112), (112, 108, 44))]
    zcloth = [((74, 91, 120), (107, 127, 158), (52, 67, 92)),
              ((124, 82, 66), (158, 112, 86), (88, 56, 44)),
              ((86, 104, 72), (118, 138, 98), (58, 72, 48))]
    zred = [((168, 50, 46), (122, 37, 32)),
            ((168, 110, 40), (122, 78, 28)),
            ((120, 70, 140), (84, 46, 100))]
    for v in range(3):
        mp = {}
        if v > 0:
            mp[(110, 160, 66)] = zskin[v][0]; mp[(158, 202, 98)] = zskin[v][1]; mp[(70, 112, 40)] = zskin[v][2]
            mp[(74, 91, 120)] = zcloth[v][0]; mp[(107, 127, 158)] = zcloth[v][1]; mp[(52, 67, 92)] = zcloth[v][2]
            mp[(168, 50, 46)] = zred[v][0]; mp[(122, 37, 32)] = zred[v][1]
        for base, suffixes in [("zombie_walker", ["_a", "_b"]), ("zombie_runner", ["_a", "_b"]),
                               ("zombie_brute", [""]), ("zombie_spitter", [""])]:
            for suf in suffixes:
                recolor_file(base + suf, base + "_v%d%s" % (v, suf), mp)



def main():
    made = {}

    def put(name, rows):
        img = sprite(rows)
        made[name] = img
        save(name, img)

    put("zombie_walker_a", walker_a)
    put("zombie_walker_b", walker_b)
    put("zombie_runner_a", runner_a)
    put("zombie_runner_b", runner_b)
    put("zombie_brute", brute)
    put("zombie_spitter", spitter)
    put("villager_a", villager_a)
    put("villager_b", villager_b)
    put("soldier_a", soldier_a)
    put("soldier_b", soldier_b)
    put("corpse_human", corpse_human)
    put("corpse_zombie", corpse_zombie)

    def put_img(name, img):
        made[name] = img
        save(name, img)

    put_img("townhall", make_townhall2())
    put_img("zombie_walker_a", make_walker(0))
    put_img("zombie_walker_b", make_walker(1))
    put_img("zombie_runner_a", make_runner(0))
    put_img("zombie_runner_b", make_runner(1))
    put_img("villager_a", make_villager(0))
    put_img("villager_b", make_villager(1))
    put_img("soldier_a", make_soldier(0))
    put_img("soldier_b", make_soldier(1))
    for era in range(4):
        put_img("soldier_e%d_a" % era, make_soldier_era(0, era))
        put_img("soldier_e%d_b" % era, make_soldier_era(1, era))
    put_img("soldier_e0_stone_a", make_soldier_stone(0))
    put_img("soldier_e0_stone_b", make_soldier_stone(1))
    for era in range(4):
        put_img("scholar_e%d_a" % era, make_scholar(0, era))
        put_img("scholar_e%d_b" % era, make_scholar(1, era))
    put_img("academy", make_academy2())
    put_img("tower", make_tower2())
    put("barracks", barracks)
    put("house", house)
    put_img("farm", make_farm2())
    put_img("graveyard", make_graveyard2())
    ruin_specs = [("ruin_townhall", 46, 24, 1), ("ruin_tower", 28, 18, 2), ("ruin_barracks", 38, 20, 3), ("ruin_house", 30, 16, 4), ("ruin_farm", 42, 16, 5),
                  ("ruin_academy", 34, 20, 9)]
    for nm, rw, rh, sd in ruin_specs:
        put_img(nm, make_ruin(rw, rh, sd))

    put("tree_big", tree_big)
    put("tree_small", tree_small)
    put("bush", bush)
    put("rock", rock)
    put("stump", stump)
    put("bones", bones)

    put("arrow", arrow)
    put("acid_a", acid_a)
    put("acid_b", acid_b)
    put("flag", flag)
    put("coin", coin)
    put("blood_red", blood_red)
    put("blood_green", blood_green)
    put("smoke", smoke)
    put("spark", spark)
    put_img("lumber_camp", make_lumber_camp())
    put_img("quarry", make_quarry())
    put_img("barricade", make_barricade())
    put_img("brazier", make_brazier())
    put_img("hammer", make_hammer())
    put_img("wood", make_wood())
    for nm, rw, rh, sd in [("ruin_lumber", 46, 18, 21), ("ruin_quarry", 48, 20, 22),
                           ("ruin_barricade", 30, 13, 23), ("ruin_brazier", 26, 14, 24)]:
        put_img(nm, make_ruin(rw, rh, sd))
    wt = make_world_tiles()
    for k, v in wt.items():
        put_img(k, v)
    put_img("animal_deer", make_deer())
    put_img("animal_boar", make_boar())
    put_img("animal_rabbit", make_rabbit())
    put_img("animal_cow", make_cow())
    put_img("animal_sheep", make_sheep())
    put_img("animal_chicken", make_chicken())
    put_img("ranch", make_ranch())
    put_img("hunter_lodge", make_hunter_lodge())
    put_img("dock", make_dock())
    put_img("ship", make_ship())
    put_img("hunter_0_a", make_hunter(0))
    put_img("hunter_0_b", make_hunter(1))
    put_img("food", make_food())
    put_img("seed", make_seed())
    put_img("berry_bush", make_berry_bush())
    put_img("zombie_totem", make_zombie_totem())
    for nm, rw, rh, sd in [("ruin_ranch", 48, 18, 31), ("ruin_hunter_lodge", 42, 18, 32),
                           ("ruin_dock", 38, 16, 33)]:
        put_img(nm, make_ruin(rw, rh, sd))

    # 地形
    tiles = {}
    for i in range(5):
        im = tile_grass_new(100 + i, i)
        save("tile_grass_%d" % i, im)
        tiles["grass%d" % i] = im
    for i in range(2):
        im = tile_dirt_art(30 + i, (138, 108, 73, 255), (112, 86, 58, 255),
                           (158, 126, 88, 255), (176, 148, 108, 255))
        save("tile_dirt_%d" % i, im)
        tiles["dirt%d" % i] = im
    for i in range(2):
        im = tile_stone_art(50 + i)
        save("tile_stone_%d" % i, im)
        tiles["stone%d" % i] = im
    for i in range(2):
        im = tile_grave_art(70 + i)
        save("tile_grave_%d" % i, im)
        tiles["grave%d" % i] = im
    for i in range(2):
        im = tile_water_art(200 + i, i)
        save("tile_water_%d" % i, im)
        tiles["water%d" % i] = im
    for i in range(2):
        im = tile_bank_art(220 + i, i)
        save("tile_bank_%d" % i, im)
        tiles["bank%d" % i] = im

    # v0.9 高清素材：48px 地形贴图、预渲染大山、天气/危机特效
    for i in range(5):
        put_img("tile_grass_hi_%d" % i, make_hd_tile("grass", 1100 + i))
    for i in range(2):
        put_img("tile_dirt_hi_%d" % i, make_hd_tile("dirt", 1120 + i))
        put_img("tile_grave_hi_%d" % i, make_hd_tile("grave", 1130 + i))
        put_img("tile_deep_hi_%d" % i, make_hd_tile("deep", 1140 + i))
        put_img("tile_ocean_hi_%d" % i, make_hd_tile("ocean", 1150 + i))
        put_img("tile_shallow_hi_%d" % i, make_hd_tile("shallow", 1160 + i))
        put_img("tile_river_hi_%d" % i, make_hd_tile("river", 1170 + i))
        put_img("tile_beach_hi_%d" % i, make_hd_tile("beach", 1180 + i))
        put_img("tile_forest_hi_%d" % i, make_hd_tile("forest", 1190 + i))
        put_img("tile_bridge_hi_%d" % i, make_hd_tile("bridge", 1200 + i))
    for i in range(4):
        put_img("tile_rock_hi_%d" % i, make_hd_tile("rock", 1210 + i))
    for mask in range(16):
        for v in range(4):
            put_img("mnt_%d_%d" % (mask, v), make_mountain_tile(mask, v, 5000 + mask * 17 + v))
    # 大型海面波浪、真实河流与连绵山脉改用 tools/make_nature_art.py 离线生成
    # （旧 water8 / mountain_massif / mountain_range / mountain_ridge 素材已移除）
    for k, v in make_weather_assets().items():
        put_img(k, v)
    put_img("ui_btn_gold", make_ui_button(True))
    put_img("ui_btn_dark", make_ui_button(False))
    put_img("start_bg", make_start_bg(made))

    make_variants()

    # 生成高清自然素材（海/河/山）与山体精细碰撞掩码
    try:
        import sys as _sys, os as _os
        _sys.path.insert(0, _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "nature"))
        import make_nature_art
        make_nature_art.main()
    except Exception as _e:
        print("nature art generation skipped:", _e)

    # 高分辨率生物建模 + 建筑（覆盖同名 PNG，更多像素）
    try:
        import art_hi
        art_hi.main()
    except Exception as _e:
        print("art_hi generation skipped:", _e)

    # 预览：把所有素材按类别贴到一张大图上，放大 3 倍方便检查
    scale = 3
    pad = 8
    items = [(k, made[k]) for k in made if max(made[k].size) <= 200] + [("tile_" + k, v) for k, v in tiles.items()]
    maxw = 1400
    x = y = pad
    row_h = 0
    placed = []
    for name, im in items:
        w = im.width * scale
        h = im.height * scale
        if x + w + pad > maxw:
            x = pad
            y += row_h + pad
            row_h = 0
        placed.append((name, im, x, y))
        x += w + pad
        row_h = max(row_h, h)
    sheet = Image.new("RGBA", (maxw, y + row_h + pad), (36, 40, 46, 255))
    for name, im, px, py in placed:
        big = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
        sheet.alpha_composite(big, (px, py))
    sheet.save(os.path.join(PREV, "sheet.png"))

    # 每类单独预览
    groups = {
        "units": [n for n in made if n.startswith(("zombie", "villager", "soldier", "corpse"))],
        "buildings": ["townhall", "tower", "barracks", "house", "farm", "graveyard",
                      "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
                      "lumber_camp", "quarry", "barricade", "brazier", "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier"],
        "decor": ["tree_big", "tree_small", "bush", "rock", "stump", "bones"],
        "misc": ["arrow", "acid_a", "acid_b", "flag", "coin", "wood", "hammer", "blood_red", "blood_green", "smoke", "spark"],
    }
    for gname, names in groups.items():
        names = [n for n in names if n in made]
        sc = 6 if gname == "units" else 4
        w = max(made[n].width for n in names) * sc + 16
        h = sum(made[n].height * sc + 8 for n in names) + 8
        if gname == "units":
            cols = 4
            rows = (len(names) + cols - 1) // cols
            cw = max(made[n].width for n in names) * sc + 12
            ch = max(made[n].height for n in names) * sc + 12
            sh = Image.new("RGBA", (cols * cw + 8, rows * ch + 8), (60, 100, 60, 255))
            for i, n in enumerate(names):
                im = made[n].resize((made[n].width * sc, made[n].height * sc), Image.NEAREST)
                sh.alpha_composite(im, (8 + (i % cols) * cw, 8 + (i // cols) * ch))
            sh.save(os.path.join(PREV, "group_%s.png" % gname))
        else:
            targetw = 1100
            sh = Image.new("RGBA", (targetw, 1400), (60, 100, 60, 255))
            yy = 8
            xx = 8
            rowmax = 0
            for n in names:
                im = made[n]
                big = im.resize((im.width * sc, im.height * sc), Image.NEAREST)
                if xx + big.width + 8 > targetw:
                    xx = 8
                    yy += rowmax + 8
                    rowmax = 0
                sh.alpha_composite(big, (xx, yy))
                xx += big.width + 10
                rowmax = max(rowmax, big.height)
            sh = sh.crop((0, 0, targetw, yy + rowmax + 8))
            sh.save(os.path.join(PREV, "group_%s.png" % gname))

    if "start_bg" in made:
        made["start_bg"].resize((800, 450), Image.LANCZOS).save(os.path.join(PREV, "start_bg.png"))
    # 山体自动拼接预览
    try:
        prev = Image.new("RGBA", (48 * 10, 48 * 7), (70, 112, 62, 255))
        rocks = set((c, r) for r in range(1, 6) for c in range(1, 9)
                    if not (r == 1 and c in (1, 8)) and not (r == 5 and c in (4, 5)))
        for r in range(7):
            for c in range(10):
                if (c, r) in rocks:
                    mask = (1 if (c, r - 1) in rocks else 0) | (2 if (c + 1, r) in rocks else 0) | \
                           (4 if (c, r + 1) in rocks else 0) | (8 if (c - 1, r) in rocks else 0)
                    im = made["mnt_%d_%d" % (mask, (c * 7 + r * 3) % 4)]
                else:
                    im = made.get("tile_grass_hi_%d" % ((c * 3 + r) % 5)) or made.get("tile_grass_0")
                prev.alpha_composite(im, (c * 48, r * 48))
        prev.save(os.path.join(PREV, "mountain_autotile.png"))
    except Exception:
        pass
    # 生成启动图标：32x32 像素画，放大 6 倍 = 192
    ic = make_icon()
    for d, px in (("mipmap-hdpi", 72), ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)):
        ic.resize((px, px), Image.NEAREST).save(os.path.join(ROOT, "res", d, "ic_launcher.png"))
    ic.resize((192, 192), Image.NEAREST).save(os.path.join(PREV, "icon.png"))
    print("OK sprites:", len(made), "tiles:", len(tiles))


if __name__ == "__main__":
    main()
