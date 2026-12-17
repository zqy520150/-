package com.zqy.zombieempire;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Random;
import java.io.Serializable;

/**
 * 大世界：海洋环绕的多块大陆、多样地貌、发源于内陆并汇入大海的河流。
 * 纯 Java，不依赖 Android，便于测试。地形按 TILE=24 世界单位的网格存储。
 */
public class World implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final float TILE = 24f;
    public static final int COLS = 320, ROWS = 200;
    public static final float WIDTH = COLS * TILE, HEIGHT = ROWS * TILE;

    public static final byte DEEP = 0, OCEAN = 1, SHALLOW = 2, RIVER = 3, BEACH = 4,
            GRASS = 5, FOREST = 6, ROCK = 7, GRAVE = 8, BRIDGE = 9, LAKE = 10;
    /** 类地球的单块大陆世界：一整块大陆被海洋包围，内陆有河流；不再复制一堆平行岛 */
    public static final int CONTINENTS = 1;

    public final int cols = COLS, rows = ROWS;
    public final float width = WIDTH, height = HEIGHT;
    public final byte[] terrain = new byte[COLS * ROWS];
    public final byte[] continent = new byte[COLS * ROWS];
    public final short[] coastDist = new short[COLS * ROWS];
    /** 每块大陆的陆地格列表（生成/播种/选点用） */
    @SuppressWarnings("unchecked")
    public final ArrayList<int[]>[] landCells = new ArrayList[CONTINENTS];

    /** 每块大陆推荐的殖民/建城位置（世界坐标） */
    public final float[] siteX = new float[CONTINENTS];
    public final float[] siteY = new float[CONTINENTS];
    /** 每块大陆 2 个墓地（僵尸出生点），共 6 个 */
    public final float[] portalX = new float[CONTINENTS * 2];
    public final float[] portalY = new float[CONTINENTS * 2];
    public final int[] portalContinent = new int[CONTINENTS * 2];
    public int portalCount = 0;

    public final long seed;
    private int riverCount = 0;
    /** 山体轮廓是否已经做过自然峰形整理（旧存档读取时会补做一次） */
    private boolean mountainsShaped = false;
    /** 预渲染大山素材的放置列表：{col,row,variant,flip}；新世界使用，旧存档为 null。 */
    public ArrayList<int[]> mountainRanges = new ArrayList<int[]>();
    /** 每格河流下游方向（0=E,1=SE,2=S,3=SW,4=W,5=NW,6=N,7=NE），-1 表示无；旧存档为 null。 */
    public byte[] riverFlowDir = null;
    /** 每格河道半宽（单位 0.01 格，按汇水量从上游到下游逐渐变宽），0 表示非河道；旧存档为 null。 */
    public byte[] riverWidth = null;

    public World(long seed) {
        this.seed = seed;
        generate();
    }

    // ================== 基础查询 ==================
    public static int idx(int c, int r) { return r * COLS + c; }

    public static boolean inBounds(int c, int r) {
        return c >= 0 && r >= 0 && c < COLS && r < ROWS;
    }

    public byte terrainCell(int c, int r) {
        if (!inBounds(c, r)) return DEEP;
        return terrain[r * COLS + c];
    }

    public void setTerrainCell(int c, int r, byte t) {
        if (inBounds(c, r)) terrain[r * COLS + c] = t;
    }

    /** 内部生成用：不改动 public setTerrainCell 语义 */
    private void terrainCellSet(int c, int r, byte t) {
        if (inBounds(c, r)) terrain[r * COLS + c] = t;
    }

    private void terrainSetRaw(int c, int r, byte t) {
        if (inBounds(c, r)) terrain[r * COLS + c] = t;
    }

    public byte terrainAt(float x, float y) {
        int c = (int) Math.floor(x / TILE);
        int r = (int) Math.floor(y / TILE);
        return terrainCell(c, r);
    }

    public int continentCell(int c, int r) {
        if (!inBounds(c, r)) return -1;
        return continent[r * COLS + c];
    }

    public int continentAt(float x, float y) {
        int c = (int) Math.floor(x / TILE);
        int r = (int) Math.floor(y / TILE);
        return continentCell(c, r);
    }

    public static boolean isOceanTerrain(byte t) {
        return t == DEEP || t == OCEAN || t == SHALLOW || t == LAKE;
    }

    public boolean isOcean(float x, float y) { return isOceanTerrain(terrainAt(x, y)); }

    /** 可放建筑的陆地：草地、森林、沙滩（岩石、河流、墓地、桥不可建） */
    public boolean isBuildable(float x, float y) {
        byte t = terrainAt(x, y);
        return (t == GRASS || t == FOREST || t == BEACH) && !isMountainBlocked(x, y);
    }

    /** 圆形范围是否都可建造（粗略采样 5 点） */
    public boolean buildableArea(float x, float y, float radius) {
        if (!isBuildable(x, y)) return false;
        float d = radius * 0.7f;
        return isBuildable(x - d, y - d) && isBuildable(x + d, y - d)
                && isBuildable(x - d, y + d) && isBuildable(x + d, y + d);
    }

    /** 陆地单位能否踏入：海洋和山岩/悬崖不可（岩石是竖着的障碍，不再是平地），河流/森林可只是减速 */
    public boolean isWalkable(float x, float y) {
        byte t = terrainAt(x, y);
        if (t == DEEP || t == OCEAN || t == SHALLOW || t == LAKE || t == ROCK) return false;
        // 预渲染山脉贴图边缘使用 8 子格/格的精细碰撞，视觉轮廓与不可通行范围一致
        return !isMountainBlocked(x, y);
    }

    /** 是否被山脉素材的不透明像素（精细 8 子格/格）挡住。 */
    public boolean isMountainBlocked(float x, float y) {
        if (mountainRanges == null || mountainRanges.isEmpty()) return false;
        float tx = x / TILE, ty = y / TILE;
        for (int i = 0; i < mountainRanges.size(); i++) {
            int[] mr = mountainRanges.get(i);
            int col = mr[0], row = mr[1], variant = mr[2];
            boolean flip = mr[3] != 0;
            if (tx < col || ty < row || tx >= col + MountainMasks.RANGE_W_TILES
                    || ty >= row + MountainMasks.RANGE_H_TILES) continue;
            int fx = (int) ((tx - col) * MountainMasks.SUB_PER_TILE);
            int fy = (int) ((ty - row) * MountainMasks.SUB_PER_TILE);
            if (fx >= 0 && fy >= 0 && MountainMasks.blocked(variant, fx, fy, flip)) return true;
        }
        return false;
    }

    public boolean hasMountainRanges() { return mountainRanges != null && !mountainRanges.isEmpty(); }
    public int mountainRangeCount() { return mountainRanges == null ? 0 : mountainRanges.size(); }
    public int[] mountainRange(int i) { return mountainRanges.get(i); }
    public int riverFlowDirAt(int c, int r) {
        if (riverFlowDir == null || !inBounds(c, r)) return -1;
        return riverFlowDir[r * COLS + c];
    }

    public float riverHalfWidthAt(int c, int r) {
        if (riverWidth == null || !inBounds(c, r)) return 0.30f;
        int v = riverWidth[r * COLS + c] & 255;
        if (v <= 0) return 0.30f;
        return v / 100f;
    }

    public boolean hasRiverWidth() { return riverWidth != null; }

    /** 地形对陆地单位的速度倍率 */
    public float landSpeedFactor(float x, float y) {
        switch (terrainAt(x, y)) {
            case FOREST: return 0.85f;
            case RIVER: return 0.55f;
            case BEACH: return 0.95f;
            default: return 1f;
        }
    }

    /** 附近 dist 世界单位内是否有海（用于码头） */
    public boolean nearOcean(float x, float y, float dist) {
        if (isOcean(x, y)) return true;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6.0;
            float px = x + (float) Math.cos(a) * dist;
            float py = y + (float) Math.sin(a) * dist * 0.8f;
            if (isOcean(px, py)) return true;
        }
        return false;
    }

    public int coastDistanceCell(int c, int r) {
        if (!inBounds(c, r)) return 0;
        return coastDist[r * COLS + c];
    }

    public float[] colonySite(int continent) {
        int c = Math.max(0, Math.min(CONTINENTS - 1, continent));
        return new float[]{siteX[c], siteY[c]};
    }

    public int riverCount() { return riverCount; }

    // ================== 噪声 ==================
    private static float hash(int x, int y, long seed) {
        long n = x * 374761393L + y * 668265263L + seed * 1442695040888963407L;
        n = (n ^ (n >>> 13)) * 1274126177L;
        n = n ^ (n >>> 16);
        return (n & 0xFFFFFF) / 16777215f;
    }

    private static float valueNoise(float x, float y, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        float u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi, seed), b = hash(xi + 1, yi, seed);
        float c = hash(xi, yi + 1, seed), d = hash(xi + 1, yi + 1, seed);
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
    }

    private static float fbm(float x, float y, int oct, long seed) {
        float sum = 0, amp = 0.5f, norm = 0;
        for (int i = 0; i < oct; i++) {
            sum += valueNoise(x, y, seed + i * 1013L) * amp;
            norm += amp;
            amp *= 0.5f;
            x *= 2.03f; y *= 2.03f;
        }
        return sum / norm;
    }

    // ================== 生成 ==================
    private void generate() {
        Random rng = new Random(seed ^ 0x5DEECE66DL);
        // 一整块类地球大陆（主陆块 + 几个半岛），四周是海洋；内陆发源多条河流
        float[][] shapes = {
                {COLS * 0.50f, ROWS * 0.50f, COLS * 0.33f, ROWS * 0.31f},
                {COLS * 0.28f, ROWS * 0.40f, COLS * 0.14f, ROWS * 0.15f},
                {COLS * 0.72f, ROWS * 0.55f, COLS * 0.15f, ROWS * 0.16f},
                {COLS * 0.53f, ROWS * 0.77f, COLS * 0.17f, ROWS * 0.13f},
                {COLS * 0.37f, ROWS * 0.72f, COLS * 0.11f, ROWS * 0.12f},
                {COLS * 0.79f, ROWS * 0.33f, COLS * 0.09f, ROWS * 0.10f},
                {COLS * 0.21f, ROWS * 0.63f, COLS * 0.09f, ROWS * 0.10f},
        };
        for (int i = 0; i < shapes.length; i++) {
            shapes[i][0] += rng.nextFloat() * 2f - 1f;
            shapes[i][1] += rng.nextFloat() * 2f - 1f;
            shapes[i][2] += rng.nextFloat() * 1.2f - 0.6f;
            shapes[i][3] += rng.nextFloat() * 1.2f - 0.6f;
        }
        float[] value = new float[COLS * ROWS];
        byte[] contId = new byte[COLS * ROWS];
        long s1 = seed * 31 + 7;
        long s2 = seed * 17 + 23;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                float x = c + 0.5f, y = r + 0.5f;
                float warpX = (fbm(x * 0.05f, y * 0.05f, 3, s1 + 5) - 0.5f) * 10f;
                float warpY = (fbm(x * 0.05f + 13.7f, y * 0.05f + 4.2f, 3, s1 + 9) - 0.5f) * 10f;
                float best = -9f;
                int bi = -1;
                for (int i = 0; i < shapes.length; i++) {
                    float dx = (x + warpX - shapes[i][0]) / shapes[i][2];
                    float dy = (y + warpY - shapes[i][1]) / shapes[i][3];
                    float v = 1f - (dx * dx + dy * dy);
                    if (v > best) { best = v; bi = 0; }
                }
                // 大陆尺度与海岸小尺度噪声
                float n1 = (fbm(x * 0.09f + 3f, y * 0.09f + 8f, 3, s1 + 31) - 0.5f) * 0.9f;
                float n2 = (fbm(x * 0.21f + 1f, y * 0.21f + 5f, 2, s2 + 3) - 0.5f) * 0.35f;
                best += n1 + n2;
                // 地图外圈强制成为大洋
                int edge = Math.min(Math.min(c, COLS - 1 - c), Math.min(r, ROWS - 1 - r));
                if (edge < 2) best = -1f;
                else if (edge < 4) best -= (4 - edge) * 0.18f;
                // 零散小岛（远离大陆的海面上）
                if (best < -0.30f && edge > 6) {
                    float isle = fbm(x * 0.18f + 21f, y * 0.18f + 4f, 3, s2 + 47) - 0.78f;
                    if (isle > 0f) {
                        // 只有真正冒出水面成为小岛团（>=0.12）才保留，避免海上出现无意义的水色斑块
                        float iv = isle * 3.6f + 0.02f;
                        if (iv > 0.12f) {
                            best = iv;
                            // 小岛是风景，不属于任何可殖民大陆（不要再给 3/4 这种越界大陆编号）
                            bi = -1;
                        }
                    }
                }
                value[r * COLS + c] = best;
                contId[r * COLS + c] = (byte) bi;
            }
        }
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int id = r * COLS + c;
                float v = value[id];
                float forestN = fbm(c * 0.14f + 7.3f, r * 0.14f + 2.9f, 3, s2 + 41);
                float rockN = fbm(c * 0.09f + 3.1f, r * 0.09f + 9.4f, 3, s1 + 77);
                byte t;
                int cid;
                if (v > 0.07f) {
                    cid = contId[id];
                    // 山体不再由噪声铺满整块大陆，而是在河流之后按预渲染大山脉的轮廓放置
                    if (v < 0.16f) t = BEACH;
                    else if (forestN > 0.52f && v < 0.62f) t = FOREST;
                    else t = GRASS;
                } else {
                    cid = -1;
                    if (v > -0.16f) t = SHALLOW;
                    else if (v > -0.44f) t = OCEAN;
                    else t = DEEP;
                }
                terrain[id] = t;
                continent[id] = (byte) cid;
            }
        }
        // 清掉大洋里只有几格大的碎岛（截图里海上孤零零的 2~5 格陆地），只保留成规模的小岛
        removeTinyIslands(24);

        // 清理海上孤立的浅海斑块：周围 2 格没有任何陆地的浅海改回海洋，
        // 避免大洋中间出现莫名其妙的浅蓝色小方块
        for (int pass = 0; pass < 2; pass++) {
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    if (terrainCell(c, r) != SHALLOW) continue;
                    boolean nearLand = false;
                    for (int dr = -2; dr <= 2 && !nearLand; dr++) {
                        for (int dc = -2; dc <= 2; dc++) {
                            byte tt = terrainCell(c + dc, r + dr);
                            if (tt != SHALLOW && !isOceanTerrain(tt)) { nearLand = true; break; }
                        }
                    }
                    if (!nearLand) terrainCellSet(c, r, OCEAN);
                }
            }
        }
        // 其余略远离陆地的浅海也渐渐变回海洋，让大陆架更自然
        for (int pass = 0; pass < 1; pass++) {
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    if (terrainCell(c, r) != SHALLOW) continue;
                    boolean land1 = false;
                    for (int dr = -1; dr <= 1 && !land1; dr++)
                        for (int dc = -1; dc <= 1; dc++) {
                            byte tt = terrainCell(c + dc, r + dr);
                            if (tt != SHALLOW && !isOceanTerrain(tt)) { land1 = true; break; }
                        }
                    if (!land1) terrainCellSet(c, r, OCEAN);
                }
            }
        }

        // 清理大洋里孤立的“较浅海水”斑块（四周 3 格内没有陆地/浅海）→ 还原为深海
        for (int pass = 0; pass < 2; pass++) {
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    if (terrainCell(c, r) != OCEAN) continue;
                    boolean nearShore = false;
                    for (int dr = -3; dr <= 3 && !nearShore; dr++) {
                        for (int dc = -3; dc <= 3; dc++) {
                            byte tt = terrainCell(c + dc, r + dr);
                            if (tt != OCEAN && tt != DEEP) { nearShore = true; break; }
                        }
                    }
                    if (!nearShore) terrainCellSet(c, r, DEEP);
                }
            }
        }

        collectLandCells();
        computeCoastDist();
        if (riverFlowDir == null || riverFlowDir.length != COLS * ROWS) {
            riverFlowDir = new byte[COLS * ROWS];
            java.util.Arrays.fill(riverFlowDir, (byte) -1);
        }
        generateHydrology();
        placeMountainRanges(rng);
        placeColonySites(rng);
        placePortals(rng);
        shapeMountainsIfNeeded();
    }

    /**
     * 把原本平顶/方块状的山岩上缘改成不规则山峰：每个岩石柱顶向上自然隆起 0~3 格。
     * 新增格同样是不可通行的 ROCK，所以贴图与碰撞范围始终一致；避开殖民点和墓地。
     */
    public void shapeMountainsIfNeeded() {
        if (mountainsShaped) return;
        mountainsShaped = true;
        if (mountainRanges != null && !mountainRanges.isEmpty()) return; // 新世界由大山脉素材决定轮廓
        for (int c = 2; c < COLS - 2; c++) {
            for (int r = 2; r < ROWS - 2; r++) {
                if (terrainCell(c, r) != ROCK) continue;
                if (terrainCell(c, r - 1) == ROCK) continue; // 只处理每列岩石段的顶部
                float n = fbm(c * 0.38f + 11f, r * 0.38f + 7f, 2, seed + 611);
                int ext = (int) Math.round((n - 0.36f) * 5.2f);
                if (ext <= 0) continue;
                if (ext > 3) ext = 3;
                for (int k = 1; k <= ext; k++) {
                    int rr = r - k;
                    if (rr < 2) break;
                    byte t = terrainCell(c, rr);
                    if (t != GRASS && t != FOREST && t != BEACH) break;
                    float wx = (c + 0.5f) * TILE, wy = (rr + 0.5f) * TILE;
                    boolean near = false;
                    for (int ci = 0; ci < CONTINENTS; ci++) {
                        if (dist(wx, wy, siteX[ci], siteY[ci]) < TILE * 7f) { near = true; break; }
                    }
                    for (int pi = 0; pi < portalCount && !near; pi++) {
                        if (dist(wx, wy, portalX[pi], portalY[pi]) < TILE * 3f) { near = true; break; }
                    }
                    if (near) break;
                    terrainSetRaw(c, rr, ROCK);
                }
            }
        }
    }


    private void collectLandCells() {
        for (int i = 0; i < CONTINENTS; i++) landCells[i] = new ArrayList<int[]>();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int ci = continent[r * COLS + c];
                if (ci >= 0 && ci < CONTINENTS) landCells[ci].add(new int[]{c, r});
            }
        }
    }

    /** 把面积过小、孤立的碎岛变回海洋（8 邻接连通），避免海上出现零散 2~5 格陆地 */
    private void removeTinyIslands(int minCells) {
        boolean[] seen = new boolean[COLS * ROWS];
        int[] stack = new int[COLS * ROWS];
        int[] comp = new int[COLS * ROWS];
        int[] dc = {1, -1, 0, 0, 1, 1, -1, -1};
        int[] dr = {0, 0, 1, -1, 1, -1, 1, -1};
        for (int i = 0; i < COLS * ROWS; i++) {
            if (seen[i] || isOceanTerrain(terrain[i])) continue;
            int sp = 0, cp = 0;
            stack[sp++] = i;
            seen[i] = true;
            while (sp > 0) {
                int cur = stack[--sp];
                comp[cp++] = cur;
                int c = cur % COLS, r = cur / COLS;
                for (int k = 0; k < 8; k++) {
                    int nc = c + dc[k], nr = r + dr[k];
                    if (!inBounds(nc, nr)) continue;
                    int ni = nr * COLS + nc;
                    if (seen[ni] || isOceanTerrain(terrain[ni])) continue;
                    seen[ni] = true;
                    stack[sp++] = ni;
                }
            }
            if (cp < minCells) {
                for (int k = 0; k < cp; k++) {
                    terrain[comp[k]] = OCEAN;
                    continent[comp[k]] = -1;
                }
            }
        }
    }

    private void computeCoastDist() {
        ArrayDeque<Integer> q = new ArrayDeque<Integer>();
        for (int i = 0; i < COLS * ROWS; i++) {
            if (isOceanTerrain(terrain[i]) || terrain[i] == RIVER) {
                coastDist[i] = 0;
                q.add(i);
            } else {
                coastDist[i] = 32000;
            }
        }
        int[] dc = {1, -1, 0, 0};
        int[] dr = {0, 0, 1, -1};
        while (!q.isEmpty()) {
            int cur = q.poll();
            int c = cur % COLS, r = cur / COLS;
            for (int k = 0; k < 4; k++) {
                int nc = c + dc[k], nr = r + dr[k];
                if (!inBounds(nc, nr)) continue;
                int ni = nr * COLS + nc;
                if (coastDist[ni] > coastDist[cur] + 1) {
                    coastDist[ni] = (short) (coastDist[cur] + 1);
                    q.add(ni);
                }
            }
        }
    }

    /** 小顶堆（按 key 比较）用于 Priority-Flood 填洼。 */
    private static void heapPush(int[] heap, int[] sizeRef, float[] key, int id) {
        int i = sizeRef[0]++;
        heap[i] = id;
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (key[heap[p]] <= key[heap[i]]) break;
            int t = heap[p]; heap[p] = heap[i]; heap[i] = t;
            i = p;
        }
    }

    private static int heapPop(int[] heap, int[] sizeRef, float[] key) {
        int n = --sizeRef[0];
        int top = heap[0];
        heap[0] = heap[n];
        int i = 0;
        while (true) {
            int l = i * 2 + 1, r = l + 1, m = i;
            if (l < n && key[heap[l]] < key[heap[m]]) m = l;
            if (r < n && key[heap[r]] < key[heap[m]]) m = r;
            if (m == i) break;
            int t = heap[m]; heap[m] = heap[i]; heap[i] = t;
            i = m;
        }
        return top;
    }

    /**
     * 水循环式水系：用高程场做 Priority-Flood 填洼，得到每格流向海的排水树；
     * 低洼处成湖（LAKE），按汇水累积量生成树枝状河网（RIVER），全部最终流向海/湖。
     * 不使用横平竖直的固定走向，也不依赖 14 条手工线。
     */
    private void generateHydrology() {
        int n = COLS * ROWS;
        float[] elev = new float[n];
        long sA = seed * 53 + 101, sB = seed * 71 + 211;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int id = r * COLS + c;
                byte t = terrain[id];
                if (isOceanTerrain(t)) { elev[id] = 0f; continue; }
                float base = (float) Math.pow(Math.max(0, coastDist[id]), 0.88f) * 34f;
                float hills = (fbm(c * 0.055f + 3.1f, r * 0.055f + 7.7f, 4, sA) - 0.5f) * 220f;
                float detail = (fbm(c * 0.17f + 1.3f, r * 0.17f + 4.9f, 3, sB) - 0.5f) * 44f;
                elev[id] = Math.max(5f, 18f + base + hills + detail);
            }
        }
        // 在远离海岸的内陆挖 1~2 个天然湖盆（水循环里的湖泊）；填洼后它们会成为真实积水湖，
        // 上游河流汇入湖泊，再从湖的出水口继续流向大海。
        Random lrng = new Random(seed ^ 0x9E3779B97F4A7C15L);
        int basins = 0;
        for (int attempt = 0; attempt < 400 && basins < 2; attempt++) {
            int c = 4 + lrng.nextInt(COLS - 8), r = 4 + lrng.nextInt(ROWS - 8);
            int id = r * COLS + c;
            if (isOceanTerrain(terrain[id]) || coastDist[id] < 9) continue;
            byte tt = terrain[id];
            if (tt != GRASS && tt != FOREST) continue;
            int rad = 4 + lrng.nextInt(3);
            float depth = 120f + lrng.nextFloat() * 90f;
            boolean clash = false;
            for (int dr = -rad * 2; dr <= rad * 2 && !clash; dr++) {
                for (int dc = -rad * 2; dc <= rad * 2; dc++) {
                    int nc = c + dc, nr = r + dr;
                    if (!inBounds(nc, nr)) continue;
                    if (terrain[nr * COLS + nc] == LAKE) { clash = true; break; }
                }
            }
            if (clash) continue;
            for (int dr = -rad - 1; dr <= rad + 1; dr++) {
                for (int dc = -rad - 1; dc <= rad + 1; dc++) {
                    int nc = c + dc, nr = r + dr;
                    if (!inBounds(nc, nr)) continue;
                    int ni = nr * COLS + nc;
                    if (isOceanTerrain(terrain[ni])) continue;
                    float d = (float) Math.sqrt(dc * dc + dr * dr) / rad;
                    if (d >= 1f) continue;
                    float fall = (1f - d * d);
                    float drop = depth * fall * fall;
                    elev[ni] = Math.max(2f, elev[ni] - drop);
                }
            }
            basins++;
        }
        float[] fill = new float[n];
        java.util.Arrays.fill(fill, Float.MAX_VALUE);
        boolean[] done = new boolean[n];
        int[] parent = new int[n];
        java.util.Arrays.fill(parent, -1);
        int[] order = new int[n];
        int ordN = 0;
        int[] heap = new int[n * 6 + 16];
        int[] heapSize = {0};
        for (int i = 0; i < n; i++) {
            if (isOceanTerrain(terrain[i])) {
                fill[i] = 0f;
                heapPush(heap, heapSize, fill, i);
            }
        }
        int[] dc8 = {1, -1, 0, 0, 1, 1, -1, -1};
        int[] dr8 = {0, 0, 1, -1, 1, -1, 1, -1};
        while (heapSize[0] > 0) {
            int id = heapPop(heap, heapSize, fill);
            if (done[id]) continue;
            done[id] = true;
            order[ordN++] = id;
            int c = id % COLS, r = id / COLS;
            float lvl = fill[id];
            for (int k = 0; k < 8; k++) {
                int nc = c + dc8[k], nr = r + dr8[k];
                if (nc < 0 || nr < 0 || nc >= COLS || nr >= ROWS) continue;
                int ni = nr * COLS + nc;
                if (done[ni]) continue;
                float nl = Math.max(lvl, elev[ni]);
                if (nl < fill[ni]) {
                    fill[ni] = nl;
                    parent[ni] = id;
                    heapPush(heap, heapSize, fill, ni);
                }
            }
        }
        // 低洼盆地成湖：填洼深度和面积足够的洼地转为 LAKE
        boolean[] dep = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (!isOceanTerrain(terrain[i]) && fill[i] > elev[i] + 0.35f) dep[i] = true;
        }
        boolean[] seen = new boolean[n];
        int[] stack = new int[n];
        int[] comp = new int[n];
        int lakeCells = 0;
        for (int i = 0; i < n; i++) {
            if (!dep[i] || seen[i]) continue;
            int sp = 0, cp = 0;
            stack[sp++] = i; seen[i] = true;
            float maxDepth = 0f;
            while (sp > 0) {
                int cur = stack[--sp];
                comp[cp++] = cur;
                maxDepth = Math.max(maxDepth, fill[cur] - elev[cur]);
                int c = cur % COLS, r = cur / COLS;
                for (int k = 0; k < 8; k++) {
                    int nc = c + dc8[k], nr = r + dr8[k];
                    if (nc < 0 || nr < 0 || nc >= COLS || nr >= ROWS) continue;
                    int ni = nr * COLS + nc;
                    if (!dep[ni] || seen[ni]) continue;
                    seen[ni] = true;
                    stack[sp++] = ni;
                }
            }
            if (cp >= 4 && maxDepth > 0.6f && cp <= 400) {
                for (int k = 0; k < cp; k++) {
                    int id = comp[k];
                    terrain[id] = LAKE;
                    continent[id] = -1;
                    lakeCells++;
                }
            }
        }
        // 湖改成水面后重算陆地集合/离岸距离，后面殖民点和山体避让使用
        if (lakeCells > 0) {
            collectLandCells();
            computeCoastDist();
        }
        riverCount = 0;
        if (riverFlowDir == null || riverFlowDir.length != n) {
            riverFlowDir = new byte[n];
        }
        java.util.Arrays.fill(riverFlowDir, (byte) -1);
        if (riverWidth == null || riverWidth.length != n) riverWidth = new byte[n];
        java.util.Arrays.fill(riverWidth, (byte) 0);
        // 汇水累积：沿 Priority-Flood 的排水树从高到低累加
        int[] acc = new int[n];
        java.util.Arrays.fill(acc, 1);
        for (int i = ordN - 1; i >= 0; i--) {
            int id = order[i];
            int p = parent[id];
            if (p >= 0) acc[p] += acc[id];
        }
        // 阈值按陆地比例自适应：约 2.2% 的陆地格成为河道，保证每张图都有树枝状水系
        int landN = 0;
        for (int i = 0; i < n; i++) if (!isOceanTerrain(terrain[i])) landN++;
        int target = Math.max(120, Math.min(1200, landN / 70));
        int thr = 1;
        // 用直方式近似找分位数阈值
        for (int t = 4; t <= 100000; t = (t < 32 ? t + 1 : (int) (t * 1.25f))) {
            int cnt = 0;
            for (int i = 0; i < n; i++) {
                if (!isOceanTerrain(terrain[i]) && acc[i] >= t) cnt++;
            }
            thr = t;
            if (cnt <= target) break;
        }
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int id = r * COLS + c;
                if (isOceanTerrain(terrain[id])) continue;
                if (acc[id] < thr) continue;
                int p = parent[id];
                if (p < 0) continue;
                terrain[id] = RIVER;
                riverFlowDir[id] = (byte) dirIndex((p % COLS) - c, (p / COLS) - r);
                // 河宽随汇水量增大：上游是细流，下游逐渐变宽（半宽 0.26~1.25 格）
                float ratio = acc[id] / (float) Math.max(1, thr);
                float hw = 0.26f + 0.64f * (1f - (float) Math.exp(-(ratio - 1f) / 5.0f));
                if (hw > 1.25f) hw = 1.25f;
                riverWidth[id] = (byte) Math.max(1, Math.round(hw * 100f));
                riverCount++;
            }
        }
    }

    private void generateRivers(Random rng) {
        for (int ci = 0; ci < CONTINENTS; ci++) {
            ArrayList<int[]> cells = landCells[ci];
            if (cells == null || cells.isEmpty()) continue;
            int riverN = CONTINENTS == 1 ? 14 : ((ci % 4 == 0) ? 3 : 2);
            for (int n = 0; n < riverN; n++) {
                // 收集适合做源头的内陆高处
                ArrayList<int[]> cands = new ArrayList<int[]>();
                for (int[] rc : cells) {
                    int c = rc[0], r = rc[1];
                    int id = r * COLS + c;
                    byte t = terrain[id];
                    if (t != GRASS && t != FOREST && t != ROCK) continue;
                    if (coastDist[id] >= 4) cands.add(new int[]{c, r, coastDist[id]});
                }
                if (cands.isEmpty()) continue;
                // 只从离海较远的一半里挑
                int maxD = 0;
                for (int[] cd : cands) maxD = Math.max(maxD, cd[2]);
                ArrayList<int[]> far = new ArrayList<int[]>();
                for (int[] cd : cands) if (cd[2] * 2 >= maxD + 1) far.add(cd);
                int[] src = far.get(rng.nextInt(far.size()));
                flowRiver(src[0], src[1], rng);
            }
        }
    }

    private void flowRiver(int sc, int sr, Random rng) {
        boolean[] visited = new boolean[COLS * ROWS];
        int c = sc, r = sr;
        // 只用上下左右四邻接：河道格在边上一定有重叠连接，不会出现斜角只靠一个点相接的断流
        int[] dc = {1, -1, 0, 0};
        int[] dr = {0, 0, 1, -1};
        float driftX = rng.nextFloat() * 2f - 1f;
        float driftY = rng.nextFloat() * 2f - 1f;
        int lastDc = 0, lastDr = 0;
        boolean haveDir = false;
        for (int step = 0; step < 400; step++) {
            if (!inBounds(c, r)) break;
            int id = r * COLS + c;
            byte t = terrain[id];
            if (isOceanTerrain(t)) break;
            visited[id] = true;
            if (t != RIVER) {
                terrain[id] = RIVER;
                riverCount++;
            }
            int curD = coastDist[id];
            int bestC = -1, bestR = -1;
            float bestScore = 1e9f;
            // 小尺度蜿蜒：方向随步数摆动
            float meanderX = (float) Math.sin(step * 0.55f + srcPhase(sc, sr)) * 0.8f + driftX * 0.35f;
            float meanderY = (float) Math.cos(step * 0.47f + srcPhase(sc, sr)) * 0.8f + driftY * 0.35f;
            for (int k = 0; k < 8; k++) {
                int nc = c + dc[k], nr = r + dr[k];
                if (!inBounds(nc, nr)) continue;
                int ni = nr * COLS + nc;
                byte nt = terrain[ni];
                if (isOceanTerrain(nt)) {
                    // 入海口：距离海 1 格时优先流入海
                    if (curD <= 2) {
                        float sc2 = -5f + rng.nextFloat() * 0.2f;
                        if (sc2 < bestScore) { bestScore = sc2; bestC = nc; bestR = nr; }
                    }
                    continue;
                }
                if (visited[ni]) continue;
                float score = coastDist[ni] + rng.nextFloat() * 1.35f
                        - (dc[k] * meanderX + dr[k] * meanderY) * 0.35f;
                // 方向惯性：尽量保持直行，偶尔转弯；避免每格都拐成阶梯状
                if (haveDir) {
                    int dot = dc[k] * lastDc + dr[k] * lastDr;
                    if (dot < 0) score += 7.0f;
                    else if (dot == 0) score += 1.35f;
                }
                if (score < bestScore) { bestScore = score; bestC = nc; bestR = nr; }
            }
            if (bestC < 0) {
                // 没有更合适的邻居（可能被围住），停
                break;
            }
            int curId = r * COLS + c;
            if (terrain[curId] == RIVER && riverFlowDir != null) {
                riverFlowDir[curId] = (byte) dirIndex(bestC - c, bestR - r);
            }
            lastDc = bestC - c; lastDr = bestR - r; haveDir = true;
            if (isOceanTerrain(terrainCell(bestC, bestR))) break;
            c = bestC; r = bestR;
        }
    }

    /** 8 方向编号：0=E,1=SE,2=S,3=SW,4=W,5=NW,6=N,7=NE */
    private static int dirIndex(int dc, int dr) {
        if (dr == 0) return dc > 0 ? 0 : 4;
        if (dc == 0) return dr > 0 ? 2 : 6;
        if (dc > 0) return dr > 0 ? 1 : 7;
        return dr > 0 ? 3 : 5;
    }

    /**
     * 放置预渲染的大山脉（512x384 透明底 PNG，10x8 格）。按链状横向拼接成连绵山脉；
     * 贴图不透明范围完全落在陆地上，不可通行范围由 MountainMasks 的精细掩码决定，
     * 同时把中心被山体覆盖的格子标成 ROCK，供 BFS 寻路、殖民点/墓地避让使用。
     */
    private void placeMountainRanges(Random rng) {
        if (mountainRanges == null) mountainRanges = new ArrayList<int[]>();
        mountainRanges.clear();
        ArrayList<int[]> cells = landCells[0];
        if (cells == null || cells.isEmpty()) return;
        int placedChains = 0;
        // 整张图只放一条连绵的大山脉：由 3~6 张 512x384 山体素材首尾重叠拼成一座大山，
        // 不再到处散落多座孤立小山（用户反馈多块山显得突兀）。
        int[] lens = {6, 5, 4, 3};
        for (int li = 0; li < lens.length && placedChains == 0; li++) {
            int len = Math.min(lens[li], 6);
            for (int attempt = 0; attempt < 900 && placedChains == 0; attempt++) {
                int[] cell = cells.get(rng.nextInt(cells.size()));
                int cc = cell[0], cr = cell[1];
                byte ct = terrainCell(cc, cr);
                if ((ct != GRASS && ct != FOREST) || coastDist[cr * COLS + cc] < 5) continue;
                int baseCol = cc - 5, baseRow = cr - 4;
                if (baseCol < 2 || baseRow < 2 || baseRow + MountainMasks.RANGE_H_TILES + 2 >= ROWS) continue;
                if (baseCol + (len - 1) * 7 + MountainMasks.RANGE_W_TILES > COLS - 2) continue;
                int[][] cand = new int[len][];
                boolean ok = true;
                for (int j = 0; j < len && ok; j++) {
                    int col = baseCol + j * 7 + (j > 0 ? rng.nextInt(3) - 1 : 0);
                    int row = baseRow + (j > 0 ? rng.nextInt(5) - 2 : 0);
                    if (j > 0 && Math.abs(row - cand[j - 1][1]) > 2) row = cand[j - 1][1] + (row > cand[j - 1][1] ? 2 : -2);
                    int variant = rng.nextInt(MountainMasks.VARIANTS);
                    boolean flip = rng.nextBoolean();
                    if (!rangePlacementValid(col, row, variant, flip, true)) { ok = false; break; }
                    cand[j] = new int[]{col, row, variant, flip ? 1 : 0};
                }
                if (!ok) continue;
                for (int j = 0; j < len; j++) {
                    int[] rr = cand[j];
                    mountainRanges.add(rr);
                    stampMountainRock(rr[0], rr[1], rr[2], rr[3] != 0);
                }
                placedChains = 1;
            }
        }
        // 兜底：至少放下一座单山脉，保证地图有山
        if (placedChains == 0) {
            for (int attempt = 0; attempt < 2500 && placedChains == 0; attempt++) {
                int[] cell = cells.get(rng.nextInt(cells.size()));
                int cc = cell[0], cr = cell[1];
                byte ct = terrainCell(cc, cr);
                if (ct != GRASS && ct != FOREST) continue;
                int col = cc - 5, row = cr - 4;
                int variant = rng.nextInt(MountainMasks.VARIANTS);
                boolean flip = rng.nextBoolean();
                if (!rangePlacementValid(col, row, variant, flip, false)) continue;
                int[] rr = new int[]{col, row, variant, flip ? 1 : 0};
                mountainRanges.add(rr);
                stampMountainRock(col, row, variant, flip);
                placedChains = 1;
            }
        }
    }

    /** 山体放置校验：不压海、不把河道中心变成山岩、不大面积重叠已有山脉。 */
    private boolean rangePlacementValid(int col, int row, int variant, boolean flip, boolean avoidExisting) {
        if (col < 1 || row < 1 || col + MountainMasks.RANGE_W_TILES > COLS - 1
                || row + MountainMasks.RANGE_H_TILES > ROWS - 1) return false;
        int bodyTiles = 0, overlapRock = 0;
        for (int ty = 0; ty < MountainMasks.RANGE_H_TILES; ty++) {
            for (int tx = 0; tx < MountainMasks.RANGE_W_TILES; tx++) {
                if (MountainMasks.tileEmpty(variant, tx, ty, flip)) continue;
                int c = col + tx, r = row + ty;
                byte t = terrainCell(c, r);
                if (isOceanTerrain(t)) return false;
                if (MountainMasks.tileCenterBlocked(variant, tx, ty, flip)) {
                    if (t == RIVER) return false;
                    bodyTiles++;
                    if (t == ROCK) overlapRock++;
                }
            }
        }
        if (bodyTiles < 6) return false;
        if (avoidExisting && overlapRock > bodyTiles / 2) return false;
        return true;
    }

    private void stampMountainRock(int col, int row, int variant, boolean flip) {
        for (int ty = 0; ty < MountainMasks.RANGE_H_TILES; ty++) {
            for (int tx = 0; tx < MountainMasks.RANGE_W_TILES; tx++) {
                if (MountainMasks.tileCenterBlocked(variant, tx, ty, flip)) {
                    terrainSetRaw(col + tx, row + ty, ROCK);
                }
            }
        }
    }

    private static float srcPhase(int c, int r) {
        return (c * 0.37f + r * 0.73f) % 6.283f;
    }

    private void placeColonySites(Random rng) {
        for (int ci = 0; ci < CONTINENTS; ci++) {
            // 候选：草地/森林、离海 2~6 格、周围 2 格没有水/河/岩
            ArrayList<int[]> good = new ArrayList<int[]>();
            ArrayList<int[]> ok = new ArrayList<int[]>();
            ArrayList<int[]> cells = landCells[ci];
            for (int[] rc : cells) {
                int c = rc[0], r = rc[1];
                if (c < 2 || r < 2 || c >= COLS - 2 || r >= ROWS - 2) continue;
                int id = r * COLS + c;
                byte t = terrain[id];
                if (t != GRASS && t != FOREST) continue;
                ok.add(new int[]{c, r});
                int cd = coastDist[id];
                if (cd < 2 || cd > 7) continue;
                boolean clear = true;
                for (int dr = -3; dr <= 3 && clear; dr++) {
                    for (int dc = -3; dc <= 3; dc++) {
                        byte tt = terrainCell(c + dc, r + dr);
                        if (tt == RIVER || tt == ROCK || isOceanTerrain(tt) || tt == GRAVE) { clear = false; break; }
                    }
                }
                // 山脉贴图有 8 子格/格的精细碰撞边缘：殖民点周围 1 格半径内也不能压到山体
                if (clear) {
                    float cwx = (c + 0.5f) * TILE, cwy = (r + 0.5f) * TILE;
                    for (int k = 0; k < 8 && clear; k++) {
                        double a = k * Math.PI / 4.0;
                        if (isMountainBlocked(cwx + (float) Math.cos(a) * TILE,
                                cwy + (float) Math.sin(a) * TILE)) clear = false;
                    }
                    if (isMountainBlocked(cwx, cwy)) clear = false;
                }
                if (clear) good.add(new int[]{c, r});
            }
            ArrayList<int[]> pick = good.isEmpty() ? ok : good;
            if (pick.isEmpty()) {
                // 极端兜底：整块大陆找第一块草地
                for (int[] rc : cells) {
                    int c = rc[0], r = rc[1];
                    if (terrain[r * COLS + c] == GRASS) { pick.add(new int[]{c, r}); break; }
                }
            }
            int[] ch = pick.isEmpty() ? new int[]{Math.min(COLS - 4, 8 + (ci % 32) * 12), Math.min(ROWS - 4, 10 + (ci / 32) * 44)} : pick.get(rng.nextInt(pick.size()));
            siteX[ci] = (ch[0] + 0.5f) * TILE;
            siteY[ci] = (ch[1] + 0.5f) * TILE;
        }
    }

    private void placePortals(Random rng) {
        portalCount = 0;
        for (int ci = 0; ci < CONTINENTS; ci++) {
            ArrayList<int[]> cells = landCells[ci];
            for (int k = 0; k < 2; k++) {
                float sx = siteX[ci], sy = siteY[ci];
                boolean placed = false;
                for (int attempt = 0; attempt < 600 && !placed && !cells.isEmpty(); attempt++) {
                    int[] rc = cells.get(rng.nextInt(cells.size()));
                    int c = rc[0], r = rc[1];
                    int id = r * COLS + c;
                    byte t = terrain[id];
                    if (t != GRASS && t != FOREST && t != BEACH) continue;
                    float px = (c + 0.5f) * TILE, py = (r + 0.5f) * TILE;
                    float ds = dist(px, py, sx, sy);
                    if (ds < 175f || ds > 560f) continue;
                    boolean clash = false;
                    for (int j = 0; j < portalCount; j++) {
                        if (dist(px, py, portalX[j], portalY[j]) < 150f) { clash = true; break; }
                    }
                    if (clash) continue;
                    // 门口 3 格内不要是水/岩石，避免僵尸卡住
                    boolean nearBad = false;
                    for (int dr = -1; dr <= 1 && !nearBad; dr++) {
                        for (int dc2 = -1; dc2 <= 1; dc2++) {
                            byte tt = terrainCell(c + dc2, r + dr);
                            if (isOceanTerrain(tt) || tt == ROCK || tt == RIVER) { nearBad = true; break; }
                            if (isMountainBlocked((c + dc2 + 0.5f) * TILE, (r + dr + 0.5f) * TILE)) {
                                nearBad = true; break;
                            }
                        }
                    }
                    if (nearBad) continue;
                    portalX[portalCount] = px;
                    portalY[portalCount] = py;
                    portalContinent[portalCount] = ci;
                    portalCount++;
                    placed = true;
                }
                if (!placed) {
                    // 兜底：在大陆上找离殖民地最远的可站陆地
                    float bestD = -1f;
                    int bc = -1, br = -1;
                    for (int[] rc : cells) {
                        int c = rc[0], r = rc[1];
                        byte t = terrain[r * COLS + c];
                        if (t == RIVER || t == ROCK || isOceanTerrain(t)) continue;
                        float px = (c + 0.5f) * TILE, py = (r + 0.5f) * TILE;
                        boolean clash = false;
                        for (int j = 0; j < portalCount; j++) {
                            if (dist(px, py, portalX[j], portalY[j]) < 100f) { clash = true; break; }
                        }
                        if (clash) continue;
                        float d = dist(px, py, sx, sy);
                        if (d > bestD) { bestD = d; bc = c; br = r; }
                    }
                    if (bc >= 0) {
                        portalX[portalCount] = (bc + 0.5f) * TILE;
                        portalY[portalCount] = (br + 0.5f) * TILE;
                        portalContinent[portalCount] = ci;
                        portalCount++;
                        placed = true;
                    }
                }
            }
        }
    }


    /** 调试 / 小地图用：地形颜色 */
    public static int terrainColor(byte t) {
        switch (t) {
            case DEEP: return 0xFF173F5E;
            case OCEAN: return 0xFF225D80;
            case SHALLOW: return 0xFF3E93A8;
            case RIVER: return 0xFF4FA6BE;
            case LAKE: return 0xFF2F7F9C;
            case BEACH: return 0xFFC9B37E;
            case GRASS: return 0xFF5B9440;
            case FOREST: return 0xFF3E7434;
            case ROCK: return 0xFF8A8D88;
            case GRAVE: return 0xFF3A342C;
            default: return 0xFF9A7B50;
        }
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
