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
            GRASS = 5, FOREST = 6, ROCK = 7, GRAVE = 8, BRIDGE = 9;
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
        return t == DEEP || t == OCEAN || t == SHALLOW;
    }

    public boolean isOcean(float x, float y) { return isOceanTerrain(terrainAt(x, y)); }

    /** 可放建筑的陆地：草地、森林、沙滩（岩石、河流、墓地、桥不可建） */
    public boolean isBuildable(float x, float y) {
        byte t = terrainAt(x, y);
        return t == GRASS || t == FOREST || t == BEACH;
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
        return t != DEEP && t != OCEAN && t != SHALLOW && t != ROCK;
    }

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
                    if (v > 0.80f + rockN * 0.16f) t = ROCK;
                    else if (v < 0.16f) t = BEACH;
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
        generateRivers(rng);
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
        int[] dc = {1, -1, 0, 0, 1, 1, -1, -1};
        int[] dr = {0, 0, 1, -1, 1, -1, 1, -1};
        float driftX = rng.nextFloat() * 2f - 1f;
        float driftY = rng.nextFloat() * 2f - 1f;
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
                if (score < bestScore) { bestScore = score; bestC = nc; bestR = nr; }
            }
            if (bestC < 0) {
                // 没有更合适的邻居（可能被围住），停
                break;
            }
            if (isOceanTerrain(terrainCell(bestC, bestR))) break;
            c = bestC; r = bestR;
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
                for (int dr = -2; dr <= 2 && clear; dr++) {
                    for (int dc = -2; dc <= 2; dc++) {
                        byte tt = terrainCell(c + dc, r + dr);
                        if (tt == RIVER || tt == ROCK || isOceanTerrain(tt) || tt == GRAVE) { clear = false; break; }
                    }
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
                    if (ds < 120f || ds > 560f) continue;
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
                            if (isOceanTerrain(tt) || tt == ROCK) { nearBad = true; break; }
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
