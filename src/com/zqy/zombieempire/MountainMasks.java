package com.zqy.zombieempire;

/** 山体素材的精细碰撞掩码（由 tools/nature/gen_masks.py 自动生成，请勿手改）。 */
public final class MountainMasks {
    public static final int VARIANTS = 5;
    public static final int RANGE_W_TILES = 10;
    public static final int RANGE_H_TILES = 8;
    public static final int SUB_PER_TILE = 8;
    public static final int FINE_W = 80;
    public static final int FINE_H = 64;
    private static final String[] HEX = {
        "000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000002000000000000000000020000000000000000000700000000000000000007800000000000000000078000000000000000000f8000000000000000000fc000000000000000000fc010000000000000000fe010000000000000000fe030000000000000000fe030000000000000000fe030000000000000000ff030080000000000000ff0700e0000000000000ff0f00e0010000000080ff0f00f8010000000280ff1f00f8010000000780ff3f00f8030000800780ff3f00fc0300008007c0ffbf00fc070000800fc0ffff01fc070000c00fc0ffff03fe070000c0dfe0ffff03fe1f0000e0dfe9ffff07fe1f0000f0ffffffff07ff3f0000f0ffffffff07ff7f0000f8ffffffff8fff7f0000fcffffffff9fffff0000feffffffffdfffff0100feffffffffffffff0100ffffffffffffffff0180ffffffffffffffff0380ffffffffffffffff03c0ffffffffffffffff0ff0ffffffffffffffff0ff0ffffffffffffffff0ff0ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ff8ffffffffffffffff3ff8ffffffffffffffff1ff8ffdfb7ffdebfeafe0700000000000000000000",
        "00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000300000000000000000007000000000000000000070000000000000000000700000000000000008007000000000000000080070000000000000000c00f0000000000000000c00f0000000000000000c00f0000000000000000e01f0008000000000000f01f001c000000000000f03f001c000000000000f03f001c000000000000f87f001c000000000000f87f003e000000000000fc7f003e000000008000fcff003e00000000c000feff007f00000000c001feff00ff00000000e001feff80ff00000000e001ffff81ff00000000f003ffffc1ff00000000f003ffffc1ff01000000f08bffffe3ff03000000f89fffffe3ff07000000f8bffffffbff07300000fcfffffffbff07700000fcffffffffff0ff80000feffffffffff0ff80100feffffffffff3ffc0100ffffffffffff3ffc0100ffffffffffff7ffe0180fffffffffffffffe0380ffffffffffffffff03c0ffffffffffffffff07c0ffffffffffffffff07e0ffffffffffffffff07e0ffffffffffffffff07e0ffffffffffffffff07e0ffffffffffffffff07f0ffffffffffffffff0ff0ffffffffffffffff0ff8ffffffffffffffff0ff8ffffffffffffffff0ff8ffffffffffffffff0ff8ffffffffffffffff1ff8ffffffffffffffff1ffcffffffffffffffff1ffcffffffffffffffff1ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ff8ffffffffffffffff1ff8ffffffffffffffff1ff0dbfddefff97ffdff1f00000000000000000000",
        "00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000008000000000000000000180000000000000000003c0000000000000000003c0000000000000000003e0000000000000000003e0000000000000000007e0000000000000000007f000000000000000000ff010000000000800080ff010000000000c00080ff030000000000c00080ff030000000000e001c0ff070000000000e003c0ff070000000000f003c0ff070000000000f007e0ff0f0000000000f007e0ff1f0000000000f00ff0ff1f0000000000f00ff0ff3f8001000000f01ff8ff3fc001000000f81ff8ff7fe001000000f83ffcff7fe003000000f83ffeffffe007000000fc3fffffffe00f000000fcfffffffff11f000000fcfffffffff11f000000fefffffffff97f000000fefffffffffbff000001ffffffffffffff008083ffffffffffffff0080b3ffffffffffffff00c0f7ffffffffffffff00c0ffffffffffffffff01c0ffffffffffffffff01e0ffffffffffffffff03e0ffffffffffffffff03f0ffffffffffffffff03f0ffffffffffffffff03f0ffffffffffffffff0ff0ffffffffffffffff0ff0ffffffffffffffff1ff0ffffffffffffffff1ff0ffffffffffffffff1ff0ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff3ff8ffffffffffffffff3ff8ffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ff8ffffffffffffffff1f70ebf7fff79fff9faf1b00000000000000000000",
        "00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000040000000000000000000c0000000000000000000e0000000000000000000e0000000000000000000e0000000000000000000e0000000000000000001e0000000000000000003e0000000000000800003f0000000000001800003f0000000000003c00803f0000000000007c00803f0000000000007c00807f0000000000007e00c07f0000000000007f00c0ff000000000000ff00e0ff001000000080ff00e0ff001000000080ff01f0ff001800000080ff01f0ff0138000000c0ff01f0ff0138000000c0ff03f0ff0378000000c0ff0ff8ff037c000000c0ff0ffcff077c000000e0ff1ffcff07fc000020e0ff3fffff07fe000060e0ff3fffff0ffe000060e8ff3fffff0fff010070fcffffffff9fff010070fcffffffffdfff030070fcffffffffffff0300f8feffffffffffff0300fcffffffffffffff0700fcffffffffffffff0700fcffffffffffffff0700fcffffffffffffff0700feffffffffffffff0f00feffffffffffffff0f00ffffffffffffffff0f80ffffffffffffffff0f80ffffffffffffffff0f80ffffffffffffffff0fc0ffffffffffffffff0ff0ffffffffffffffff1ff0ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ffcffffffffffffffff1ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ff8ffffffffffffffff1fe0ffffbeffdefff9ef1f00000000000000000000",
        "000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000100000000000000008003000000000000000080030000000000000000c0070000000000000000c0070000000000000000e00f0000000000000000e01f0000000000000000e01f0000000000000000e03f0040000000000100f83f00c0010000000100f83f00c0010000800300fc7f00e0010000800700fcff00e0030000c00700fcff01f0030000c00f00feff01f8070000c00f00ffff01f80f0000e01f00ffff01fc0f0000f01f00ffff07fc0f0000f03f80ffff07fe1f0400f03fc0ffff0ffe1f0400f87fc0ffff0ffe3f0400fcffc0ffff1ffe3f0e00fcffe0ffff1fff7f0f00fcfff1ffffbfffff0f20fefff1ffffbfffff0f30fefff3ffffffffff0f70fefffbffffffffff0f70fffffbffffffffff0ff0ffffffffffffffff0ff0ffffffffffffffff1ff0ffffffffffffffff1ff0ffffffffffffffff1ff0ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff1ff8ffffffffffffffff3ff8ffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff3ffcffffffffffffffff1ff8ffffffffffffffff1f60ffdffdfbfffffffd1f00000000000000000000",
    };
    private static final byte[][] MASKS = new byte[VARIANTS][];

