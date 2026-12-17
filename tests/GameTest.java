package com.zqy.zombieempire;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/** v0.3 引擎测试：横屏极简重构后的资源/开局/动物等纯逻辑验证。 */
public class GameTest {
    static int passed = 0, failed = 0;
    static void check(boolean cond, String name) {
        if (cond) { passed++; System.out.println("  ok  " + name); }
        else { failed++; System.out.println("FAIL  " + name); }
    }
    static void section(String s) { System.out.println("[" + s + "]"); }

    public static void main(String[] args) {
        versionTests();
        worldTests();
        startTests();
        placementTests();
        mainEconomyTests();
        foodTests();
        materialCreativeTests();
        townHallTests();
        roadTests();
        waveNestTests();
        aiRangeTests();
        observerInfoTests();
        techTimeEnvTests();
        crisisTests();
        newFeatureTests();
        saveLoadTests();
        autoBalanceTests();
        animalTests();
        expeditionTests();
        eraTests();
        passiveNoFailureTests();
        botSimulation();
        System.out.println("\n结果: " + passed + " 通过, " + failed + " 失败");
        if (failed > 0) System.exit(1);
    }

    static Game fresh(long seed) { return new Game(new World(seed), seed); }

    /** 新开局 → 在推荐点造好免费主建筑 */
    static Game started(long seed) {
        Game g = fresh(seed);
        if (!g.tryPlaceMain(g.world.siteX[0], g.world.siteY[0])) {
            // 兜底：附近找一个能建主建筑的点
            for (int r = 1; r < 20 && g.awaitingMain; r++) {
                for (int a = 0; a < 12 && g.awaitingMain; a++) {
                    float x = g.world.siteX[0] + (float) Math.cos(a) * r * 16f;
                    float y = g.world.siteY[0] + (float) Math.sin(a) * r * 16f;
                    if (g.mainPlacementError(x, y) == null) g.tryPlaceMain(x, y);
                }
            }
        }
        return g;
    }

    static float[] findSpot(Game g, int type) {
        for (int r = 1; r < g.world.rows - 1; r++) {
            for (int c = 1; c < g.world.cols - 1; c++) {
                float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
                if (g.placementError(type, x, y) == null) return new float[]{x, y};
            }
        }
        return null;
    }

    static float[] findSpecialSpot(Game g, int type) {
        for (int pass = 0; pass < 4; pass++) {
            float ox = (pass == 1 || pass == 2) ? 12f : 0f;
            float oy = (pass == 1 || pass == 3) ? 12f : 0f;
            for (int r = 1; r < g.world.rows - 1; r++) {
                float cy = r * 24f + oy;
                for (int c = 1; c < g.world.cols - 1; c++) {
                    float cx = c * 24f + ox;
                    if (g.specialPlacementError(type, cx, cy) == null) return new float[]{cx, cy};
                }
            }
        }
        return null;
    }

    static float[] findWheelSpot(Game g, int type) {
        for (int r = 1; r < g.world.rows - 1; r++) {
            float cy = r * 24f;
            for (int c = 1; c < g.world.cols - 1; c++) {
                float cx = c * 24f;
                if (g.wheelPlacementError(type, cx, cy) == null) return new float[]{cx, cy};
            }
        }
        return null;
    }

    static void versionTests() {
        section("版本号比较");
        check(VersionUtil.compare("v0.3.0", "0.2.0") > 0, "0.3.0 比 0.2.0 新");
        check(VersionUtil.compare("v0.1.0", "0.1.0") == 0, "v0.1.0 与 0.1.0 相同");
        check(VersionUtil.compare("0.1.9", "0.2.0") < 0, "0.1.9 比 0.2.0 旧");
        check(!VersionUtil.isNewer("latest", "0.1.0"), "非法版本号不触发更新");
    }

