# -*- coding: utf-8 -*-
"""高分辨率像素美术生成器：生物与建筑（更多像素、更细建模）。
运行时直接覆盖 assets/sprites/ 下的同名 PNG，由 GameView 按世界尺寸绘制。
"""
import os, math, random
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
OUT = os.path.join(ROOT, "assets", "sprites")

# ---- 调色板 ----
O = (24, 18, 20, 255)        # 描边
SKIN = (230, 180, 140, 255)
SKIN_S = (194, 146, 108, 255)
SKIN_H = (244, 204, 168, 255)
HAIR = (66, 46, 32, 255)
HAIR_S = (44, 30, 22, 255)
WOOD = (150, 104, 58, 255)
WOOD_S = (112, 76, 42, 255)
WOOD_D = (74, 50, 28, 255)
WOOD_H = (182, 136, 82, 255)
STONE = (152, 156, 162, 255)
STONE_S = (116, 120, 128, 255)
STONE_H = (196, 200, 206, 255)
PLASTER = (214, 199, 168, 255)
PLASTER_S = (184, 170, 140, 255)
ROOF = (168, 62, 48, 255)
ROOF_S = (126, 44, 36, 255)
ROOF_H = (206, 96, 72, 255)
THATCH = (206, 168, 74, 255)
THATCH_S = (168, 132, 52, 255)
THATCH_H = (232, 198, 108, 255)
DOOR = (96, 58, 34, 255)
DOOR_H = (134, 86, 48, 255)
DOOR_S = (66, 40, 24, 255)
WIN = (255, 216, 130, 255)
WIN_S = (190, 150, 70, 255)
METAL = (90, 96, 104, 255)
METAL_H = (140, 146, 152, 255)
METAL_S = (58, 62, 70, 255)
IRON = (72, 76, 84, 255)
CLOTH_BLUE = (74, 122, 168, 255)
CLOTH_BLUE_S = (47, 79, 110, 255)
CLOTH_BLUE_H = (108, 158, 200, 255)
CLOTH_RED = (150, 52, 44, 255)
CLOTH_RED_S = (108, 36, 32, 255)
CLOTH_TAN = (166, 128, 74, 255)
CLOTH_TAN_S = (126, 94, 52, 255)
CLOTH_GREEN = (92, 138, 60, 255)
CLOTH_GREEN_S = (62, 98, 40, 255)
LEATHER = (122, 74, 58, 255)
LEATHER_S = (88, 52, 40, 255)
FUR = (134, 106, 82, 255)
FUR_S = (98, 76, 58, 255)
FUR_H = (168, 138, 108, 255)
ZOMBIE_SKIN = (108, 150, 66, 255)
ZOMBIE_SKIN_S = (70, 104, 40, 255)
ZOMBIE_SKIN_H = (156, 194, 96, 255)
ZOMBIE_EYE = (240, 228, 92, 255)
BONE = (206, 196, 172, 255)
BONE_S = (150, 142, 122, 255)
BLOOD = (150, 40, 36, 255)
BLOOD_S = (104, 26, 24, 255)
FIRE = (244, 160, 50, 255)
FIRE_H = (255, 224, 120, 255)
FIRE_S = (208, 90, 30, 255)
WATER = (90, 170, 180, 255)
WATER_S = (50, 120, 140, 255)
GREEN = (92, 138, 60, 255)
GREEN_S = (60, 96, 40, 255)
GREEN_H = (128, 170, 82, 255)
SAND = (206, 184, 132, 255)
SAND_S = (176, 152, 100, 255)
SNOW = (238, 240, 240, 255)
SNOW_S = (200, 206, 210, 255)