    static {
        for (int v = 0; v < VARIANTS; v++) MASKS[v] = decode(HEX[v]);
    }

    private static byte[] decode(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(s.charAt(i * 2), 16);
            int lo = Character.digit(s.charAt(i * 2 + 1), 16);
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private MountainMasks() {}

    /** 山体局部精细格（8 子格/格）是否不可通行。flip 表示素材水平翻转。 */
    public static boolean blocked(int variant, int fineX, int fineY, boolean flip) {
        if (variant < 0 || variant >= VARIANTS) return false;
        if (fineX < 0 || fineY < 0 || fineX >= FINE_W || fineY >= FINE_H) return false;
        int fx = flip ? (FINE_W - 1 - fineX) : fineX;
        int idx = fineY * FINE_W + fx;
        byte[] m = MASKS[variant];
        return ((m[idx >> 3] & 0xFF) >>> (idx & 7) & 1) != 0;
    }

    /** 整格内是否没有任何山体（用于放置校验时快速跳过）。 */
    public static boolean tileEmpty(int variant, int tileX, int tileY, boolean flip) {
        if (variant < 0 || variant >= VARIANTS) return true;
        if (tileX < 0 || tileY < 0 || tileX >= RANGE_W_TILES || tileY >= RANGE_H_TILES) return true;
        for (int sy = 0; sy < SUB_PER_TILE; sy++) for (int sx = 0; sx < SUB_PER_TILE; sx++) {
            if (blocked(variant, tileX * SUB_PER_TILE + sx, tileY * SUB_PER_TILE + sy, flip)) return false;
        }
        return true;
    }

    /** 格中心（正好落在中心子格）是否被山体覆盖。 */
    public static boolean tileCenterBlocked(int variant, int tileX, int tileY, boolean flip) {
        if (variant < 0 || variant >= VARIANTS) return false;
        if (tileX < 0 || tileY < 0 || tileX >= RANGE_W_TILES || tileY >= RANGE_H_TILES) return false;
        return blocked(variant, tileX * SUB_PER_TILE + 4, tileY * SUB_PER_TILE + 4, flip);
    }
}