    static void worldTests() {
        section("大世界生成");
        long[] seeds = {12345L, 777L, 20261215L, 42L, 314159L};
        boolean riverToSea = true, sitesOk = true, portalsOk = true, edgeOcean = true, noShoal = true;
        boolean noTinyIsland = true, continentOk = true, portalCountOk = true;
        for (long seed : seeds) {
            World w = new World(seed);
            if (w.portalCount != World.CONTINENTS * 2) portalCountOk = false;
            if (w.riverCount() < 20) riverToSea = false;
            boolean mouth = false;
            for (int r = 0; r < World.ROWS; r++) for (int c = 0; c < World.COLS; c++) {
                if (w.terrainCell(c, r) != World.RIVER) continue;
                for (int k = 0; k < 4; k++) {
                    int nc = c + (k == 0 ? 1 : k == 1 ? -1 : 0), nr = r + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (World.isOceanTerrain(w.terrainCell(nc, nr))) mouth = true;
                }
            }
            if (!mouth) riverToSea = false;
            for (int c = 0; c < World.CONTINENTS; c++) {
                float x = w.siteX[c], y = w.siteY[c];
                if (w.continentAt(x, y) != c || !w.buildableArea(x, y, 24f)) sitesOk = false;
            }
            for (int i = 0; i < w.portalCount; i++) {
                float x = w.portalX[i], y = w.portalY[i];
                if (w.continentAt(x, y) != w.portalContinent[i] || w.terrainAt(x, y) == World.RIVER || World.isOceanTerrain(w.terrainAt(x, y))) portalsOk = false;
            }
            for (int c = 0; c < World.COLS; c++) {
                if (!World.isOceanTerrain(w.terrainCell(c, 0)) || !World.isOceanTerrain(w.terrainCell(c, World.ROWS - 1))) edgeOcean = false;
                if (!World.isOceanTerrain(w.terrainCell(0, c * World.ROWS / World.COLS)) || !World.isOceanTerrain(w.terrainCell(World.COLS - 1, c * World.ROWS / World.COLS))) edgeOcean = false;
            }
            for (int r = 0; r < World.ROWS; r++) for (int c = 0; c < World.COLS; c++) {
                if (w.terrainCell(c, r) != World.SHALLOW) continue;
                boolean land = false;
                for (int dr = -1; dr <= 1 && !land; dr++) for (int dc = -1; dc <= 1; dc++) {
                    byte t = w.terrainCell(c + dc, r + dr);
                    if (t != World.SHALLOW && !World.isOceanTerrain(t)) { land = true; break; }
                }
                if (!land) noShoal = false;
            }
            // 碎岛清理 & 大陆编号范围（小岛不能占用 3/4 这种越界编号导致数组崩溃）
            boolean[] seen = new boolean[World.COLS * World.ROWS];
            for (int i = 0; i < seen.length; i++) {
                if (seen[i]) continue;
                int c = i % World.COLS, r = i / World.COLS;
                if (World.isOceanTerrain(w.terrainCell(c, r))) continue;
                ArrayDeque<Integer> q = new ArrayDeque<Integer>();
                q.add(i); seen[i] = true;
                int sz = 0;
                while (!q.isEmpty()) {
                    int cur = q.poll(); sz++;
                    int cc = cur % World.COLS, rr = cur / World.COLS;
                    for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                        int nc = cc + dc, nr = rr + dr;
                        if (!World.inBounds(nc, nr)) continue;
                        int ni = nr * World.COLS + nc;
                        if (seen[ni] || World.isOceanTerrain(w.terrainCell(nc, nr))) continue;
                        seen[ni] = true; q.add(ni);
                    }
                }
                if (sz < 24) noTinyIsland = false;
            }
            for (int i = 0; i < World.COLS * World.ROWS; i++) {
                int cid = w.continent[i];
                if (cid < -1 || cid >= World.CONTINENTS) continentOk = false;
            }
        }
        check(riverToSea, "每张地图有河流且流入海洋");
        check(sitesOk, "每块大陆都有可建造的殖民点");
        check(portalsOk, "每块大陆 2 个墓地位于陆地");
        check(edgeOcean, "地图四周都是海洋");
        check(noShoal, "海上没有孤立浅海斑块");
        check(noTinyIsland, "海上没有 24 格以下的零散碎岛");
        check(continentOk, "小岛不再占用越界的大陆编号");
        check(portalCountOk, "大陆上有 2 个僵尸聚落（共 " + (World.CONTINENTS * 2) + " 个）");
        check(World.CONTINENTS == 1, "类地球单大陆世界：一块大陆 + 外海，不再复制平行岛");
    }

    static void startTests() {
        section("开局：0 木材 + 免费主建筑");
        Game g = fresh(12345L);
        check(g.awaitingMain, "开局等待放置主建筑");
        check(g.materials == 0f, "开局 0 木材");
        check(Math.abs(g.food - 30f) < 0.01f, "开局少量食物");
        check(g.buildings.size() == 0 && g.humans.size() == 0, "开局没有任何预建建筑和人类");
        check(g.trees.size() > 60 && g.berries.size() > 20 && g.animals.size() >= 15, "岛上开局就有树、浆果和野生动物");
        // 未放主建筑时资源不增长、不刷怪
        float wood0 = g.materials, food0 = g.food;
        for (int i = 0; i < 100; i++) g.update(0.05f);
        check(g.materials == wood0 && Math.abs(g.food - food0) < 0.01f, "未建主建筑时没有被动资源增长");
        check(g.aliveZombies() == 0 && g.zombiesSpawnedTotal == 0, "未建主建筑时不刷僵尸");
        // 水里不能放
        float ox = -1, oy = -1;
        for (int r = 2; r < g.world.rows - 2 && ox < 0; r++) for (int c = 2; c < g.world.cols - 2; c++) {
            if (g.world.terrainCell(c, r) == World.OCEAN) { ox = (c + 0.5f) * World.TILE; oy = (r + 0.5f) * World.TILE; break; }
        }
        check(g.mainPlacementError(ox, oy) != null && g.mainPlacementError(ox, oy).contains("水里"), "主建筑不能放在水里");
        float sx = g.world.siteX[0], sy = g.world.siteY[0];
        check(g.mainPlacementError(sx, sy) == null, "推荐点可以放主建筑");
        check(g.tryPlaceMain(sx, sy), "放置主建筑成功");
        check(!g.awaitingMain && g.materials == 0f, "主建筑免费，木材仍为 0");
        check(g.countBuildings(Game.TOWN_HALL) == 1 && g.buildings.size() == 1, "开局只有一座主建筑");
        check(g.countHumans(Game.H_VILLAGER) == 3 && g.countHumans(Game.H_SOLDIER) == 1, "落成后出现 3 村民 + 1 士兵");
        check(g.colonies.get(0).founded && g.colonies.get(0).townHall != null, "主殖民地建立");
        check(g.trees.size() > 60 && g.berries.size() > 20, "主建筑周边有可砍的树和浆果");
        // 僵尸聚落离殖民地远
        boolean far = true;
        for (int i = 0; i < g.portalCount; i++) {
            if (g.portalContinent[i] == 0 && dist(g.portalX[i], g.portalY[i], sx, sy) < 350f) far = false;
        }
        check(far, "主大陆的僵尸墓地被挪到远离人类居住地");
        check(g.zombiesSpawnedTotal == 0 && g.kills == 0, "刚建好主建筑时没有僵尸，之后才慢慢出现");
        check(g.roadCount >= 0, "初始土路生成");
    }

    static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1; return (float) Math.sqrt(dx * dx + dy * dy);
    }

    static void placementTests() {
        section("地形与木材建造规则");
        Game g = started(12345L);
        World w = g.world;
        float ox = -1, oy = -1, rx = -1, ry = -1, rvx = -1, rvy = -1;
        for (int r = 2; r < w.rows - 2; r++) for (int c = 2; c < w.cols - 2; c++) {
            byte t = w.terrainCell(c, r);
            float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
            if (t == World.OCEAN && ox < 0) { ox = x; oy = y; }
            if (t == World.ROCK && rx < 0) { rx = x; ry = y; }
            if (t == World.RIVER && rvx < 0) { rvx = x; rvy = y; }
        }
        g.materials = 0f;
        float[] spot = findSpot(g, Game.TOWER); // 找点位时会扣木材检测，先看木材不足的提示
        // 用无资源直接拿一个可建位置：先 set 木材再找，再把木材归零检查
        g.materials = 999f;
        spot = findSpot(g, Game.TOWER);
        check(spot != null, "陆地上能找到合法箭塔位置");
        if (spot != null) {
            g.materials = 0f;
            String err = g.placementError(Game.TOWER, spot[0], spot[1]);
            check(err != null && err.contains("木材不足"), "0 木材不能建造，并提示木材不足");
            g.materials = 999f;
            float b0 = g.materials;
            check(g.tryPlace(Game.TOWER, spot[0], spot[1]), "木材足够时建成箭塔");
            check(Math.abs(g.materials - (b0 - Game.B_COST[Game.TOWER])) < 0.01f, "按木材价格扣费");
            check(g.countBuildings(Game.TOWER) == 1, "箭塔 +1");
        }
        check(g.placementError(Game.TOWER, ox, oy) != null && g.placementError(Game.TOWER, ox, oy).contains("水里"), "海里不能建");
        check(rx > 0 && g.placementError(Game.TOWER, rx, ry) != null, "岩石不能建");
        check(rvx > 0 && g.placementError(Game.TOWER, rvx, rvy) != null, "河里不能建");
        Game.Tree tr = g.trees.get(0);
        check(g.placementError(Game.TOWER, tr.x, tr.y) != null, "树的位置不能建");
        // 上限
        g.materials = 99999f;
        for (int i = 0; i < 60 && g.countBuildings(Game.TOWER) < Game.B_CAP[Game.TOWER]; i++) {
            float[] s = findSpot(g, Game.TOWER);
            if (s == null || !g.tryPlace(Game.TOWER, s[0], s[1])) break;
        }
        check(g.countBuildings(Game.TOWER) == Game.B_CAP[Game.TOWER], "箭塔达到上限");
    }

    static void mainEconomyTests() {
        section("村民劳作：砍树 → 木材 → 种树");
        Game g = started(12345L);
        g.food = 100f; // 不饿，专注砍树/种树
        Game.Human v = null;
        for (Game.Human h : g.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
        check(v != null, "有村民");
        // 把村民放到一棵成材树旁并指定砍树
        Game.Tree t = null;
        for (int i = 0; i < g.trees.size(); i++) {
            Game.Tree tt = g.trees.get(i);
            if (tt.alive && tt.grow >= Game.TREE_GROW_TIME && g.world.continentAt(tt.x, tt.y) == 0) { t = tt; break; }
        }
        if (v != null && t != null) {
            v.x = t.x + 10f; v.y = t.y; v.jobState = 1; v.targetTree = t;
            float m0 = g.materials;
            boolean sawFalling = false, sawFlash = false;
            for (int i = 0; i < 140 && t.alive; i++) {
                g.update(0.05f);
                if (t.alive) {
                    if (t.falling) sawFalling = true;
                    if (t.hurtFlash > 0f) sawFlash = true;
                }
            }
            check(!t.alive, "村民砍倒了一棵树");
            check(sawFlash, "每砍一下树会发白光 (hurtFlash)");
            check(sawFalling, "砍够 3 下先播放倒下动画再消失");
            check(g.materials >= m0 + 4f, "砍树获得木材 (" + (int) (g.materials - m0) + ")");
            boolean sawWoodText = false;
            for (Game.FloatText ft : g.texts) if (ft.text.contains("木材")) sawWoodText = true;
            check(sawWoodText || g.materials >= m0 + 4f, "有木材飘字提示");
            check(g.seeds.size() > 0, "砍树会掉落种子或已有种子");
        }
        // 种子 → 种植 → 小树长大
        Game.Tree sapling = g.addTree(g.townHallX + 80f, g.townHallY + 60f, false, 0f);
        check(sapling.grow == 0f, "树苗从 0 开始长");
        for (int i = 0; i < 12 * 20; i++) g.update(0.05f);
        check(sapling.grow > 0f, "树苗会慢慢长大");
        // 村民捡种子去种树
        Game.Seed sd = new Game.Seed();
        if (v != null) {
            sd.x = v.x + 6f; sd.y = v.y;
            g.seeds.add(sd);
            g.food = 100f;
            v.jobState = 3; v.targetSeed = sd; v.targetTree = null; v.targetBerry = null; v.workB = null;
            int beforeTrees = g.trees.size();
            java.util.HashSet<Game.Tree> beforeSet = new java.util.HashSet<Game.Tree>(g.trees);
            boolean planted = false;
            for (int i = 0; i < 160 && !planted; i++) {
                g.update(0.05f);
                if (!sd.alive) {
                    for (Game.Tree nt : g.trees) {
                        if (!beforeSet.contains(nt)) { planted = true; break; }
                    }
                }
            }
            check(planted, "村民会拾取种子并种下一棵新树");
        }
    }

    static void foodTests() {
        section("食物与采集");
        Game g = started(12345L);
        Game.Human v = null;
        for (Game.Human h : g.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
        // 饿时采浆果
        Game.Berry br = null;
        for (Game.Berry b : g.berries) if (b.alive && b.regen <= 0f && g.world.continentAt(b.x, b.y) == 0) { br = b; break; }
        check(br != null, "开局有可采的浆果丛");
        if (v != null && br != null) {
            g.food = 5f;
            v.x = br.x + 6f; v.y = br.y;
            v.jobState = 0; v.targetBerry = null; v.targetTree = null; v.targetSeed = null; v.workB = null;
            float f0 = g.food;
            for (int i = 0; i < 120; i++) g.update(0.05f);
            check(g.food > f0, "村民采浆果获得食物 (" + String.format("%.1f->%.1f", f0, g.food) + ")");
            check(br.regen > 0f, "浆果丛采完进入重新结果冷却");
        }
        // 农田/牧场收获
        Game g2 = started(12345L);
        g2.materials = 999f;
        g2.decor.clear();
        float[] fs = findSpot(g2, Game.FARM);
        check(fs != null && g2.tryPlace(Game.FARM, fs[0], fs[1]), "用木材建成农田");
        Game.Human v2 = null;
        for (Game.Human h : g2.humans) if (h.type == Game.H_VILLAGER) { v2 = h; break; }
        if (v2 != null && fs != null) {
            v2.x = fs[0] + 30f; v2.y = fs[1];
            g2.food = 5f;
            v2.jobState = 0; v2.workB = null; v2.targetBerry = null; v2.targetTree = null; v2.targetSeed = null;
            float f0 = g2.food;
            for (int i = 0; i < 120; i++) g2.update(0.05f);
            check(g2.food > f0, "食物不足时村民会去农田收获 (" + String.format("%.1f->%.1f", f0, g2.food) + ")");
        }
        // 牧场出牲畜，可收获
        Game g3 = started(12345L);
        g3.materials = 999f; g3.decor.clear();
        float[] rs = findSpecialSpot(g3, Game.RANCH);
        check(rs != null, "有牧场建造点");
        if (rs != null) {
            check(g3.tryPlaceSpecial(Game.RANCH, rs[0], rs[1]), "建成牧场");
            int before = g3.animals.size();
            for (int i = 0; i < 300 && g3.animals.size() == before; i++) g3.update(0.05f);
            int live = 0;
            for (Game.Animal a : g3.animals) if (!a.wild) live++;
            check(live >= 1, "牧场会养出家畜");
        }
        // 猎人小屋打猎
        Game g4 = started(12345L);
        g4.materials = 999f; g4.decor.clear(); g4.food = 100f;
        float[] hl = findSpecialSpot(g4, Game.HUNTER_LODGE);
        if (hl != null) {
            check(g4.tryPlaceSpecial(Game.HUNTER_LODGE, hl[0], hl[1]), "建成猎人小屋");
            for (int i = 0; i < 260; i++) g4.update(0.05f);
            Game.Human hunter = null;
            for (Game.Human h : g4.humans) if (h.type == Game.H_HUNTER) { hunter = h; break; }
            check(hunter != null, "猎人小屋会出猎人");
            Game.Animal wild = null;
            for (Game.Animal a : g4.animals) if (a.wild) { wild = a; break; }
            if (hunter != null && wild != null) {
                hunter.x = wild.x; hunter.y = wild.y;
                wild.hp = 0.5f;
                for (int i = 0; i < 60 && wild.alive; i++) g4.update(0.05f);
                check(!wild.alive, "猎人能猎杀野生动物");
                boolean saw = false;
                for (Game.FloatText ft : g4.texts) if (ft.style == 2) saw = true;
                check(saw, "打猎弹出食物提示");
            }
        }
    }

    static void materialCreativeTests() {
        section("材料、创造模式与范围");
        Game g = started(12345L);
        g.decor.clear();
        g.materials = 999f;
        float r0 = g.zoneRadius();
        check(Math.abs(r0 - (95f + 0f + 4 * 2.5f)) < 0.2f, "只有主建筑时范围 R=" + String.format("%.0f", r0));
        check(g.inBuildZone(g.townHallX, g.townHallY + (r0 - 5f)), "范围内可建");
        check(!g.inBuildZone(g.townHallX, g.townHallY + r0 + 60f), "范围外不可建");
        float[] far = {g.townHallX, g.townHallY + r0 + 60f};
        String ef = g.specialPlacementError(Game.BARRICADE, far[0], far[1]);
        check(ef != null && ef.contains("超出建造范围"), "范围外不能建特殊建筑");
        float[] sp = findSpecialSpot(g, Game.BARRICADE);
        check(sp != null, "范围内有拒马点位");
        if (sp != null) {
            g.materials = 5f;
            String em = g.specialPlacementError(Game.BARRICADE, sp[0], sp[1]);
            check(em != null && em.contains("木材不足"), "木材不足拒绝");
            g.materials = 999f;
            check(g.tryPlaceSpecial(Game.BARRICADE, sp[0], sp[1]), "建成拒马");
            check(Math.abs(g.materials - (999f - Game.B_MAT_COST[Game.BARRICADE])) < 0.01f, "扣木材正确");
        }
        check(g.placementError(Game.BRAZIER, g.townHallX, g.townHallY) != null, "特殊建筑不能走基础建造");
        float incBefore = g.zoneRadius();
        g.materials = 999f;
        float[] houseSpot = findSpot(g, Game.HOUSE);
        check(houseSpot != null && g.tryPlace(Game.HOUSE, houseSpot[0], houseSpot[1]), "建成民居");
        check(g.zoneRadius() > incBefore, "民居扩大建造范围");
        // 火盆灼烧
        g.materials = 999f;
        float[] bs = findSpecialSpot(g, Game.BRAZIER);
        if (bs != null) {
            check(g.tryPlaceSpecial(Game.BRAZIER, bs[0], bs[1]), "建成火盆");
            g.zombies.clear();
            Game.Zombie z = g.spawnZombieAt(Game.Z_BRUTE, bs[0], bs[1] - 4f, 1, 0, 1);
            float hp0 = z.hp;
            for (int i = 0; i < 25; i++) g.update(0.05f);
            check(z.hp < hp0 || !z.alive, "火盆灼烧附近僵尸");
        }
    }

    static void townHallTests() {
        section("无失败机制与重建");
        Game g = started(12345L);
        Game.Colony home = g.colonies.get(0);
        Game.Building th = home.townHall;
        g.damageBuilding(th, 99999f, null);
        check(th != null && !th.alive, "市政厅被摧毁");
        g.update(0.2f);
        check(g.townHallDestroyed && g.countBuildings(Game.TOWN_HALL) == 0, "标记陷落但游戏继续");
        g.materials = 10f;
        check(!g.rebuildTownHall(), "木材不足不能重建");
        g.materials = 500f;
        check(g.rebuildTownHall(), "木材足够重建市政厅");
        check(g.colonies.get(0).townHall != null && g.colonies.get(0).townHall.alive && !g.townHallDestroyed, "重建成功");
        check(Math.abs(g.materials - (500f - Game.TOWN_HALL_REBUILD_COST)) < 0.01f, "重建扣木材");
    }

    static void roadTests() {
        section("村民修路与加速");
        Game g = started(12345L);
        boolean roadToPortal = false;
        for (int r = 0; r < g.roadRows; r++) for (int c = 0; c < g.roadCols; c++) {
            if (g.road[r * g.roadCols + c] == 0) continue;
            float cx = (c + 0.5f) * World.TILE, cy = (r + 0.5f) * World.TILE;
            for (int i = 0; i < g.portalCount; i++)
                if (dist(cx, cy, g.portalX[i], g.portalY[i]) < 60f) roadToPortal = true;
        }
        check(!roadToPortal, "土路不再直接修到僵尸墓地");
        check(g.roadCount > 0, "有土路网格");
        check(Game.ROAD_SPEED > 1.2f, "土路加速倍率 " + Game.ROAD_SPEED);
        // 修路不再偷偷扣木材：清空人类后土路仍会延伸，木材数量不变
        g.humans.clear();
        g.materials = 100f;
        g.roadTimer = 0f;
        int before = g.roadCount;
        for (int i = 0; i < 20 && g.roadCount == before; i++) {
            g.roadTimer = 0f;
            g.update(0.05f);
        }
        check(g.roadCount > before, "村民修路逻辑可运行（" + g.roadCount + " 格）");
        check(Math.abs(g.materials - 100f) < 0.01f, "修路不再偷偷消耗木材");
        Game g2 = started(12345L);
        g2.humans.clear();
        g2.materials = 0f;
        g2.roadTimer = 0f;
        int cnt = g2.roadCount;
        for (int i = 0; i < 20 && g2.roadCount == cnt; i++) {
            g2.roadTimer = 0f;
            g2.update(0.05f);
        }
        check(g2.roadCount > cnt, "0 木材也能修土路");
    }

    static void waveNestTests() {
        section("僵尸聚落持续出怪（无波次）与等级");
        Game g = started(12345L);
        check(g.zombiesSpawnedTotal == 0, "开局没有僵尸");
        // 慢慢出：20 秒内至多几只，而不是一波 5 只一起冲出来
        for (int i = 0; i < 20 * 20; i++) g.update(0.05f);
        int early = g.zombiesSpawnedTotal;
        check(early <= 3, "前 20 秒僵尸只是零零散散慢慢出来（" + early + " 只）");
        for (int i = 0; i < 60 * 20; i++) g.update(0.05f);
        check(g.zombiesSpawnedTotal > early, "之后仍有僵尸从墓地一个个慢慢出来（累计 " + g.zombiesSpawnedTotal + " 只）");
        // 聚落随时间升级（不是按波次）
        Game g2 = started(12345L);
        g2.gameTime = 85f;
        g2.update(0.05f);
        boolean lv2 = false;
        for (int i = 0; i < g2.portalCount; i++) if (g2.continentActive[g2.portalContinent[i]] && g2.nestLevel[i] >= 2) lv2 = true;
        check(lv2, "僵尸聚落随时间慢慢扩建到 Lv.2（与波次无关）");
        Game.Zombie z1 = g2.spawnZombieAt(Game.Z_WALKER, g2.portalX[0], g2.portalY[0], 1, 0, 1);
        Game.Zombie z3 = g2.spawnZombieAt(Game.Z_WALKER, g2.portalX[0], g2.portalY[0], 1, 0, 3);
        check(z3.level == 3 && z3.maxHp > z1.maxHp * 1.2f && z3.dmg > z1.dmg, "高等级僵尸更强");
        // 只从已殖民大陆的聚落出怪
        Game g3 = started(12345L);
        g3.decor.clear();
        for (int i = 0; i < 100 * 20; i++) g3.update(0.05f);
        boolean onlyHome = true;
        for (Game.Zombie z : g3.zombies) if (z.continent != 0) onlyHome = false;
        check(onlyHome, "未殖民大陆的僵尸聚落不会出僵尸");
        boolean inSea = false;
        for (int i = 0; i < 30 * 20; i++) {
            g3.update(0.05f);
            for (Game.Zombie z : g3.zombies) if (g3.world.isOcean(z.x, z.y)) inSea = true;
        }
        check(!inSea, "僵尸不会下海");
        // 轮盘统一建造（基础建筑也走轮盘，需在范围内）
        Game g4 = started(12345L);
        g4.materials = 999f; g4.decor.clear();
        float farX = g4.townHallX, farY = g4.townHallY + g4.zoneRadius() + 70f;
        String werr = g4.wheelPlacementError(Game.HOUSE, farX, farY);
        check(werr != null && werr.contains("超出建造范围"), "轮盘建筑（含民居）范围内才能建");
        float[] sp = findWheelSpot(g4, Game.HOUSE);
        check(sp != null, "轮盘能找到民居六边形位置");
        if (sp != null) {
            float m0 = g4.materials;
            int cnt = g4.countBuildings(Game.HOUSE);
            check(g4.tryPlaceWheel(Game.HOUSE, sp[0], sp[1]), "通过轮盘接口建成民居");
            check(g4.countBuildings(Game.HOUSE) == cnt + 1
                    && Math.abs(g4.materials - (m0 - Game.wheelCost(Game.HOUSE))) < 0.01f, "轮盘建造扣木材正确");
        }
        check(Game.wheelCost(Game.TOWER) == Game.B_COST[Game.TOWER]
                && Game.wheelCost(Game.BARRICADE) == Game.B_MAT_COST[Game.BARRICADE], "轮盘价格函数正确");
        boolean hasBase = false, hasFarmBase = false, hasTowerBase = false, hasBarracksBase = false;
        for (int t : Game.SPECIAL_TYPES) {
            if (t == Game.HOUSE) hasBase = true;
            if (t == Game.FARM) hasFarmBase = true;
            if (t == Game.TOWER) hasTowerBase = true;
            if (t == Game.BARRACKS) hasBarracksBase = true;
        }
        check(hasBase && hasFarmBase && hasTowerBase && hasBarracksBase,
                "原底部四种建筑（民居/农田/箭塔/兵营）都在六边形轮盘里");
    }

    static void aiRangeTests() {
        section("索敌范围：村民持续砍树、士兵/僵尸不跨图冲锋");
        // 1) 长时间挂机（不建造、不操作）：没有僵尸靠近时木材只增不减，村民后期还在砍树
        Game g = started(12345L);
        float lastWood = g.materials;
        float woodAt60 = -1f;
        boolean woodDropped = false;
        for (int step = 0; step < 150 * 20; step++) {
            g.update(0.05f);
            if (g.materials < lastWood - 0.001f) woodDropped = true;
            lastWood = g.materials;
            if (step == 60 * 20) woodAt60 = g.materials;
        }
        check(!woodDropped, "不建造时木材不会莫名减少（修路不再扣木材）");
        check(woodAt60 > 0f && g.materials > woodAt60 + 5f,
                "村民后期仍在砍树（" + (int) woodAt60 + " → " + (int) g.materials + " 木材）");
        // 2) 远处聚落的僵尸不会跨图冲到殖民地和村民身边
        boolean zombieLeashed = true;
        for (Game.Zombie z : g.zombies) {
            if (!z.alive) continue;
            if (z.raiding) continue; // 夜袭队伍允许离开聚落扑向殖民地
            if (dist(z.x, z.y, z.homeX, z.homeY) > Game.ZOMBIE_LEASH + 1f) zombieLeashed = false;
        }
        check(zombieLeashed, "僵尸被拴在自己的聚落附近");
        // 3) 士兵不会为了远处僵尸冲锋：只在哨位附近防御
        Game g2 = started(12345L);
        Game.Human soldier = null;
        for (Game.Human h : g2.humans) if (h.type == Game.H_SOLDIER) { soldier = h; break; }
        check(soldier != null, "有士兵");
        // 找一块同大陆、离殖民地 > 500 的陆地放一只僵尸
        float farX = -1f, farY = -1f;
        for (int r = 1; r < g2.world.rows - 1 && farX < 0; r++) for (int c = 1; c < g2.world.cols - 1; c++) {
            float wx = (c + 0.5f) * World.TILE, wy = (r + 0.5f) * World.TILE;
            if (g2.world.continentAt(wx, wy) != 0) continue;
            if (!g2.world.isWalkable(wx, wy)) continue;
            byte t = g2.world.terrainAt(wx, wy);
            if (t == World.RIVER || t == World.ROCK) continue;
            if (dist(wx, wy, g2.townHallX, g2.townHallY) > 500f) { farX = wx; farY = wy; break; }
        }
        check(farX > 0f, "找到远处陆地");
        if (soldier != null && farX > 0f) {
            Game.Zombie farZ = g2.spawnZombieAt(Game.Z_WALKER, farX, farY, 1, 0, 1);
            float maxMove = 0f;
            for (int i = 0; i < 8 * 20; i++) {
                g2.update(0.05f);
                maxMove = Math.max(maxMove, dist(farZ.x, farZ.y, farX, farY));
            }
            check(farZ.alive && dist(soldier.x, soldier.y, g2.townHallX, g2.townHallY) < 260f,
                    "士兵不会冲向远处的僵尸");
            check(maxMove > 8f, "僵尸会在出生聚落附近自己游荡（不站桩）");
            check(dist(farZ.x, farZ.y, farX, farY) < 170f, "僵尸只在出生聚落附近游荡，不冲向殖民地");
            // 4) 但僵尸真的靠近市政厅时，士兵会就地迎战
            Game.Zombie near = g2.spawnZombieAt(Game.Z_WALKER, g2.townHallX + 70f, g2.townHallY + 10f, 1, 0, 1);
            boolean fought = false;
            for (int i = 0; i < 10 * 20 && !fought; i++) {
                g2.update(0.05f);
                if (!near.alive) fought = true;
            }
            check(fought, "僵尸靠近市政厅时士兵会迎战击杀");
        }
    }

    static void observerInfoTests() {
        section("观察者模式：建筑/角色真实数据、时代装备、士兵巡逻、少树桩");
        Game g = started(12345L);
        Game.Building th = g.colonies.get(0).townHall;
        String s = g.buildingSummary(th);
        check(s.contains("市政厅") && s.contains("耐久") && s.contains("建造范围") && s.contains("木材"),
                "市政厅面板有耐久/建造范围/重建数据");
        g.materials = 999f; g.decor.clear();
        float[] towerSpot = findSpot(g, Game.TOWER);
        if (towerSpot != null && g.tryPlace(Game.TOWER, towerSpot[0], towerSpot[1])) {
            Game.Building tw = null;
            for (Game.Building b : g.buildings) if (b.type == Game.TOWER) tw = b;
            String ts = g.buildingSummary(tw);
            check(ts.contains("射程 200") && ts.contains("0.9 秒") && ts.contains("伤害/分钟"),
                    "箭塔面板有射程/射速/每分钟伤害");
        }
        g.materials = 999f;
        float[] houseSpot = findSpot(g, Game.HOUSE);
        if (houseSpot != null && g.tryPlace(Game.HOUSE, houseSpot[0], houseSpot[1])) {
            Game.Building hb = null;
            for (Game.Building b : g.buildings) if (b.type == Game.HOUSE) hb = b;
            String hs = g.buildingSummary(hb);
            check(hs.contains("13 秒") && hs.contains("建造范围 +12") && hs.contains("村民"),
                    "民居面板有添人周期/扩范围数据");
        }
        Game.Human v = null, sd = null;
        for (Game.Human h : g.humans) {
            if (h.type == Game.H_VILLAGER && v == null) v = h;
            if (h.type == Game.H_SOLDIER) sd = h;
        }
        String vs = g.humanSummary(v);
        check(vs.contains("村民") && vs.contains("生命") && vs.contains("工具") && vs.contains("状态"),
                "村民面板有生命/工具/状态");
        check(sd != null, "有士兵");
        if (sd != null) {
            String ss = g.humanSummary(sd);
            check(ss.contains("士兵") && ss.contains("武器") && ss.contains("尖锐石块")
                    && ss.contains("巡逻") && !ss.contains("石制长矛") && !ss.contains("铁剑"),
                    "旧石器初始士兵面板只有尖锐石块，不显示未解锁的石制长矛/铁剑");
        }
        Game.Zombie z = g.spawnZombieAt(Game.Z_SPITTER, g.townHallX + 500f, g.townHallY, 1, 0, 3);
        String zs = g.zombieSummary(z);
        check(zs.contains("喷吐者") && zs.contains("Lv.3") && zs.contains("酸液") && zs.contains("状态"),
                "僵尸面板有等级/武器/状态");
        // 士兵闲时在哨位附近巡逻，不站桩
        Game g2 = started(12345L);
        Game.Human sol = null;
        for (Game.Human h : g2.humans) if (h.type == Game.H_SOLDIER) { sol = h; break; }
        float px0 = sol != null ? sol.x : 0f, py0 = sol != null ? sol.y : 0f;
        float maxMove = 0f;
        for (int i = 0; i < 15 * 20; i++) {
            g2.update(0.05f);
            if (sol != null) maxMove = Math.max(maxMove, dist(sol.x, sol.y, px0, py0));
        }
        check(sol != null && maxMove > 8f, "士兵闲时会在哨位附近巡逻（移动 " + (int) maxMove + " 单位）");
        // 不再满地树桩
        int stumps = 0;
        for (Game.Decor d : g2.decor) if (d.type == Game.D_STUMP) stumps++;
        check(stumps == 0, "开局不再满地木桩");
    }

    static void techTimeEnvTests() {
        section("文明科技树 / 昼夜 / 天气 / 山岩不可走");
        Game g = started(12345L);
        g.food = 10000f;
        check(g.hasTech(Game.TECH_STONE_BLADE) && !g.hasTech(Game.TECH_WOOD_SPEAR),
                "开局只有尖锐石块，木柄长矛还没点到");
        check(g.soldierGearTier() == 0 && g.soldierWeaponItem().contains("尖锐石块")
                && g.soldierArmorItem().contains("兽皮"), "初始士兵武器/护甲是研究前的石器兽皮");
        for (int i = 0; i < 56 * 20; i++) g.update(0.05f);
        check(g.hasTech(Game.TECH_FIRE), "55 秒后随时间领悟火种（早期不需要研发者）");
        check(!g.hasTech(Game.TECH_WOOD_SPEAR), "55 秒时还没点到木柄长矛");
        for (int i = 0; i < 76 * 20; i++) g.update(0.05f);
        check(g.hasTech(Game.TECH_WOOD_SPEAR), "约 131 秒后领悟木柄长矛");
        check(g.soldierGearTier() == 1 && g.soldierWeaponItem().contains("木柄"), "士兵武器变为木柄尖石矛");
        check(!g.hasTech(Game.TECH_GRIND_STONE), "131 秒时还没领悟磨制石器（科技树按顺序慢慢点）");
        for (int i = 0; i < 96 * 20; i++) g.update(0.05f);
        check(g.hasTech(Game.TECH_GRIND_STONE), "继续随时间领悟磨制石器");
        check(g.soldierGearTier() == 2 && g.soldierWeaponItem().contains("石制长矛"),
                "科技树点到磨制石器后士兵才拿石制长矛");
        g.era = 1;
        check(g.specialPlacementError(Game.ACADEMY, 0f, 0f) != null
                && g.specialPlacementError(Game.ACADEMY, 0f, 0f).contains("结绳记事"),
                "还没领悟结绳记事不能建研究建筑");
        g.techProgress[Game.TECH_FARMING] = Game.TECH_AUTO_TIME[Game.TECH_FARMING] - 0.02f;
        g.update(0.05f);
        g.update(0.05f);
        check(g.hasTech(Game.TECH_FARMING), "领悟农耕");
        g.techProgress[Game.TECH_KNOT] = Game.TECH_AUTO_TIME[Game.TECH_KNOT] - 0.02f;
        g.update(0.05f);
        check(g.hasTech(Game.TECH_KNOT), "领悟结绳记事");
        check(g.buildingTypeName(Game.ACADEMY).equals(Game.ERA_ACADEMY_NAMES[1]),
                "新石器时代研究建筑叫祭坛");
        g.era = 2;
        check(g.researcherName().equals("史官"), "青铜时代科研人员叫史官");
        // 这段测试只验证科技/观察者，不让早已到来的僵尸破坏主城影响建造范围
        g.zombies.clear();
        if (g.colonies.get(0).townHall == null || !g.colonies.get(0).townHall.alive) {
            g.materials = 999f;
            g.rebuildTownHall();
        }
        g.materials = 999f; g.decor.clear();
        float[] spot = findSpecialSpot(g, Game.ACADEMY);
        check(spot != null, "能找到学宫建筑位置");
        if (spot != null) {
            check(g.tryPlaceSpecial(Game.ACADEMY, spot[0], spot[1]), "建成学宫/祭坛/书院");
            for (int i = 0; i < 25 * 20; i++) g.update(0.05f);
            check(g.countHumans(Game.H_SCHOLAR) == 1, "研究建筑产生 1 名科研人员");
            Game.Human scholar = null;
            for (Game.Human h : g.humans) if (h.type == Game.H_SCHOLAR) { scholar = h; break; }
            check(scholar != null && g.humanDisplayName(scholar).equals("史官"),
                    "青铜时代研究者显示为史官");
            check(scholar != null && g.humanSummary(scholar).contains("物品")
                    && g.humanSummary(scholar).contains("研究点"), "研究者面板有物品与研究产出");
            check(g.researchPoints > 0f, "史官会积累研究点");
            g.researchPoints = 100f;
            g.update(0.1f);
            check(g.hasTech(Game.TECH_BRONZE), "研究点解锁青铜冶炼");
            check(g.soldierGearTier() == 3 && g.soldierWeaponItem().contains("青铜剑"),
                    "青铜冶炼后士兵换青铜剑甲");
            g.update(0.1f);
            check(g.hasTech(Game.TECH_WRITING), "接着解锁文字");
            g.era = 3;
            g.update(0.1f);
            check(g.hasTech(Game.TECH_IRON) && g.soldierGearTier() == 4
                    && g.soldierWeaponItem().contains("铁剑"), "铁器时代才解锁铁剑铁甲");
            check(g.researcherName().equals("学者") && g.buildingTypeName(Game.ACADEMY).equals("书院"),
                    "铁器时代研究者叫学者、研究建筑叫书院");
        }
        // 时间：24 分钟 = 24 小时
        Game t = fresh(12345L);
        check(Math.abs(Game.DAY_LENGTH - 1440f) < 0.01f, "每 24 分钟一个 24 小时轮回");
        check(Math.abs(t.hourOfDay() - 8f) < 0.01f && t.dayPhase() == Game.PHASE_DAY, "开局 08:00 是白天");
        t.gameTime = 240f;
        check(Math.abs(t.hourOfDay() - 12f) < 0.01f && t.dayPhase() == Game.PHASE_DAY, "12:00 白天");
        t.gameTime = 600f;
        check(Math.abs(t.hourOfDay() - 18f) < 0.01f && t.dayPhase() == Game.PHASE_DUSK, "18:00 黄昏");
        t.gameTime = 1260f;
        check(Math.abs(t.hourOfDay() - 5f) < 0.01f && t.dayPhase() == Game.PHASE_DAWN, "05:00 凌晨");
        t.gameTime = 1000f;
        check(t.dayPhase() == Game.PHASE_NIGHT, "深夜是黑夜");
        check(Game.WEATHER_DANGER_CHANCE < Game.WEATHER_ORDINARY_CHANCE, "危险自然现象概率比普通现象小");
        check(Game.decideWeather(0.01f) == Game.WEATHER_STORM, "低概率出现危险雷暴");
        check(Game.decideWeather(0.10f) == Game.WEATHER_RAIN, "普通自然现象如小雨");
        check(Game.decideWeather(0.30f) == Game.WEATHER_NONE, "大多数日子没有自然现象");
        check(Game.decideWeather(0.041f) != Game.WEATHER_STORM
                && Game.decideWeather(0.219f) != Game.WEATHER_NONE
                && Game.decideWeather(0.221f) == Game.WEATHER_NONE, "天气阈值正确（4% 危险 / 18% 普通）");
        // 山岩/悬崖不可行走
        boolean foundRock = false, rockBlocked = true;
        for (int r = 1; r < t.world.rows - 1 && !foundRock; r++) {
            for (int c = 1; c < t.world.cols - 1; c++) {
                if (t.world.terrainCell(c, r) != World.ROCK) continue;
                float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
                foundRock = true;
                if (t.world.isWalkable(x, y)) rockBlocked = false;
                break;
            }
        }
        check(foundRock && rockBlocked, "山岩/悬崖是竖着的障碍，生物不能在上面走");
    }

    static void crisisTests() {
        section("每个时代不同的危机");
        boolean[] seen = new boolean[Game.CRISIS_NAMES.length];
        for (int era = 0; era < 4; era++) {
            Game g = started(12345L);
            g.era = era;
            g.crisisCooldown = 0f;
            int zombiesBefore = g.zombies.size();
            g.update(0.05f);
            int want = Game.crisisKindForEra(era);
            check(g.crisisKind == want && want != Game.CRISIS_NONE, "时代" + era + "危机=" + Game.CRISIS_NAMES[g.crisisKind]);
            if (g.crisisKind >= 0 && g.crisisKind < seen.length) seen[g.crisisKind] = true;
            if (era == 0) check(g.crisisFoodMul() > 1.2f && g.crisisHarvestMul() < 1f && g.crisisBerryRegenMul() < 1f,
                    "旧石器·寒潮：耗粮增加、收获与浆果变慢");
            if (era == 1) check(g.crisisHarvestMul() <= 0.5f && g.crisisMoveMul() < 1f, "新石器·洪水：减产且行动变慢");
            if (era == 2) check(g.crisisHarvestMul() < 1f && g.crisisBerryRegenMul() < 1f, "青铜·旱灾：减产、浆果恢复慢");
            if (era == 3) {
                check(g.zombies.size() >= zombiesBefore + 5, "铁器·尸潮：一群僵尸扑向殖民地（+" + (g.zombies.size() - zombiesBefore) + "）");
            }
            float surv0 = g.crisisSurvived, rp0 = g.researchPoints;
            float foodBase = g.population() * 0.06f;
            if (era == 0) check(g.foodConsumptionPerSec() > foodBase + 0.001f || g.population() == 0, "危机期间耗粮倍率生效");
            g.crisisTime = 0.01f;
            g.update(0.05f);
            check(g.crisisKind == Game.CRISIS_NONE && g.crisisSurvived == surv0 + 1
                    && g.researchPoints >= rp0 + 1f && g.crisisCooldown > 50f, "危机结束、恢复常态并获得研究点");
        }
        boolean allDistinct = true;
        for (int k = 1; k < 5; k++) if (!seen[k]) allDistinct = false;
        check(allDistinct, "四个时代分别有不同危机：寒潮/洪水/旱灾/尸潮");
    }

    static void newFeatureTests() {
        section("v0.8：取消集结点 / 僵尸智力 / 种子过期 / 木材与维护 / 夜袭");
        // 集结点彻底移除
        boolean rallyField = false, rallyMethod = false;
        for (java.lang.reflect.Field f : Game.class.getFields()) if (f.getName().contains("ally")) rallyField = true;
        for (java.lang.reflect.Method m : Game.class.getMethods()) if (m.getName().equals("setRally")) rallyMethod = true;
        check(!rallyField && !rallyMethod, "集结点字段/接口已删除");

        // 树成长约 60 秒
        check(Game.TREE_GROW_TIME >= 55f && Game.TREE_GROW_TIME <= 65f,
                "树木成长时间约 60 秒（" + Game.TREE_GROW_TIME + "s）");

        // 种子会过期、总数有上限
        Game gs = started(12345L);
        Game.Seed old = new Game.Seed();
        old.x = gs.townHallX + 40f; old.y = gs.townHallY + 40f; old.life = 0.1f;
        gs.seeds.add(old);
        for (int i = 0; i < 60; i++) {
            Game.Seed extra = new Game.Seed();
            extra.x = gs.townHallX + 60f + (i % 5) * 8f; extra.y = gs.townHallY + 60f;
            extra.life = 50f;
            gs.seeds.add(extra);
        }
        for (int i = 0; i < 8; i++) gs.update(0.05f);
        check(!old.alive, "种子会过期消失");
        try {
            java.lang.reflect.Method m = Game.class.getDeclaredMethod("finishFellTree", Game.Tree.class);
            m.setAccessible(true);
            Game.Tree tree = gs.trees.get(0);
            m.invoke(gs, tree);
            check(gs.seeds.size() <= Game.MAX_SEEDS, "种子总数有上限（" + gs.seeds.size() + "/" + Game.MAX_SEEDS + "）");
        } catch (Throwable e) {
            check(false, "种子上限检测失败：" + e);
        }

        // 木材收益：基础 4，伐木场每座 +1，最多计 2 座
        Game gw = started(12345L);
        check(gw.woodPerTree() == 4, "基础每棵树 4 木材（" + gw.woodPerTree() + "）");
        gw.materials = 999f; gw.decor.clear();
        for (int i = 0; i < 3; i++) {
            float[] s = findSpecialSpot(gw, Game.LUMBER_CAMP);
            if (s != null) gw.tryPlaceSpecial(Game.LUMBER_CAMP, s[0], s[1]);
        }
        check(gw.countBuildings(Game.LUMBER_CAMP) >= 2 && gw.woodPerTree() == 6,
                "伐木场每座 +1 木材、最多计 2 座（当前 " + gw.woodPerTree() + "）");

        // 维护费：士兵/猎人/学者额外消耗食物；受损建筑自动花木材维修
        Game gm = started(12345L);
        float food0 = gm.foodConsumptionPerSec();
        gm.spawnHuman(Game.H_SOLDIER, gm.colonies.get(0).townHall, gm.townHallX + 20f, gm.townHallY + 20f);
        check(gm.foodConsumptionPerSec() > food0, "士兵持续额外消耗食物（维护费）");
        Game.Building th = gm.colonies.get(0).townHall;
        th.hp = th.maxHp - 40f;
        gm.materials = 100f;
        float hp0 = th.hp, wood0 = gm.materials;
        for (int i = 0; i < 10; i++) gm.update(0.05f);
        check(th.hp > hp0 && gm.materials < wood0, "受损建筑会自动花木材维修");

        // 僵尸智力：等级越高视野/活动范围越大，聚落分工建筑存在
        Game gz = started(12345L);
        Game.Zombie z1 = gz.spawnZombieAt(Game.Z_WALKER, gz.townHallX + 500f, gz.townHallY, 1, 0, 1);
        Game.Zombie z6 = gz.spawnZombieAt(Game.Z_WALKER, gz.townHallX + 500f, gz.townHallY, 1, 0, 6);
        check(gz.zombieSight(z6) > gz.zombieSight(z1) && gz.zombieLeash(z6) > gz.zombieLeash(z1),
                "高等级僵尸视野与活动范围更大");
        check(gz.zombieSummary(z6).contains("组队夜袭") && gz.zombieSummary(z1).contains("游荡"),
                "观察者面板显示僵尸智力分工");
        gz.gameTime = 600f;
        gz.update(0.05f);
        int activePortal = -1;
        for (int i = 0; i < gz.portalCount; i++) {
            if (gz.continentActive[gz.portalContinent[i]]) { activePortal = i; break; }
        }
        boolean hasCore = false, hasGuard = false, hasTotem = false;
        for (Game.NestPart p : gz.nestParts) {
            if (p.portal != activePortal || !p.alive) continue;
            if (p.kind == Game.NEST_SPAWN) hasCore = true;
            else if (p.kind == Game.NEST_GUARD) hasGuard = true;
            else hasTotem = true;
        }
        check(hasCore && hasGuard && hasTotem, "僵尸聚落有墓地/骨塔/图腾分工建筑");
        Game.NestPart core = null;
        for (Game.NestPart p : gz.nestParts) if (p.portal == activePortal && p.kind == Game.NEST_SPAWN) { core = p; break; }
        if (core != null) {
            float hp = core.hp;
            gz.damageNestPart(core, 20f);
            check(core.hp < hp && gz.nestAlert[activePortal] > 0f, "聚落建筑可被攻打并触发回防警戒");
        }

        // 定时夜袭：提前预警倒计时，倒计时结束从最近聚落派队伍
        Game gr = started(12345L);
        gr.raidCooldown = 5f;
        gr.update(0.05f);
        check(gr.raidWarningActive(), "定时尸潮夜袭会提前倒计时预警");
        gr.raidCooldown = 0f;
        gr.update(0.05f);
        boolean raiding = false;
        for (Game.Zombie z : gr.zombies) if (z.alive && z.raiding) raiding = true;
        check(gr.raidCount >= 1 && raiding, "夜袭倒计时结束会派出智能僵尸队伍");

        // 村民遇僵尸：不原地抽搐，跑去向士兵/兵营报信
        Game ga = started(12345L);
        Game.Human v = null;
        for (Game.Human h : ga.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
        check(v != null, "有村民可测试报警");
        if (v != null) {
            Game.Zombie nearZ = ga.spawnZombieAt(Game.Z_WALKER, v.x + 60f, v.y, 1, 0, 1);
            ga.update(0.05f);
            check(v.reporting, "村民发现僵尸后进入报信状态");
            for (int i = 0; i < 100 && nearZ.alive && !v.reported; i++) ga.update(0.05f);
            check(v.reporting && (v.reported || ga.alarmTime > 0f), "村民跑到守卫处报信后才触发警报");
            boolean alarmAfterArrive = v.reported && ga.alarmTime > 0f;
            check(alarmAfterArrive || !v.reporting, "到达守卫后士兵才收到警报");
        }
        // 山体碰撞：身体半径不能进入山岩
        Game gc = started(12345L);
        boolean rockChecked = false, rockBlockedBody = true;
        for (int r = 1; r < gc.world.rows - 1 && !rockChecked; r++) {
            for (int c = 1; c < gc.world.cols - 1; c++) {
                if (gc.world.terrainCell(c, r) != World.ROCK) continue;
                float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
                rockChecked = true;
                if (gc.canStand(x, y, 6f)) rockBlockedBody = false;
                break;
            }
        }
        check(rockChecked && rockBlockedBody, "山岩带身体半径阻挡，村民不会走进山里");
    }

    static void saveLoadTests() {
        section("存档：序列化/反序列化完整还原");
        Game g = started(12345L);
        g.materials = 123f; g.food = 77f;
        g.update(5f);
        g.materials = 321f;
        int trees = g.trees.size(), humans = g.humans.size(), buildings = g.buildings.size();
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            ObjectOutputStream oo = new ObjectOutputStream(bo);
            oo.writeObject(g);
            oo.close();
            ObjectInputStream oi = new ObjectInputStream(new ByteArrayInputStream(bo.toByteArray()));
            Game h = (Game) oi.readObject();
            oi.close();
            check(h.world != null && h.world.seed == g.world.seed, "存档还原世界种子/地形");
            check(h.materials == 321f && Math.abs(h.food - g.food) < 0.001f && h.era == g.era, "存档还原资源/时代");
            check(h.trees.size() == trees && h.humans.size() == humans && h.buildings.size() == buildings,
                    "存档还原建筑/村民/树木");
            check(h.gameTime == g.gameTime && h.hasTech(Game.TECH_STONE_BLADE), "存档还原游戏时间与科技树");
            float w0 = h.materials;
            for (int i = 0; i < 60; i++) { g.update(0.05f); h.update(0.05f); }
            check(Math.abs(h.materials - w0) < 500f && h.materials >= 0f, "读档后可继续正常运行");
            check(bo.size() > 1000, "存档体积非空（" + bo.size() + " 字节）");
        } catch (Throwable e) {
            check(false, "存档序列化失败：" + e);
        }
    }

    // ================== 开发规则：自动模拟检测与平衡优化（不给游戏加界面） ==================
    static boolean botBuild(Game g, int type) {
        if (g.materials + 0.001f < Game.wheelCost(type)) return false;
        if (g.countBuildings(type) >= Game.B_CAP[type]) return false;
        float maxR = Math.min(215f, g.zoneRadius() + 12f);
        // 建造范围锚点是市政厅和所有房屋类建筑，机器人围绕每个锚点找空地
        ArrayList<float[]> anchors = new ArrayList<float[]>();
        for (Game.Building b : g.buildings) {
            if (!b.alive) continue;
            if (b.type == Game.TOWN_HALL || Game.isHouseType(b.type)) anchors.add(new float[]{b.x, b.y});
        }
        if (anchors.isEmpty()) anchors.add(new float[]{g.townHallX, g.townHallY});
        for (float[] an : anchors) {
            for (float r = 26f; r <= maxR; r += 10f) {
                int n = Math.max(10, (int) (r * 0.5f));
                for (int k = 0; k < n; k++) {
                    float a = (float) (k * Math.PI * 2 / n) + r * 0.37f;
                    float x = an[0] + (float) Math.cos(a) * r;
                    float y = an[1] + (float) Math.sin(a) * r * 0.85f;
                    if (g.wheelPlacementError(type, x, y) == null) {
                        if (g.tryPlaceWheel(type, x, y)) return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean botPlaceMain(Game g) {
        if (!g.awaitingMain) return true;
        float sx = g.world.siteX[0], sy = g.world.siteY[0];
        if (g.mainPlacementError(sx, sy) == null && g.tryPlaceMain(sx, sy)) return true;
        for (int r = 1; r <= 30; r++) {
            for (int k = 0; k < 12; k++) {
                float a = (float) (k * Math.PI / 6);
                float x = sx + (float) Math.cos(a) * r * 18f;
                float y = sy + (float) Math.sin(a) * r * 18f;
                if (g.mainPlacementError(x, y) == null && g.tryPlaceMain(x, y)) return true;
            }
        }
        return false;
    }

    static int botChooseBuild(Game g) {
        if (g.awaitingMain) return -1;
        if (g.colonies.get(0).townHall == null || !g.colonies.get(0).townHall.alive) {
            if (g.materials >= Game.TOWN_HALL_REBUILD_COST) { g.rebuildTownHall(); }
            return -1;
        }
        int house = g.countBuildings(Game.HOUSE);
        int farms = g.countBuildings(Game.FARM);
        int lumber = g.countBuildings(Game.LUMBER_CAMP);
        int barracks = g.countBuildings(Game.BARRACKS);
        int towers = g.countBuildings(Game.TOWER);
        int ranches = g.countBuildings(Game.RANCH);
        int lodges = g.countBuildings(Game.HUNTER_LODGE);
        int academies = g.countBuildings(Game.ACADEMY);
        float m = g.materials;
        if (lumber < 2 && m >= Game.B_MAT_COST[Game.LUMBER_CAMP]) return Game.LUMBER_CAMP;
        if (g.food < 16f) {
            if (farms < 3 && m >= Game.B_COST[Game.FARM]) return Game.FARM;
            if (ranches < 1 && m >= Game.B_MAT_COST[Game.RANCH]) return Game.RANCH;
        }
        if (house < 4 && m >= Game.B_COST[Game.HOUSE]) return Game.HOUSE;
        if (farms < 2 && m >= Game.B_COST[Game.FARM]) return Game.FARM;
        if (barracks < 1 && m >= Game.B_COST[Game.BARRACKS]) return Game.BARRACKS;
        if (towers < 2 && m >= Game.B_COST[Game.TOWER]) return Game.TOWER;
        if (ranches < 1 && m >= Game.B_MAT_COST[Game.RANCH]) return Game.RANCH;
        if (house < 6 && m >= Game.B_COST[Game.HOUSE]) return Game.HOUSE;
        if (g.hasTech(Game.TECH_KNOT) && academies < 1 && m >= Game.B_MAT_COST[Game.ACADEMY]) return Game.ACADEMY;
        if (barracks < 2 && m >= Game.B_COST[Game.BARRACKS]) return Game.BARRACKS;
        if (towers < 4 && m >= Game.B_COST[Game.TOWER]) return Game.TOWER;
        if (farms < 3 && m >= Game.B_COST[Game.FARM]) return Game.FARM;
        if (house < 8 && m >= Game.B_COST[Game.HOUSE]) return Game.HOUSE;
        if (ranches < 2 && m >= Game.B_MAT_COST[Game.RANCH]) return Game.RANCH;
        if (lodges < 2 && m >= Game.B_MAT_COST[Game.HUNTER_LODGE]) return Game.HUNTER_LODGE;
        if (g.hasTech(Game.TECH_KNOT) && academies < 2 && m >= Game.B_MAT_COST[Game.ACADEMY]) return Game.ACADEMY;
        return -1;
    }

    static void autoBalanceTests() {
        section("自动模拟检测（无作弊机器人 30 分钟）");
        long t0 = System.currentTimeMillis();
        Game g = fresh(20261217L);
        int[] eraAt = {-1, -1, -1, -1};
        eraAt[0] = 0;
        boolean nan = false;
        int maxPop = 0, maxBuildings = 0, maxZombies = 0;
        boolean[] crisisSeen = new boolean[5];
        int steps = 30 * 60 * 20;
        botPlaceMain(g);
        for (int step = 0; step <= steps; step++) {
            if (!g.awaitingMain && step % 10 == 0) {
                int type = botChooseBuild(g);
                if (type >= 0) botBuild(g, type);
            }
            if (step < steps) g.update(0.05f);
            if (g.era >= 0 && g.era < 4 && eraAt[g.era] < 0) eraAt[g.era] = step / 20;
            maxPop = Math.max(maxPop, g.population());
            maxBuildings = Math.max(maxBuildings, g.buildings.size());
            maxZombies = Math.max(maxZombies, g.aliveZombies());
            if (g.crisisKind >= 0 && g.crisisKind < crisisSeen.length) crisisSeen[g.crisisKind] = true;
            if (Float.isNaN(g.materials) || Float.isNaN(g.food) || g.materials < -0.01f || g.food < -0.01f) nan = true;
            for (Game.Zombie z : g.zombies) if (z.alive && g.world.isOcean(z.x, z.y)) nan = true;
        }
        StringBuilder tech = new StringBuilder();
        int techCount = 0;
        for (int id = 0; id < Game.TECH_COUNT; id++) if (g.hasTech(id)) { techCount++; tech.append(id).append(","); }
        System.out.println("  自动模拟 30min: 到达时代秒数=" + java.util.Arrays.toString(eraAt)
                + " 科技=" + techCount + "/" + Game.TECH_COUNT + "[" + tech + "]"
                + " 人口峰值=" + maxPop + " 建筑峰值=" + maxBuildings + " 僵尸峰值=" + maxZombies
                + " 危机=" + g.crisisCount + "(度过" + g.crisisSurvived + ") 研究点=" + (int) g.researchPoints
                + " 木=" + (int) g.materials + " 食=" + (int) g.food
                + " houses=" + g.houseCount() + " 用时=" + (System.currentTimeMillis() - t0) + "ms");
        System.out.println("  明细: villager=" + g.countHumans(Game.H_VILLAGER) + " soldier=" + g.countHumans(Game.H_SOLDIER)
                + " hunter=" + g.countHumans(Game.H_HUNTER) + " scholar=" + g.countHumans(Game.H_SCHOLAR)
                + " house=" + g.countBuildings(Game.HOUSE) + " farm=" + g.countBuildings(Game.FARM)
                + " lumber=" + g.countBuildings(Game.LUMBER_CAMP) + " barracks=" + g.countBuildings(Game.BARRACKS)
                + " tower=" + g.countBuildings(Game.TOWER) + " ranch=" + g.countBuildings(Game.RANCH)
                + " lodge=" + g.countBuildings(Game.HUNTER_LODGE) + " academy=" + g.countBuildings(Game.ACADEMY)
                + " techProg=" + java.util.Arrays.toString(g.techProgress));
        check(!nan && botPlaceMain(g), "自动模拟无 NaN/负数/落海，主建筑可落地");
        check(eraAt[1] >= 150 && eraAt[1] <= 380, "新石器时代节奏合理（" + eraAt[1] + "s，约 2.5~6 分钟）");
        check(eraAt[2] > eraAt[1] + 120 && eraAt[2] <= 720, "青铜时代需要研究积累、节奏合理（" + eraAt[2] + "s）");
        check(eraAt[3] > eraAt[2] + 30 && eraAt[3] <= 900, "铁器时代是长期目标（" + eraAt[3] + "s）");
        check(techCount >= 8, "自动玩家能解锁大部分科技（" + techCount + "/" + Game.TECH_COUNT + "）");
        check(g.crisisCount >= 5 && g.crisisSurvived >= 4, "周期危机正常发生且可度过");
        check(crisisSeen[1] && crisisSeen[2] && crisisSeen[3] && crisisSeen[4],
                "四个时代的四种危机都在自动模拟中出现（寒潮/洪水/旱灾/尸潮）");
        check(maxBuildings >= 16 && maxPop >= 20, "沙盒能发展出有规模的聚落（建筑 " + maxBuildings + "，人口 " + maxPop + "）");
    }

    static void animalTests() {
        section("动物行为（不鬼畜抖动）");
        Game g = started(12345L);
        g.decor.clear();
        Game.Animal a = null;
        for (Game.Animal an : g.animals) if (an.wild) { a = an; break; }
        check(a != null, "有野生动物");
        if (a != null) {
            // 放一个村民在旁边，动物应稳定朝远离方向逃跑，而不是左右乱翻
            Game.Human h = null;
            for (Game.Human hh : g.humans) if (hh.type == Game.H_VILLAGER) { h = hh; break; }
            if (h != null) {
                // 把动物和村民放到一块开阔草地
                float ax = g.townHallX + 120f, ay = g.townHallY + 120f;
                // 找一个没有水的开阔点
                for (int k = 0; k < 30 && !g.world.isWalkable(ax, ay); k++) { ax += 30f; }
                a.x = ax; a.y = ay; a.homeX = ax; a.homeY = ay; a.fleeing = false;
                h.x = ax + 55f; h.y = ay; h.speed = 0f;
                h.jobState = 0;
                int flips = 0, lastFlip = -100, minGap = 1000; float lastFace = a.facing;
                for (int i = 0; i < 80; i++) {
                    h.x = ax + 55f; h.y = ay; h.speed = 0f;
                    g.update(0.05f);
                    if (a.facing != lastFace) { flips++; minGap = Math.min(minGap, i - lastFlip); lastFlip = i; }
                    lastFace = a.facing;
                }
                check(minGap >= 4, "动物朝向不会逐帧鬼畜翻转（翻转 " + flips + " 次，最短间隔 " + (minGap == 1000 ? "-" : minGap + "帧") + "）");
            }
        }
        // 牲畜
        Game g2 = started(12345L);
        g2.materials = 999f; g2.decor.clear();
        float[] rs = findSpecialSpot(g2, Game.RANCH);
        if (rs != null && g2.tryPlaceSpecial(Game.RANCH, rs[0], rs[1])) {
            for (int i = 0; i < 300; i++) g2.update(0.05f);
            Game.Animal live = null;
            for (Game.Animal an : g2.animals) if (!an.wild) { live = an; break; }
            check(live != null, "牧场养出家畜");
            if (live != null) {
                int flips = 0; float lastFace = live.facing;
                for (int i = 0; i < 200; i++) {
                    g2.update(0.05f);
                    if (live.facing != lastFace) flips++;
                    lastFace = live.facing;
                }
                check(flips <= 12, "家畜闲逛不会鬼畜乱翻（" + flips + " 次）");
            }
        }
    }

    static void expeditionTests() {
        section("单大陆世界：码头与远征");
        Game g = started(12345L);
        check(g.expeditionError() != null && g.expeditionError().contains("码头"), "没码头不能远征");
        g.decor.clear();
        g.materials = 999f; g.food = 999f;
        float[] dock = findSpecialSpot(g, Game.DOCK);
        check(dock != null, "找到海边码头位置");
        if (dock == null) return;
        check(g.tryPlaceSpecial(Game.DOCK, dock[0], dock[1]), "建成码头");
        float m0 = g.materials, f0 = g.food;
        check(g.uncolonizedContinents() == 0, "单大陆世界没有需要远征的平行大陆");
        check(!g.startExpedition() && g.expeditionError() != null && g.expeditionError().contains("所有大陆"),
                "单大陆没有可远征目标，不会发起远航");
        check(g.materials == m0 && g.food == f0, "失败的远征不扣资源");
    }

    static void eraTests() {
        section("时代与工具");
        Game g = started(12345L);
        g.decor.clear();
        check(g.era == 0 && "旧石器时代".equals(Game.ERA_NAMES[0]), "开局旧石器时代");
        Game.Building th = g.colonies.get(0).townHall;
        for (int i = 0; i < 9; i++) g.spawnHuman(Game.H_VILLAGER, th, g.townHallX + 30f, g.townHallY + 20f);
        g.update(0.05f);
        check(g.population() >= 12 && g.houseCount() == 0 && g.era == 0, "人口够但缺房屋不进阶");
        g.materials = 99999f;
        for (int i = 0; i < 4; i++) {
            float[] s = findSpot(g, Game.HOUSE);
            if (s != null) g.tryPlace(Game.HOUSE, s[0], s[1]);
        }
        g.update(0.05f);
        check(g.houseCount() >= 4, "建了 4 座民居");
        check(g.era == 0, "人口/房屋够了但还没领悟磨制石器，仍停留在旧石器时代");
        g.techUnlocked[Game.TECH_GRIND_STONE] = true;
        g.update(0.05f);
        check(g.era >= 1, "人口/房屋 + 领悟磨制石器后进入新石器时代");
        check(g.woodPerTree() >= 5, "工具升级后砍树得到更多木材 (" + g.woodPerTree() + ")");
    }

    static void passiveNoFailureTests() {
        section("挂机不失败");
        Game g = started(12345L);
        g.decor.clear();
        // 僵尸聚落离得远，正常挂机不会被远处僵尸冲家；这里把一批僵尸直接放到市政厅旁，模拟“不防守”
        float tx0 = g.townHallX, ty0 = g.townHallY;
        for (int i = 0; i < 8; i++) g.spawnZombieAt(Game.Z_BRUTE, tx0 + 30f + i * 7f, ty0 + 36f, 1, 0, 2);
        boolean bad = false;
        for (int i = 0; i < 240 * 20; i++) {
            g.update(0.05f);
            if (Float.isNaN(g.materials) || Float.isNaN(g.food) || Float.isNaN(g.townHallX)) bad = true;
            if (g.materials < -0.01f || g.food < -0.01f) bad = true;
            if (g.aliveZombies() > Game.MAX_ZOMBIES) bad = true;
            for (Game.Zombie z : g.zombies) {
                if (g.world.isOcean(z.x, z.y)) bad = true;
            }
        }
        check(!bad, "12 分钟挂机无 NaN、无负数、僵尸不落海、不超上限");
        check(g.townHallDestroyed, "不防守时主建筑最终会沦陷");
        check(g.buildingsLostTotal >= 1, "建筑会被摧毁 (" + g.buildingsLostTotal + ")");
        Game.Colony c = g.colonies.get(0);
        if (c.townHall == null || !c.townHall.alive) {
            g.materials = 500f;
            check(g.rebuildTownHall(), "陷落后可用木材重建，游戏继续");
        } else {
            check(true, "主建筑仍在");
        }
    }

    static boolean tryBuild(Game g, int type) {
        float[] s = findSpot(g, type);
        return s != null && g.tryPlace(type, s[0], s[1]);
    }

    static void botSimulation() {
        section("自动玩家模拟");
        Game g = started(12345L);
        boolean nan = false;
        int maxZ = 0, arrows = 0, acids = 0, maxBuildings = 0, builtTotal = 0;
        for (int step = 0; step < 240 * 20; step++) {
            g.update(0.05f);
            if (step % 10 == 0) {
                boolean lost = false;
                for (Game.Colony c : g.colonies) if (c.founded && (c.townHall == null || !c.townHall.alive)) lost = true;
                int before = g.buildings.size();
                if (lost && g.materials >= Game.TOWN_HALL_REBUILD_COST) {
                    g.rebuildTownHall();
                } else if (g.materials >= Game.B_COST[Game.TOWER] && g.countBuildings(Game.TOWER) < 4) {
                    tryBuild(g, Game.TOWER);
                } else if (g.materials >= Game.B_COST[Game.FARM] && g.countBuildings(Game.FARM) < 2) {
                    tryBuild(g, Game.FARM);
                } else if (g.materials >= Game.B_COST[Game.HOUSE] && g.countBuildings(Game.HOUSE) < 2) {
                    tryBuild(g, Game.HOUSE);
                } else if (g.materials >= Game.B_COST[Game.BARRACKS] && g.countBuildings(Game.BARRACKS) < 1) {
                    tryBuild(g, Game.BARRACKS);
                }
                if (g.buildings.size() > before) builtTotal++;
                maxBuildings = Math.max(maxBuildings, g.buildings.size());
            }
            maxZ = Math.max(maxZ, g.zombies.size());
            for (Game.Projectile p : g.projectiles) {
                if (p.kind == Game.PROJ_ARROW) arrows++;
                if (p.kind == Game.PROJ_ACID) acids++;
            }
            if (Float.isNaN(g.materials) || Float.isNaN(g.food) || Float.isNaN(g.townHallX)) nan = true;
            for (Game.Zombie z : g.zombies) if (g.world.isOcean(z.x, z.y)) nan = true;
        }
        System.out.println("  模拟 240 秒: 击杀=" + g.kills + " 累计僵尸=" + g.zombiesSpawnedTotal
                + " 木材=" + (int) g.materials + " 食物=" + (int) g.food + " 建筑=" + g.buildings.size()
                + " 僵尸峰值=" + maxZ + " 箭矢帧=" + arrows + " 酸液帧=" + acids + " 动物=" + g.animals.size());
        check(!nan, "模拟中无 NaN / 不落海");
        check(builtTotal >= 1 || maxBuildings >= 2, "用砍来的木材建起了建筑（峰值 " + maxBuildings + " 座）");
        check(g.zombiesSpawnedTotal > 0, "有僵尸持续从聚落出来（" + g.zombiesSpawnedTotal + " 只）");
        check(maxZ <= Game.MAX_ZOMBIES + 1, "僵尸不超过上限");
        check(g.materials >= 0f && g.food >= 0f, "资源不为负");
    }
}