class C:
    """像素画布：rgba 是逐像素数组。"""
    def __init__(self, w, h):
        self.w = w
        self.h = h
        self.a = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def px(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.a[y][x] = c

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.px(x, y, c)

    def hline(self, x0, x1, y, c):
        for x in range(x0, x1 + 1):
            self.px(x, y, c)

    def vline(self, x, y0, y1, c):
        for y in range(y0, y1 + 1):
            self.px(x, y, c)

    def frame(self, x0, y0, x1, y1, c):
        self.hline(x0, x1, y0, c); self.hline(x0, x1, y1, c)
        self.vline(x0, y0, y1, c); self.vline(x1, y0, y1, c)

    def tri(self, p0, p1, p2, c):
        # 填充三角形（顶点 y 升序，扫描线）
        pts = sorted([p0, p1, p2], key=lambda p: p[1])
        (x0, y0), (x1, y1), (x2, y2) = pts
        if y2 <= y0:
            return
        for y in range(max(0, y0), min(self.h, y2 + 1)):
            # 计算两条边在 y 处的 x
            def edge_x(a, b, y):
                (ax, ay), (bx, by) = a, b
                if by == ay:
                    return ax
                t = (y - ay) / float(by - ay)
                return ax + (bx - ax) * t
            xa = edge_x((x0, y0), (x2, y2), y)
            if y < y1:
                xb = edge_x((x0, y0), (x1, y1), y)
            else:
                xb = edge_x((x1, y1), (x2, y2), y)
            xs, xe = sorted([int(round(xa)), int(round(xb))])
            for x in range(xs, xe + 1):
                self.px(x, y, c)

    def outline_region(self, c=O):
        """给不透明像素描一圈边。"""
        o = set()
        for y in range(self.h):
            for x in range(self.w):
                if self.a[y][x][3] == 0:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < self.w and 0 <= ny < self.h and self.a[ny][nx][3] == 0:
                        o.add((x, y)); break
        for x, y in o:
            self.px(x, y, c)

    def to_image(self):
        img = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
        px = img.load()
        for y in range(self.h):
            for x in range(self.w):
                px[x, y] = self.a[y][x]
        return img


def save(name, c):
    c.to_image().save(os.path.join(OUT, name + ".png"))
    return name


def _shade(c, base, hi, lo):
    return hi, base, lo


# =====================================================================
# 建筑
# =====================================================================
def building(w, h, wall, roof, wall_tex="brick", door=True, windows=0, chimney=False, roof_style="gable"):
    """按 w×h（= B_SPRITE_W×B_SPRITE_H 的 2 倍）画一座比例协调的建筑。"""
    c = C(w, h)
    wall0, wall1, wall2 = wall
    roof0, roof1, roof2 = roof
    x0 = max(2, int(w * 0.05)); x1 = w - x0 - 1
    ground = h - 2
    foot = max(2, int(h * 0.05))
    wall_h = int(h * 0.34)
    wall_top = ground - wall_h
    wx0 = x0 + max(1, int(w * 0.06)); wx1 = x1 - max(1, int(w * 0.06))
    # 地基
    c.rect(x0, ground - foot + 1, x1, ground, STONE_S)
    c.rect(x0, ground - foot, x1, ground - foot + 1, STONE)
    # 墙
    c.rect(wx0, wall_top, wx1, ground - foot + 1, wall0)
    if wall_tex == "brick":
        bh = max(3, wall_h // 5)
        for by in range(wall_top + bh, ground - foot + 1, bh):
            c.hline(wx0, wx1, by, wall2)
            for bx in range(wx0 + bh // 2, wx1, bh * 2):
                c.vline(bx, by, min(by + bh - 1, ground - foot), wall2)
    elif wall_tex == "plank":
        for by in range(wall_top + 2, ground - foot + 1, 3):
            c.hline(wx0, wx1, by, wall2)
    for yy in range(wall_top, min(wall_top + 3, ground - foot + 1)):
        c.hline(wx0, wx1, yy, wall1)
    c.hline(wx0, wx1, wall_top - 1, STONE_S)  # 屋檐阴影
    # 屋顶
    if roof_style == "gable":
        peak_x = w // 2
        roof_h = int(h * 0.30)
        peak_y = wall_top - roof_h
        c.tri((peak_x, peak_y), (wx0 - 2, wall_top), (wx1 + 2, wall_top), roof0)
        c.tri((peak_x, peak_y), (wx0 - 2, wall_top), (peak_x, wall_top), roof1)
        for ry in range(wall_top - 3, peak_y, -3):
            xl = wx0 - 2 + (wall_top - ry) * (peak_x - wx0 + 2) // max(1, wall_top - peak_y)
            xr = wx1 + 2 - (wall_top - ry) * (wx1 + 2 - peak_x) // max(1, wall_top - peak_y)
            c.hline(xl, xr, ry, roof2)
    elif roof_style == "thatch":
        peak_x = w // 2
        roof_h = int(h * 0.34)
        peak_y = wall_top - roof_h
        c.tri((peak_x, peak_y), (wx0 - 3, wall_top + 2), (wx1 + 3, wall_top + 2), roof0)
        c.tri((peak_x, peak_y), (wx0 - 3, wall_top + 2), (peak_x, wall_top + 2), roof1)
        for ry in range(wall_top - 1, peak_y, -2):
            xl = wx0 - 3 + (wall_top - ry) * (peak_x - wx0 + 3) // max(1, wall_top - peak_y)
            xr = wx1 + 3 - (wall_top - ry) * (wx1 + 3 - peak_x) // max(1, wall_top - peak_y)
            c.hline(xl, xr, ry, roof2)
    else:  # flat
        rr = int(h * 0.05)
        c.rect(wx0 - 2, wall_top - rr, wx1 + 2, wall_top, roof0)
        c.hline(wx0 - 2, wx1 + 2, wall_top - rr, roof1)
    # 门
    if door:
        dw = max(4, int(w * 0.09)); dh = int(wall_h * 0.55)
        dx = (w - dw) // 2
        c.rect(dx, ground - foot - dh, dx + dw - 1, ground - foot, DOOR)
        c.rect(dx, ground - foot - dh, dx + dw - 1, ground - foot - dh + 1, DOOR_H)
        c.rect(dx + 1, ground - foot - dh + 2, dx + 1, ground - foot - 1, DOOR_S)
    # 窗
    if windows > 0:
        ww = max(4, int(w * 0.07)); wh = max(4, int(w * 0.07))
        gap = int(w * 0.12)
        for k in range(windows):
            wx_ = (w - ww) // 2 + (k - (windows - 1) / 2.0) * (ww + gap)
            wx_ = int(wx_)
            wy_ = wall_top + int(wall_h * 0.22)
            if wx_ > wx0 and wx_ + ww - 1 < wx1:
                c.rect(wx_, wy_, wx_ + ww - 1, wy_ + wh - 1, WIN)
                c.rect(wx_ + 1, wy_ + 1, wx_ + ww - 2, wy_ + wh - 2, WIN_S)
                c.px(wx_ + ww // 2, wy_ + 1, WIN); c.px(wx_ + ww // 2, wy_ + wh - 2, WIN)
                c.px(wx_ + 1, wy_ + wh // 2, WIN); c.px(wx_ + ww - 2, wy_ + wh // 2, WIN)
    # 烟囱
    if chimney:
        chw = max(3, int(w * 0.05)); chh = int(h * 0.14)
        chx = wx0 + int(w * 0.14)
        c.rect(chx, wall_top - chh, chx + chw, wall_top - 1, wall0)
        c.hline(chx, chx + chw, wall_top - chh, wall2)
    c.outline_region()
    return c


def make_buildings():
    # w/h 严格取 B_SPRITE_W×B_SPRITE_H 的 2 倍，保持碰撞/贴图宽高比一致
    b = lambda name, w, h, wall, roof, **kw: save(name, building(w, h, wall, roof, **kw))
    b("townhall", 192, 192, (PLASTER, PLASTER_S, (184, 170, 140, 255)), (ROOF, ROOF_H, ROOF_S),
      wall_tex="brick", windows=2, chimney=True, roof_style="gable")
    b("tower", 112, 168, (STONE, STONE_S, (116, 120, 128, 255)), (ROOF, ROOF_H, ROOF_S),
      wall_tex="brick", windows=2, roof_style="flat")
    b("barracks", 152, 144, (WOOD, WOOD_S, WOOD_D), (ROOF, ROOF_H, ROOF_S),
      wall_tex="plank", windows=2, roof_style="gable")
    b("house", 120, 116, (PLASTER, PLASTER_S, (184, 170, 140, 255)), (ROOF, ROOF_H, ROOF_S),
      wall_tex="brick", windows=2, chimney=True, roof_style="gable")
    b("farm", 168, 112, (WOOD, WOOD_S, WOOD_D), (THATCH, THATCH_H, THATCH_S),
      wall_tex="plank", windows=2, roof_style="thatch")
    b("graveyard", 120, 100, (STONE, STONE_S, (116, 120, 128, 255)), (STONE, STONE_H, STONE_S),
      wall_tex="brick", roof_style="flat")
    b("lumber_camp", 120, 100, (WOOD, WOOD_S, WOOD_D), (THATCH, THATCH_H, THATCH_S),
      wall_tex="plank", windows=2, roof_style="thatch")
    b("quarry", 128, 108, (STONE, STONE_S, (116, 120, 128, 255)), (STONE, STONE_H, STONE_S),
      wall_tex="brick", windows=1, roof_style="flat")
    b("barricade", 88, 68, (WOOD, WOOD_S, WOOD_D), (WOOD, WOOD_H, WOOD_S),
      wall_tex="plank", door=False, roof_style="flat")
    b("brazier", 80, 84, (METAL, METAL_S, (58, 62, 70, 255)), (METAL, METAL_H, METAL_S),
      door=False, roof_style="flat")
    b("ranch", 136, 108, (WOOD, WOOD_S, WOOD_D), (THATCH, THATCH_H, THATCH_S),
      wall_tex="plank", windows=2, roof_style="thatch")
    b("hunter_lodge", 112, 96, (WOOD, WOOD_S, WOOD_D), (ROOF, ROOF_H, ROOF_S),
      wall_tex="plank", windows=1, roof_style="gable")
    b("dock", 104, 88, (WOOD, WOOD_S, WOOD_D), (WOOD, WOOD_H, WOOD_S),
      wall_tex="plank", door=False, roof_style="flat")
    b("academy", 116, 116, (PLASTER, PLASTER_S, (184, 170, 140, 255)), (ROOF, ROOF_H, ROOF_S),
      wall_tex="brick", windows=2, chimney=True, roof_style="gable")
    # 帆船
    c = C(120, 96)
    c.rect(10, 70, 104, 92, WOOD_S)
    c.rect(10, 70, 104, 74, WOOD)
    c.rect(58, 18, 60, 70, WOOD_D)
    c.tri((60, 18), (60, 60), (110, 60), (220, 226, 232, 255))
    c.rect(30, 46, 52, 60, WOOD_D)
    c.tri((30, 46), (30, 58), (4, 58), (220, 226, 232, 255))
    c.outline_region()
    save("ship", c)
    # 僵尸图腾
    c = C(72, 120)
    c.rect(26, 70, 46, 118, STONE_S)
    c.rect(28, 66, 44, 118, STONE)
    c.rect(18, 30, 54, 70, STONE)
    c.rect(20, 26, 52, 70, STONE_H)
    c.rect(28, 40, 44, 44, (30, 26, 22, 255))
    c.rect(32, 52, 40, 56, (30, 26, 22, 255))
    c.outline_region()
    save("zombie_totem", c)


# =====================================================================
# 生物（人类 / 僵尸 / 动物）
# =====================================================================
def _humanoid(w, h, skin, skin_s, hair, shirt, shirt_s, pants, pants_s, boots, hat, weapon, frame, zombie=False):
    c = C(w, h)
    cx = w // 2
    leg_h = h // 3
    torso_top = h - leg_h - h // 3
    head_r = h // 8
    # 腿
    leg_off = 2 if frame == 0 else -2
    c.rect(cx - 7 + (leg_off if frame == 0 else 0), h - leg_h, cx - 1, h - 1, pants)
    c.rect(cx + 1, h - leg_h, cx + 7 - (leg_off if frame == 0 else 0), h - 1, pants)
    c.rect(cx - 7 + (leg_off if frame == 0 else 0), h - 4, cx - 1, h - 1, boots)
    c.rect(cx + 1, h - 4, cx + 7 - (leg_off if frame == 0 else 0), h - 1, boots)
    # 躯干
    c.rect(cx - 8, torso_top, cx + 8, h - leg_h - 2, shirt)
    c.rect(cx - 8, torso_top, cx + 8, torso_top + 2, shirt_s)
    # 手臂
    if weapon is None:
        arm_off = 3 if frame == 0 else -3
        c.rect(cx - 11, torso_top + 2, cx - 8, torso_top + h // 4 + arm_off, skin)
        c.rect(cx + 8, torso_top + 2, cx + 11, torso_top + h // 4 - arm_off, skin)
        c.rect(cx - 11, torso_top + h // 4 + arm_off - 2, cx - 8, torso_top + h // 4 + arm_off, skin_s)
        c.rect(cx + 8, torso_top + h // 4 - arm_off - 2, cx + 11, torso_top + h // 4 - arm_off, skin_s)
    else:
        # 拿武器的右手
        c.rect(cx - 11, torso_top + 2, cx - 8, torso_top + h // 4, skin)
        c.rect(cx + 8, torso_top + 2, cx + 11, torso_top + h // 4, skin)
        c.rect(cx + 8, torso_top + 2, cx + 13, torso_top + 5, skin)  # 伸出的手
        _draw_weapon(c, cx + 13, torso_top + 2, weapon)
    # 头
    cy = torso_top - head_r
    c.rect(cx - head_r, cy - head_r, cx + head_r, cy + head_r, skin)
    c.rect(cx - head_r, cy + head_r - 2, cx + head_r, cy + head_r, skin_s)  # 下巴阴影
    # 头发
    c.rect(cx - head_r, cy - head_r, cx + head_r, cy - head_r + head_r // 2, hair)
    if hat:
        c.rect(cx - head_r - 1, cy - head_r - 3, cx + head_r + 1, cy - head_r + 1, hat)
    # 眼睛
    c.px(cx - 3, cy - 1, (30, 24, 22, 255))
    c.px(cx + 3, cy - 1, (30, 24, 22, 255))
    c.outline_region()
    return c


def _draw_weapon(c, x, y, kind):
    if kind == "stone":
        c.rect(x, y - 8, x + 1, y, WOOD_D)               # 木棍
        c.rect(x - 3, y - 11, x + 3, y - 6, STONE)      # 尖石
    elif kind == "spear":
        c.rect(x, y - 16, x + 1, y, WOOD_D)
        c.tri((x, y - 16), (x + 1, y - 16), (x, y - 21), STONE)
    elif kind == "bronze":
        c.rect(x - 1, y - 10, x, y, WOOD_D)
        c.rect(x - 3, y - 14, x + 2, y - 8, (200, 150, 70, 255))
    elif kind == "iron":
        c.rect(x - 1, y - 12, x, y, WOOD_D)
        c.rect(x - 3, y - 16, x + 2, y - 9, IRON)
    elif kind == "bow":
        c.rect(x, y - 12, x + 1, y + 2, WOOD_S)
    elif kind == "hoe":
        c.rect(x, y - 10, x + 1, y, WOOD_D)
        c.rect(x - 4, y - 12, x + 4, y - 9, IRON)


def make_creatures():
    # 村民 4 变体
    vskin = [SKIN, (216, 158, 120, 255), (170, 118, 88, 255), (238, 196, 160, 255)]
    vhair = [HAIR, (52, 34, 22, 255), (120, 84, 44, 255), (40, 36, 40, 255)]
    vshirt = [(CLOTH_BLUE, CLOTH_BLUE_S), (CLOTH_RED, CLOTH_RED_S), (CLOTH_TAN, CLOTH_TAN_S), (CLOTH_GREEN, CLOTH_GREEN_S)]
    for v in range(4):
        for fr in range(2):
            save("villager_%d_%s" % (v, "a" if fr == 0 else "b"),
                 _humanoid(48, 64, vskin[v], SKIN_S, vhair[v], vshirt[v][0], vshirt[v][1],
                           (90, 70, 52, 255), (60, 46, 34, 255), (46, 33, 24, 255), None, "hoe" if fr == 0 else None, fr))
    # 士兵 4 时代 × 4 变体
    era_gear = [
        ("soldier_e0_stone", "stone", LEATHER, LEATHER_S, (150, 120, 80, 255)),
        ("soldier_e0", "spear", LEATHER, LEATHER_S, (150, 120, 80, 255)),
        ("soldier_e1", "spear", CLOTH_TAN, CLOTH_TAN_S, (170, 160, 140, 255)),
        ("soldier_e2", "bronze", METAL, METAL_S, (180, 150, 90, 255)),
        ("soldier_e3", "iron", METAL, METAL_S, (120, 122, 128, 255)),
    ]
    for era in range(5):
        base, weapon, shirt, shirt_s, armor = era_gear[era]
        for v in range(4):
            for fr in range(2):
                c = _humanoid(48, 64, vskin[v], SKIN_S, vhair[v], shirt, shirt_s,
                              (70, 70, 76, 255), (48, 48, 54, 255), (40, 36, 42, 255), (110, 96, 60, 255), weapon, fr)
                # 护甲片
                if era >= 4:
                    c.rect(18, 28, 30, 38, armor)
                save("%s_v%d_%s" % (base, v, "a" if fr == 0 else "b"), c)
    # 科研人员 4 时代
    scholar_hat = [(90, 70, 46, 255), (120, 96, 60, 255), (150, 130, 90, 255), (70, 70, 80, 255)]
    scholar_robe = [(150, 120, 80, 255), (120, 130, 140, 255), (150, 140, 120, 255), (90, 96, 120, 255)]
    for era in range(4):
        for fr in range(2):
            save("scholar_e%d_%s" % (era, "a" if fr == 0 else "b"),
                 _humanoid(48, 64, SKIN, SKIN_S, (80, 70, 60, 255), scholar_robe[era], (60, 56, 50, 255),
                           scholar_robe[era], (60, 56, 50, 255), (50, 44, 40, 255), scholar_hat[era], None, fr))
    # 猎人
    for fr in range(2):
        save("hunter_0_%s" % ("a" if fr == 0 else "b"),
             _humanoid(48, 64, SKIN, SKIN_S, (60, 44, 30, 255), (120, 96, 70, 255), (88, 68, 50, 255),
                       (90, 70, 52, 255), (60, 46, 34, 255), (46, 33, 24, 255), None, "bow", fr))
    # 僵尸
    for zv in range(3):
        tone = [(ZOMBIE_SKIN, ZOMBIE_SKIN_S, ZOMBIE_SKIN_H),
                ((94, 134, 120, 255), (60, 90, 80, 255), (130, 168, 148, 255)),
                ((130, 104, 90, 255), (90, 70, 60, 255), (160, 134, 116, 255))][zv]
        for fr in range(2):
            save("zombie_walker_v%d_%s" % (zv, "a" if fr == 0 else "b"),
                 _zombie(48, 64, tone, fr, "walker"))
            save("zombie_runner_v%d_%s" % (zv, "a" if fr == 0 else "b"),
                 _zombie(48, 64, tone, fr, "runner"))
        save("zombie_brute_v%d" % zv, _zombie(72, 96, tone, 0, "brute"))
        save("zombie_spitter_v%d" % zv, _zombie(48, 64, tone, 0, "spitter"))
    # 尸体
    save("corpse_human", _corpse(48, 32, SKIN, CLOTH_BLUE))
    save("corpse_zombie", _corpse(48, 32, ZOMBIE_SKIN, (80, 90, 70, 255)))
    # 动物
    make_animals()


def _zombie(w, h, tone, frame, kind):
    c = C(w, h)
    cx = w // 2
    skin, skin_s, skin_h = tone
    leg_h = h // 3
    torso_top = h - leg_h - h // 3
    head_r = h // 8
    bulk = 4 if kind == "brute" else 0
    # 腿
    off = 3 if frame == 0 else -3
    c.rect(cx - 7 - bulk, h - leg_h, cx - 1 - bulk, h - 1, (60, 66, 40, 255))
    c.rect(cx + 1 + bulk, h - leg_h, cx + 7 + bulk + (off if frame == 0 else 0), h - 1, (60, 66, 40, 255))
    c.rect(cx + 1 + bulk, h - leg_h, cx + 7 + bulk - (off if frame == 0 else 0), h - 1, (44, 48, 30, 255))
    # 躯干
    c.rect(cx - 8 - bulk, torso_top, cx + 8 + bulk, h - leg_h - 2, skin)
    c.rect(cx - 8 - bulk, torso_top, cx + 8 + bulk, torso_top + 2, skin_s)
    # 破衣
    c.rect(cx - 6 - bulk, torso_top + 3, cx - 2, torso_top + h // 6, (84, 96, 118, 255))
    c.rect(cx + 2 + bulk, torso_top + 3, cx + 6 + bulk, torso_top + h // 6, (84, 96, 118, 255))
    # 手臂（僵尸前伸）
    arm_y = torso_top + h // 5
    c.rect(cx - 13 - bulk, torso_top + 2, cx - 8 - bulk, arm_y, skin)
    c.rect(cx + 8 + bulk, torso_top + 2, cx + 13 + bulk, arm_y, skin)
    c.rect(cx - 14 - bulk, arm_y - 2, cx - 9 - bulk, arm_y, skin_s)
    c.rect(cx + 9 + bulk, arm_y - 2, cx + 14 + bulk, arm_y, skin_s)
    # 头
    cy = torso_top - head_r
    c.rect(cx - head_r, cy - head_r, cx + head_r, cy + head_r, skin)
    c.rect(cx - head_r, cy - head_r, cx + head_r, cy - head_r + 1, skin_h)
    # 眼
    c.px(cx - 3, cy - 1, ZOMBIE_EYE); c.px(cx + 3, cy - 1, ZOMBIE_EYE)
    # 嘴/伤口
    c.rect(cx - 3, cy + head_r - 3, cx + 3, cy + head_r - 2, BLOOD_S)
    c.px(cx - head_r + 1, cy, BLOOD)
    # 露出骨头
    c.px(cx + head_r - 1, cy + 1, BONE)
    c.outline_region()
    return c


def _corpse(w, h, skin, cloth):
    c = C(w, h)
    c.rect(6, h - 12, w - 8, h - 2, cloth)          # 身体躺倒
    c.rect(6, h - 12, w - 8, h - 8, skin)           # 皮肤
    c.rect(12, h - 22, 24, h - 12, skin)            # 头
    c.rect(14, h - 22, 22, h - 16, HAIR)
    c.outline_region()
    return c


def make_animals():
    # 鹿
    c = C(72, 60)
    c.rect(20, 22, 50, 42, (150, 106, 70, 255))     # 身
    c.rect(20, 22, 50, 26, (180, 132, 88, 255))     # 身亮
    c.rect(44, 14, 56, 26, (150, 106, 70, 255))     # 颈
    c.rect(52, 6, 64, 16, (150, 106, 70, 255))      # 头
    c.rect(60, 2, 62, 6, HAIR); c.rect(63, 2, 65, 6, HAIR)  # 角
    for x in (24, 30, 42, 50):
        c.rect(x, 42, x + 2, 56, (120, 84, 54, 255))  # 腿
    c.px(58, 9, (30, 24, 22, 255))
    c.outline_region(); save("animal_deer", c)
    # 野猪
    c = C(64, 44)
    c.rect(14, 18, 48, 36, (88, 66, 48, 255))
    c.rect(14, 18, 48, 22, (110, 84, 60, 255))
    c.rect(42, 14, 54, 24, (88, 66, 48, 255))
    c.px(52, 17, (30, 24, 22, 255))
    c.rect(44, 20, 48, 24, (150, 120, 88, 255))     # 獠牙
    for x in (18, 26, 34, 42):
        c.rect(x, 36, x + 2, 42, (60, 46, 34, 255))
    c.outline_region(); save("animal_boar", c)
    # 野兔
    c = C(48, 36)
    c.rect(12, 18, 36, 30, (160, 140, 120, 255))
    c.rect(12, 18, 36, 22, (190, 168, 146, 255))
    c.rect(32, 12, 42, 20, (160, 140, 120, 255))
    c.rect(34, 6, 36, 12, (200, 180, 158, 255)); c.rect(38, 4, 40, 12, (200, 180, 158, 255))  # 耳
    for x in (16, 26, 34):
        c.rect(x, 30, x + 2, 34, (120, 104, 88, 255))
    c.px(38, 14, (30, 24, 22, 255))
    c.outline_region(); save("animal_rabbit", c)
    # 牛
    c = C(72, 56)
    c.rect(14, 20, 56, 44, (220, 224, 226, 255))
    c.rect(14, 20, 56, 26, (240, 240, 242, 255))
    c.rect(50, 12, 62, 24, (220, 224, 226, 255))
    c.rect(56, 6, 62, 14, (80, 76, 74, 255))
    c.rect(50, 8, 56, 20, (80, 76, 74, 255)); c.rect(62, 8, 66, 20, (80, 76, 74, 255))  # 角
    c.px(58, 16, (30, 24, 22, 255))
    for x in (18, 28, 40, 50):
        c.rect(x, 44, x + 3, 54, (160, 162, 166, 255))
    c.outline_region(); save("animal_cow", c)
    # 羊
    c = C(64, 48)
    c.rect(10, 20, 52, 42, (232, 230, 224, 255))
    for yy in range(20, 42, 4):
        for xx in range(10, 52, 6):
            c.rect(xx, yy, xx + 3, yy + 2, (248, 246, 240, 255))
    c.rect(46, 14, 56, 24, (120, 104, 92, 255))
    c.px(52, 17, (30, 24, 22, 255))
    for x in (14, 24, 34, 44):
        c.rect(x, 42, x + 2, 46, (120, 104, 92, 255))
    c.outline_region(); save("animal_sheep", c)
    # 鸡
    c = C(48, 40)
    c.rect(16, 18, 40, 32, (240, 240, 240, 255))
    c.rect(16, 18, 40, 22, (250, 250, 250, 255))
    c.rect(36, 12, 46, 20, (250, 200, 120, 255))
    c.rect(44, 14, 48, 18, (230, 150, 60, 255))     # 喙
    c.px(42, 15, (30, 24, 22, 255))
    c.rect(20, 32, 24, 38, (250, 200, 120, 255))    # 腿
    c.rect(30, 32, 34, 38, (250, 200, 120, 255))
    c.outline_region(); save("animal_chicken", c)


def make_ruins():
    """从新建筑生成废墟：压暗去色、塌顶、散落瓦砾、裂缝。"""
    import numpy as _np
    mapping = {
        "ruin_townhall": "townhall", "ruin_tower": "tower", "ruin_barracks": "barracks",
        "ruin_house": "house", "ruin_farm": "farm", "ruin_lumber": "lumber_camp",
        "ruin_quarry": "quarry", "ruin_barricade": "barricade", "ruin_brazier": "brazier",
        "ruin_ranch": "ranch", "ruin_hunter_lodge": "hunter_lodge", "ruin_dock": "dock",
        "ruin_academy": "academy",
    }
    for ruin, base in mapping.items():
        img = Image.open(os.path.join(OUT, base + ".png")).convert("RGBA")
        a = _np.array(img, dtype=_np.float32)
        rgb, alpha = a[..., :3], a[..., 3:4]
        # 去色 + 压暗
        gray = rgb.mean(axis=2, keepdims=True)
        rgb = rgb * 0.55 + gray * 0.35
        rgb = _np.clip(rgb * 0.82, 0, 255)
        # 塌顶：把顶部约 30% 变成锯齿缺口
        h = a.shape[0]
        top = int(h * 0.30)
        rng = _np.random.default_rng(hash(base) & 0xffffffff)
        for x in range(a.shape[1]):
            jag = int(rng.integers(0, max(1, int(h * 0.18))))
            rgb[:top + jag, x] = rgb[:top + jag, x] * 0.0
            alpha[:top + jag, x] = alpha[:top + jag, x] * 0.0
        # 裂缝
        for _ in range(4):
            x0 = int(rng.integers(a.shape[1] // 4, a.shape[1] * 3 // 4))
            y0 = int(h * 0.35)
            for k in range(int(h * 0.45)):
                y = y0 + k
                if y >= h: break
                x = x0 + int(rng.integers(-2, 3))
                if 0 <= x < a.shape[1] and alpha[y, x] > 40:
                    rgb[y, x] = (30, 26, 24)
                    alpha[y, x] = 255
        # 底部瓦砾
        for _ in range(int(a.shape[1] * 0.5)):
            x = int(rng.integers(2, a.shape[1] - 2))
            y = int(h - 2 - rng.integers(0, int(h * 0.10)))
            if 0 <= y < h:
                rgb[y, x] = (110, 104, 96)
                alpha[y, x] = 255
        out = _np.concatenate([rgb, alpha], axis=2)
        Image.fromarray(_np.clip(out, 0, 255).astype(_np.uint8), "RGBA").save(
            os.path.join(OUT, ruin + ".png"))
    print("ruins done")


def main():
    os.makedirs(OUT, exist_ok=True)
    make_buildings()
    make_creatures()
    make_ruins()
    print("art_hi done")


if __name__ == "__main__":
    main()
