# -*- coding: utf-8 -*-
"""从山脉 PNG 的 alpha 生成 Java 精细碰撞掩码（8x8 子格/格，10x8 格范围）。"""
import os
import numpy as np
from PIL import Image

VARIANTS = 5
RANGE_W = 10
RANGE_H = 8
SUB = 8
FINE_W = RANGE_W * SUB
FINE_H = RANGE_H * SUB

def main():
    root = os.path.join(os.path.dirname(__file__), "..", "..")
    hexes = []
    for v in range(VARIANTS):
        path = os.path.join(root, "assets", "sprites", "mountain_range_hi_%d.png" % v)
        im = Image.open(path).convert("RGBA")
        a = np.array(im)[..., 3].astype(np.float32)
        H, W = a.shape
        bits = np.zeros((FINE_H, FINE_W), dtype=np.uint8)
        for fy in range(FINE_H):
            py = int((fy + 0.5) * H / FINE_H)
            for fx in range(FINE_W):
                px = int((fx + 0.5) * W / FINE_W)
                # any solid pixel in the sub-cell blocks movement
                py0 = int(fy * H / FINE_H); py1 = int((fy + 1) * H / FINE_H)
                px0 = int(fx * W / FINE_W); px1 = int((fx + 1) * W / FINE_W)
                patch = a[max(0, py0):min(H, py1), max(0, px0):min(W, px1)]
                if patch.size and np.mean(patch > 105) > 0.16:
                    bits[fy, fx] = 1
        packed = np.packbits(bits.reshape(-1), bitorder="little")
        hexes.append(packed.tobytes().hex())
        print("variant", v, "blocked subcells", int(bits.sum()), "/", FINE_W * FINE_H)
    out = os.path.join(root, "src", "com", "zqy", "zombieempire", "MountainMasks.java")
    lines = []
    lines.append("package com.zqy.zombieempire;")
    lines.append("")
    lines.append("/** 山体素材的精细碰撞掩码（由 tools/nature/gen_masks.py 自动生成，请勿手改）。 */")
    lines.append("public final class MountainMasks {")
    lines.append("    public static final int VARIANTS = %d;" % VARIANTS)
    lines.append("    public static final int RANGE_W_TILES = %d;" % RANGE_W)
    lines.append("    public static final int RANGE_H_TILES = %d;" % RANGE_H)
    lines.append("    public static final int SUB_PER_TILE = %d;" % SUB)
    lines.append("    public static final int FINE_W = %d;" % FINE_W)
    lines.append("    public static final int FINE_H = %d;" % FINE_H)
    lines.append("    private static final String[] HEX = {")
    for h in hexes:
        lines.append('        "%s",' % h)
    lines.append("    };")
    lines.append("    private static final byte[][] MASKS = new byte[VARIANTS][];")
    lines.append("")
    lines.append("    static {")
    lines.append("        for (int v = 0; v < VARIANTS; v++) MASKS[v] = decode(HEX[v]);")
    lines.append("    }")
    lines.append("")
    lines.append("    private static byte[] decode(String s) {")
    lines.append("        byte[] out = new byte[s.length() / 2];")
    lines.append("        for (int i = 0; i < out.length; i++) {")
    lines.append("            int hi = Character.digit(s.charAt(i * 2), 16);")
    lines.append("            int lo = Character.digit(s.charAt(i * 2 + 1), 16);")
    lines.append("            out[i] = (byte) ((hi << 4) | lo);")
    lines.append("        }")
    lines.append("        return out;")
    lines.append("    }")
    lines.append("")
    lines.append("    private MountainMasks() {}")
    lines.append("")
    lines.append("    /** 山体局部精细格（8 子格/格）是否不可通行。flip 表示素材水平翻转。 */")
    lines.append("    public static boolean blocked(int variant, int fineX, int fineY, boolean flip) {")
    lines.append("        if (variant < 0 || variant >= VARIANTS) return false;")
    lines.append("        if (fineX < 0 || fineY < 0 || fineX >= FINE_W || fineY >= FINE_H) return false;")
    lines.append("        int fx = flip ? (FINE_W - 1 - fineX) : fineX;")
    lines.append("        int idx = fineY * FINE_W + fx;")
    lines.append("        byte[] m = MASKS[variant];")
    lines.append("        return ((m[idx >> 3] & 0xFF) >>> (idx & 7) & 1) != 0;")
    lines.append("    }")
    lines.append("")
    lines.append("    /** 整格内是否没有任何山体（用于放置校验时快速跳过）。 */")
    lines.append("    public static boolean tileEmpty(int variant, int tileX, int tileY, boolean flip) {")
    lines.append("        if (variant < 0 || variant >= VARIANTS) return true;")
    lines.append("        if (tileX < 0 || tileY < 0 || tileX >= RANGE_W_TILES || tileY >= RANGE_H_TILES) return true;")
    lines.append("        for (int sy = 0; sy < SUB_PER_TILE; sy++) for (int sx = 0; sx < SUB_PER_TILE; sx++) {")
    lines.append("            if (blocked(variant, tileX * SUB_PER_TILE + sx, tileY * SUB_PER_TILE + sy, flip)) return false;")
    lines.append("        }")
    lines.append("        return true;")
    lines.append("    }")
    lines.append("")
    lines.append("    /** 格中心（正好落在中心子格）是否被山体覆盖。 */")
    lines.append("    public static boolean tileCenterBlocked(int variant, int tileX, int tileY, boolean flip) {")
    lines.append("        if (variant < 0 || variant >= VARIANTS) return false;")
    lines.append("        if (tileX < 0 || tileY < 0 || tileX >= RANGE_W_TILES || tileY >= RANGE_H_TILES) return false;")
    lines.append("        return blocked(variant, tileX * SUB_PER_TILE + 4, tileY * SUB_PER_TILE + 4, flip);")
    lines.append("    }")
    lines.append("}")
    open(out, "w").write("\n".join(lines) + "\n")
    print("wrote", out, os.path.getsize(out), "bytes")

if __name__ == "__main__":
    main()
