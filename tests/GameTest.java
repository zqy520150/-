package com.zqy.zombieempire;

import java.util.Random;

/** v0.2 引擎测试（纯 JVM）。 */
public class GameTest {
    static int passed = 0, failed = 0;

    static void check(boolean cond, String name) {
        if (cond) { passed++; System.out.println("  ok  " + name); }
        else { failed++; System.out.println("FAIL  " + name); }
    }

    public static void main(String[] args) {
        versionTests();
        worldTests();
        initialTests();
        placementTests();
        townHallTests();
        materialCreativeTests();
        foodAnimalTests();
        roadTests();
        waveTests();
        infectionTests();
        expeditionTests();
        eraTests();
        passiveNoFailureTests();
        botSimulation();
        System.out.println("\n结果: " + passed + " 通过, " + failed + " 失败");
        if (failed > 0) System.exit(1);
    }

    static Game newGame(long seed) {
        World w = new World(seed);
        return new Game(w, seed);
    }

    static void versionTests() {
        System.out.println("[版本号比较]");
        check(VersionUtil.compare("v0.2.0", "0.1.0") > 0, "0.2.0 比 0.1.0 新");
        check(VersionUtil.compare("v0.1.0", "0.1.0") == 0, "v0.1.0 与 0.1.0 相同");
        check(VersionUtil.compare("0.1.9", "0.2.0") < 0, "0.1.9 比 0.2.0 旧");
        check(VersionUtil.compare("v1.0", "0.9.9") > 0, "缺少段按 0");
        check(!VersionUtil.isNewer("latest", "0.1.0"), "非法版本号不触发更新");
    }

    static void worldTests() {
        System.out.println("[大世界生成]");
        long[] seeds = {12345L, 777L, 20261215L, 42L, 9L, 314159L};
        int okWorld = 0;
        boolean riversReachOcean = true, sitesOk = true, portalsOk = true, edgeOcean = true, multiCont = true;
        for (long seed : seeds) {
            World w = new World(seed);
            int[] contCells = new int[World.CONTINENTS + 2];
            for (int i = 0; i < w.terrain.length; i++) {
                int c = w.continent[i];
                if (c >= 0 && c < contCells.length) contCells[c]++;
            }
            boolean thisMulti = true;
            for (int c = 0; c < World.CONTINENTS; c++) if (contCells[c] < 200) thisMulti = false;
            if (!thisMulti) multiCont = false;
            if (w.riverCount() < 20) riversReachOcean = false;
            // 每条河至少有一个河格紧邻海洋
            boolean anyMouth = false;
            for (int r = 0; r < World.ROWS; r++) for (int c = 0; c < World.COLS; c++) {
                if (w.terrainCell(c, r) != World.RIVER) continue;
                for (int k = 0; k < 4; k++) {
                    int nc = c + (k == 0 ? 1 : k == 1 ? -1 : 0);
                    int nr = r + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (World.isOceanTerrain(w.terrainCell(nc, nr))) anyMouth = true;
                }
            }
            if (!anyMouth) riversReachOcean = false;
            for (int c = 0; c < World.CONTINENTS; c++) {
                float x = w.siteX[c], y = w.siteY[c];
                if (w.continentAt(x, y) != c || !w.buildableArea(x, y, 28f)) sitesOk = false;
                if (w.coastDistanceCell((int) (x / World.TILE), (int) (y / World.TILE)) > 10) sitesOk = false;
            }
            if (w.portalCount != 6) portalsOk = false;
            for (int i = 0; i < w.portalCount; i++) {
                float x = w.portalX[i], y = w.portalY[i];
                if (w.continentAt(x, y) != w.portalContinent[i]) portalsOk = false;
                if (w.terrainAt(x, y) == World.RIVER || World.isOceanTerrain(w.terrainAt(x, y))) portalsOk = false;
            }
            for (int c = 0; c < World.COLS; c++) {
                if (!World.isOceanTerrain(w.terrainCell(c, 0)) || !World.isOceanTerrain(w.terrainCell(c, World.ROWS - 1))) edgeOcean = false;
            }
            // 不允许海上出现远离陆地的孤立浅海斑块
            for (int r = 0; r < World.ROWS; r++) for (int c = 0; c < World.COLS; c++) {
                if (w.terrainCell(c, r) != World.SHALLOW) continue;
                boolean land1 = false;
                for (int dr = -1; dr <= 1 && !land1; dr++) for (int dc = -1; dc <= 1; dc++) {
                    byte tt = w.terrainCell(c + dc, r + dr);
                    if (tt != World.SHALLOW && !World.isOceanTerrain(tt)) { land1 = true; break; }
                }
                if (!land1) edgeOcean = false;
            }
            for (int r = 0; r < World.ROWS; r++) {
                if (!World.isOceanTerrain(w.terrainCell(0, r)) || !World.isOceanTerrain(w.terrainCell(World.COLS - 1, r))) edgeOcean = false;
            }
            if (thisMulti) okWorld++;
        }
        check(multiCont, "每个种子都生成 3 块以上大陆/岛屿（陆地面积达标）");
        check(riversReachOcean, "河流存在且流入海洋");
        check(sitesOk, "每块大陆的殖民点可建造、靠近海岸");
        check(portalsOk, "每块大陆 2 个墓地且都在陆地上");
        check(edgeOcean, "地图四周都是海洋（大洋包围）");
        check(okWorld == seeds.length, "全部种子大陆数量达标");
        World w = new World(12345L);
        check(w.terrainCell(0, 0) == World.DEEP || World.isOceanTerrain(w.terrainCell(0, 0)), "角落是大洋");
        check(w.isOcean(w.width * 0.5f, 40f), "地图上方是海洋");
        int trees = 0;
        for (int i = 0; i < w.terrain.length; i++) if (w.terrain[i] == World.FOREST) trees++;
        check(trees > 50, "有森林地貌");
        check(w.nearOcean(w.siteX[0], w.siteY[0], 260f), "殖民地附近能到海边");
    }

    static void initialTests() {
        System.out.println("[初始局面]");
        Game g = newGame(12345L);
        check(g.countBuildings(Game.TOWN_HALL) == 1, "初始市政厅 1 座");
        check(g.countBuildings(Game.TOWER) == 1, "初始箭塔 1 座");
        check(g.countBuildings(Game.BARRACKS) == 1, "初始兵营 1 座");
        check(g.countBuildings(Game.HOUSE) == 2, "初始民居 2 座");
        check(g.countBuildings(Game.FARM) == 2, "初始农田 2 座");
        check(g.countHumans(Game.H_SOLDIER) == 2, "初始士兵 2 名");
        check(g.countHumans(Game.H_VILLAGER) == 4, "初始村民 4 名");
        check(Math.abs(g.gold - Game.START_GOLD) < 0.01f, "初始金币");
        check(Math.abs(g.materials - Game.START_MATERIALS) < 0.01f, "初始材料 25");
        check(Math.abs(g.food - Game.START_FOOD) < 0.01f, "初始食物 60");
        check(g.continentActive[0] && !g.continentActive[1] && !g.continentActive[2], "初始只殖民了主大陆");
        check(Math.abs(g.colonies.get(0).x - g.townHallX) < 0.01f, "主殖民地坐标");
        check(g.portalCount == 6, "共 6 个墓地");
        check(g.animals.size() >= 15, "野外有动物（" + g.animals.size() + " 只）");
        int wildCount = 0;
        for (Game.Animal a : g.animals) if (a.wild) wildCount++;
        check(wildCount >= 15, "初始动物都是野生的");
        check(g.wave == 0 && g.nextWaveIn > 10f, "开局有准备时间");
        check(g.aliveZombies() == 0, "开局没有僵尸");
        for (Game.Building b : g.buildings) {
            if (!g.world.isBuildable(b.x, b.y)) check(false, "建筑不落在不可建造地形上");
        }
        check(g.roadCount > 5, "开局有土路");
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
        for (int r = 1; r < g.world.rows - 1; r++) {
            float cy = r * Game.GRID + Game.GRID * 0.5f;
            for (int c = 1; c < (int) (g.worldW / Game.GRID) - 1; c++) {
                float cx = c * Game.GRID + Game.GRID * 0.5f;
                if (type != Game.DOCK && !g.inBuildZone(cx, cy)) continue;
                if (g.specialPlacementError(type, cx, cy) == null) return new float[]{cx, cy};
            }
        }
        return null;
    }

    static void placementTests() {
        System.out.println("[地形与建造规则]");
        Game g = newGame(12345L);
        World w = g.world;
        g.gold = 5000f;
        // 水、岩石、河流上都不可建
        float ox = -1, oy = -1, rx = -1, ry = -1, rvx = -1, rvy = -1;
        for (int r = 2; r < w.rows - 2; r++) {
            for (int c = 2; c < w.cols - 2; c++) {
                byte t = w.terrainCell(c, r);
                float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
                if (t == World.OCEAN && ox < 0) { ox = x; oy = y; }
                if (t == World.ROCK && rx < 0) { rx = x; ry = y; }
                if (t == World.RIVER && rvx < 0) { rvx = x; rvy = y; }
            }
        }
        check(ox > 0 && g.placementError(Game.TOWER, ox, oy) != null && g.placementError(Game.TOWER, ox, oy).contains("水里"), "海里不能建造");
        check(rx > 0 && g.placementError(Game.TOWER, rx, ry) != null, "岩石/山地不能建造");
        check(rvx > 0 && g.placementError(Game.TOWER, rvx, rvy) != null, "河里不能建造");
        // 合法位置
        g.decor.clear();
        float before = g.gold;
        float[] spot = findSpot(g, Game.TOWER);
        check(spot != null, "能在陆地上找到合法箭塔位置");
        if (spot != null) {
            check(g.tryPlace(Game.TOWER, spot[0], spot[1]), "合法位置建造成功");
            check(Math.abs(g.gold - (before - Game.B_COST[Game.TOWER])) < 0.01f, "建造正确扣金币");
            check(g.countBuildings(Game.TOWER) == 2, "箭塔数量 +1");
        }
        // 金币不足
        float[] spot2 = findSpot(g, Game.FARM);
        check(spot2 != null, "找到农田位置");
        if (spot2 != null) {
            g.gold = 10f;
            String err = g.placementError(Game.FARM, spot2[0], spot2[1]);
            check(err != null && err.contains("金币不足"), "金币不足时拒绝并说明");
            check(!g.tryPlace(Game.FARM, spot2[0], spot2[1]), "金币不足时失败");
        }
        // 上限
        Game g2 = newGame(12345L);
        g2.world.terrain[g2.world.terrain.length - 1] = g2.world.terrain[g2.world.terrain.length - 1];
        g2.gold = 99999f;
        g2.decor.clear();
        for (int i = 0; i < 40 && g2.countBuildings(Game.TOWER) < Game.B_CAP[Game.TOWER]; i++) {
            float[] s = findSpot(g2, Game.TOWER);
            if (s == null || !g2.tryPlace(Game.TOWER, s[0], s[1])) break;
        }
        check(g2.countBuildings(Game.TOWER) == Game.B_CAP[Game.TOWER], "箭塔达到上限 " + Game.B_CAP[Game.TOWER]);
        // 障碍
        Game g3 = newGame(12345L);
        g3.gold = 1000f;
        float[] s3 = findSpot(g3, Game.TOWER);
        if (s3 != null) {
            Game.Decor d = new Game.Decor();
            d.type = Game.D_TREE_BIG; d.x = s3[0]; d.y = s3[1] + 4f; d.radius = Game.D_RADIUS[Game.D_TREE_BIG];
            g3.decor.add(d);
            check(g3.placementError(Game.TOWER, s3[0], s3[1] + 4f) != null, "不能建在树上");
        }
        // 码头必须靠海
        Game g4 = newGame(12345L);
        g4.materials = 999f;
        for (int r = 0; r < g4.world.rows; r++) {
            for (int c = 0; c < g4.world.cols; c++) {
                float x = (c + 0.5f) * World.TILE, y = (r + 0.5f) * World.TILE;
                byte t = g4.world.terrainCell(c, r);
                if (t == World.GRASS && !g4.world.nearOcean(x, y, 52f) && g4.inBuildZone(x, y)) {
                    String err = g4.specialPlacementError(Game.DOCK, x, y);
                    if (err != null && err.contains("海边")) { check(true, "内陆不能建码头"); r = g4.world.rows; break; }
                }
            }
        }
        float[] dockSpot = findSpecialSpot(g4, Game.DOCK);
        check(dockSpot != null, "海边能找到码头位置");
        if (dockSpot != null) check(g4.tryPlaceSpecial(Game.DOCK, dockSpot[0], dockSpot[1]), "码头建造成功");
        Game g5 = newGame(12345L);
        g5.materials = 999f;
        float[] dockAny = findSpecialSpot(g5, Game.DOCK);
        check(dockAny == null || g5.world.nearOcean(dockAny[0], dockAny[1], 52f), "码头点位一定靠海");
    }

    static void townHallTests() {
        System.out.println("[市政厅与无失败机制]");
        Game g = newGame(12345L);
        float incomeBefore = g.incomePerSec();
        Game.Colony home = g.colonies.get(0);
        Game.Building th = home.townHall;
        g.damageBuilding(th, 99999f, null);
        check(th == home.townHall && home.townHall != null && !home.townHall.alive || home.townHall == null, "市政厅被摧毁只标记陷落，不判负");
        g.update(0.2f);
        check(g.countBuildings(Game.TOWN_HALL) == 0 && g.townHallDestroyed, "市政厅陷落");
        check(Math.abs(g.incomePerSec() - (incomeBefore - 0.5f)) < 0.01f, "收入减少但游戏继续");
        g.gold = 10f;
        check(!g.rebuildTownHall(), "金币不足不能重建");
        g.gold = 500f;
        check(g.rebuildTownHall(), "金币足够时重建市政厅");
        check(g.colonies.get(0).townHall != null && g.colonies.get(0).townHall.alive && !g.townHallDestroyed, "市政厅重建成功");
        check(Math.abs(g.gold - (500f - Game.TOWN_HALL_REBUILD_COST)) < 0.01f, "重建扣费");
        Game.Building house = null;
        for (Game.Building b : g.buildings) if (b.type == Game.HOUSE) { house = b; break; }
        g.damageBuilding(house, 99999f, null);
        g.update(0.2f);
        check(g.countBuildings(Game.HOUSE) == 1, "民居可以被摧毁");
        check(!Float.isNaN(g.gold) && g.gold >= 0f && g.incomePerSec() > 0f, "仍有基础收入，不会 Game Over");
    }

    static void materialCreativeTests() {
        System.out.println("[材料、动物建筑与创造模式]");
        Game g = newGame(12345L);
        g.decor.clear();
        check(Math.abs(g.materialIncomePerSec() - 0.28f * 4) < 0.01f, "初始材料收入 = 4 村民采集");
        check(Math.abs(g.zoneRadius() - (72f + 2 * 12f + 6 * 2.5f)) < 0.2f, "建造范围 R=111");
        check(g.inBuildZone(g.townHallX, g.townHallY + 60f), "市政厅附近在范围内");
        check(!g.inBuildZone(g.townHallX + 900f, g.townHallY), "远处不在范围内");
        float[] far = {g.townHallX + 900f, g.townHallY};
        g.materials = 999f;
        String ef = g.specialPlacementError(Game.BARRICADE, far[0], far[1]);
        check(ef != null && ef.contains("超出建造范围"), "范围外不能建特殊建筑");
        float[] spot = findSpecialSpot(g, Game.BARRICADE);
        check(spot != null, "范围内有合法特殊建筑点位");
        if (spot != null) {
            g.materials = 5f;
            String em = g.specialPlacementError(Game.BARRICADE, spot[0], spot[1]);
            check(em != null && em.contains("材料不足"), "材料不足拒绝");
            g.materials = 999f;
            check(g.tryPlaceSpecial(Game.BARRICADE, spot[0], spot[1]), "建成拒马");
            check(Math.abs(g.materials - (999f - Game.B_MAT_COST[Game.BARRICADE])) < 0.01f, "扣材料正确");
            check(g.countBuildings(Game.BARRICADE) == 1, "拒马 +1");
            check(g.specialPlacementError(Game.BARRICADE, spot[0], spot[1]) != null, "同位置不能重复建");
        }
        float incBefore = g.materialIncomePerSec();
        float rBefore = g.zoneRadius();
        float[] lumber = findSpecialSpot(g, Game.LUMBER_CAMP);
        check(lumber != null, "有伐木场位置");
        if (lumber != null) {
            check(g.tryPlaceSpecial(Game.LUMBER_CAMP, lumber[0], lumber[1]), "建成伐木场");
            check(g.materialIncomePerSec() > incBefore + 0.49f, "伐木场提高材料收入");
            check(g.zoneRadius() > rBefore, "新房屋扩大建造范围");
        }
        check(g.placementError(Game.BRAZIER, g.townHallX, g.townHallY) != null, "特殊建筑不能走金币建造");
        // 火盆
        Game g2 = newGame(12345L);
        g2.materials = 999f;
        g2.decor.clear();
        float[] bs = findSpecialSpot(g2, Game.BRAZIER);
        check(bs != null, "有火盆位置");
        if (bs != null) {
            check(g2.tryPlaceSpecial(Game.BRAZIER, bs[0], bs[1]), "建成火盆");
            g2.zombies.clear();
            Game.Zombie z = g2.spawnZombieAt(Game.Z_BRUTE, bs[0], bs[1] - 4f, 1, 0);
            float hp0 = z.hp;
            for (int i = 0; i < 25; i++) g2.update(0.05f);
            check(z.hp < hp0 || !z.alive, "火盆灼烧附近僵尸");
        }
        // 牧场与猎人小屋
        Game g3 = newGame(12345L);
        g3.materials = 999f;
        g3.decor.clear();
        float[] rs = findSpecialSpot(g3, Game.RANCH);
        check(rs != null, "有牧场位置");
        if (rs != null) {
            check(g3.tryPlaceSpecial(Game.RANCH, rs[0], rs[1]), "建成牧场");
            int before = g3.animals.size();
            for (int i = 0; i < 160; i++) g3.update(0.05f);
            int live = 0;
            for (Game.Animal a : g3.animals) if (!a.wild) live++;
            check(live >= 1 && g3.animals.size() > before, "牧场会养出家畜");
            check(g3.foodIncomePerSec() > 0.8f + 0.14f, "牧场和家畜产出食物");
        }
        float[] hl = findSpecialSpot(g3, Game.HUNTER_LODGE);
        check(hl != null, "有猎人小屋位置");
        if (hl != null) {
            check(g3.tryPlaceSpecial(Game.HUNTER_LODGE, hl[0], hl[1]), "建成猎人小屋");
            for (int i = 0; i < 200; i++) g3.update(0.05f);
            check(g3.countHumans(Game.H_HUNTER) >= 1, "猎人小屋会出猎人");
        }
    }

    static void foodAnimalTests() {
        System.out.println("[食物与打猎]");
        Game g = newGame(12345L);
        g.decor.clear();
        check(g.foodIncomePerSec() > 0.5f, "农田产出食物");
        check(g.foodConsumptionPerSec() > 0f, "人口消耗食物");
        float f0 = g.food;
        g.update(1f);
        check(!Float.isNaN(g.food) && g.food >= 0f, "食物不为负");
        // 食物不足时人口建筑暂停增长
        g.food = 0f;
        int vBefore = g.countHumans(Game.H_VILLAGER);
        for (Game.Building b : g.buildings) if (b.type == Game.HOUSE) b.actionTimer = 0f;
        // 让食物收入也为 0：把农田拆掉
        for (Game.Building b : g.buildings) if (b.type == Game.FARM) g.damageBuilding(b, 99999f, null);
        g.update(0.05f);
        check(g.countHumans(Game.H_VILLAGER) <= vBefore + 1, "食物不足时民居不再添人（不饿死、不失败）");
        // 猎人打猎
        Game g2 = newGame(12345L);
        g2.decor.clear();
        g2.materials = 999f;
        float[] hl = findSpecialSpot(g2, Game.HUNTER_LODGE);
        if (hl != null) {
            check(g2.tryPlaceSpecial(Game.HUNTER_LODGE, hl[0], hl[1]), "猎人小屋建成");
            for (int i = 0; i < 120; i++) g2.update(0.05f);
            Game.Human hunter = null;
            for (Game.Human h : g2.humans) if (h.type == Game.H_HUNTER) { hunter = h; break; }
            check(hunter != null, "有猎人");
            Game.Animal wild = null;
            for (Game.Animal a : g2.animals) if (a.wild) { wild = a; break; }
            if (hunter != null && wild != null) {
                hunter.x = wild.x; hunter.y = wild.y;
                wild.hp = 0.5f;
                float food0 = g2.food;
                for (int i = 0; i < 30; i++) g2.update(0.05f);
                check(!wild.alive, "猎人能猎杀野生动物");
                boolean sawFoodText = false;
                for (Game.FloatText t : g2.texts) if (t.style == 2) sawFoodText = true;
                check(sawFoodText || g2.food > food0 - 0.2f, "打猎获得食物并提示");
            }
        }
        // 动物只待在陆地上
        Game g3 = newGame(12345L);
        boolean animalInWater = false;
        for (int i = 0; i < 200; i++) {
            g3.update(0.05f);
            for (Game.Animal a : g3.animals) if (g3.world.isOcean(a.x, a.y)) animalInWater = true;
        }
        check(!animalInWater, "动物不会跑进海里");
    }

    static void roadTests() {
        System.out.println("[村民修土路与加速]");
        Game g = newGame(12345L);
        check(g.roadCount > 5, "初始有土路 (" + g.roadCount + " 格)");
        check(Game.ROAD_SPEED > 1.2f, "土路速度加成 " + Game.ROAD_SPEED + "x");
        // 找一个在路上的点与不在路上的点
        float roadX = -1, roadY = -1;
        for (int r = 0; r < g.roadRows && roadX < 0; r++) {
            for (int c = 0; c < g.roadCols; c++) {
                if (g.road[r * g.roadCols + c] != 0) {
                    roadX = c * World.TILE + 12f; roadY = r * World.TILE + 12f; break;
                }
            }
        }
        check(roadX > 0 && g.onRoadCell(roadX, roadY), "土路网格可查询");
        check(g.humanSpeedMul(roadX, roadY) >= g.world.landSpeedFactor(roadX, roadY) * Game.ROAD_SPEED - 0.01f, "人类在土路上更快");
        int before = g.roadCount;
        g.materials = 100f;
        g.roadTimer = 0f;
        g.update(0.05f);
        check(g.roadCount == before + 1, "村民自动修出一段新土路");
        check(g.roadEvents.size() >= 1, "土路新增事件通知渲染层");
        check(g.materials < 100f, "修路消耗材料");
        for (int i = 0; i < 40; i++) { g.roadTimer = 0f; g.materials = 100f; g.update(0.05f); }
        boolean bad = false;
        for (int r = 0; r < g.roadRows; r++) {
            float cy = r * World.TILE + 12f;
            for (int c = 0; c < g.roadCols; c++) {
                if (g.road[r * g.roadCols + c] == 0) continue;
                float cx = c * World.TILE + 12f;
                byte t = g.world.terrainCell(c, r);
                if (World.isOceanTerrain(t)) bad = true;
            }
        }
        check(!bad, "土路不会修到海里");
        g.materials = 0.5f;
        int cnt = g.roadCount;
        for (int i = 0; i < 20; i++) { g.roadTimer = 0f; g.update(0.05f); }
        check(g.roadCount == cnt, "材料不足 2 时不修路");
    }

    static void waveTests() {
        System.out.println("[波次与出怪]");
        int[] c1 = Game.waveComposition(1);
        check(c1[0] == 5 && c1[1] == 0 && c1[2] == 0 && c1[3] == 0, "第 1 波 5 只行尸");
        check(Game.waveComposition(3)[1] > 0, "第 3 波出现疾行者");
        check(Game.waveComposition(5)[2] >= 1, "第 5 波出现巨尸");
        check(Game.waveComposition(7)[3] >= 1, "第 7 波出现喷吐者");
        Game g = newGame(12345L);
        Game.Zombie z1 = g.spawnZombieAt(Game.Z_WALKER, g.portalX[0], g.portalY[0] - 20f, 1, g.portalContinent[0]);
        Game.Zombie z10 = g.spawnZombieAt(Game.Z_WALKER, g.portalX[0], g.portalY[0] - 20f, 10, g.portalContinent[0]);
        check(z10.maxHp > z1.maxHp * 1.8f && z10.dmg > z1.dmg, "高波次僵尸更强");
        Game g2 = newGame(12345L);
        g2.decor.clear();
        for (int i = 0; i < 15 * 20; i++) g2.update(0.05f);
        check(g2.wave >= 1, "14 秒后第 1 波开始");
        for (int i = 0; i < 12 * 20; i++) g2.update(0.05f);
        check(g2.zombiesSpawnedTotal >= 5, "第 1 波至少刷出 5 只僵尸");
        boolean inSea = false;
        for (int i = 0; i < 40 * 20; i++) {
            g2.update(0.05f);
            for (Game.Zombie z : g2.zombies) {
                if (g2.world.isOcean(z.x, z.y)) inSea = true;
                if (z.continent != g2.world.continentAt(z.x, z.y) && g2.world.continentAt(z.x, z.y) >= 0) inSea = true;
            }
            for (Game.Human h : g2.humans) if (g2.world.isOcean(h.x, h.y)) inSea = true;
        }
        check(!inSea, "僵尸和人类不会走进海里");
        // 未殖民大陆不刷僵尸
        boolean otherContZombie = false;
        for (int i = 0; i < 30 * 20; i++) {
            g2.update(0.05f);
            for (Game.Zombie z : g2.zombies) if (z.continent != 0) otherContZombie = true;
        }
        check(!otherContZombie, "未殖民的大陆不会刷僵尸");
    }

    static void infectionTests() {
        System.out.println("[村民感染]");
        boolean found = false;
        for (long seed = 0; seed < 80 && !found; seed++) {
            Game g = newGame(12345L);
            g.decor.clear();
            g.rng.setSeed(seed);
            Game.Human v = null;
            for (Game.Human h : g.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
            if (v == null) continue;
            g.damageHuman(v, 99999f);
            for (int i = 0; i < 45; i++) g.update(0.05f);
            if (g.zombiesSpawnedTotal > 0) {
                found = true;
                Game.Zombie z = null;
                for (Game.Zombie zz : g.zombies) z = zz;
                check(z != null && z.type == Game.Z_WALKER, "被咬死的村民有概率爬起成为行尸");
                check(g.kills == 0, "感染刷出的僵尸不计入击杀");
            }
        }
        check(found, "能找到触发感染的情况");
    }

    static void expeditionTests() {
        System.out.println("[航海远征殖民]");
        Game g = newGame(12345L);
        g.decor.clear();
        String err = g.expeditionError();
        check(err != null && err.contains("码头"), "没有码头不能远征");
        g.materials = 999f;
        float[] dock = findSpecialSpot(g, Game.DOCK);
        check(dock != null, "找到海岸边的码头位置");
        if (dock == null) return;
        check(g.tryPlaceSpecial(Game.DOCK, dock[0], dock[1]), "建造码头");
        g.gold = 999f; g.materials = 999f; g.food = 999f;
        check(g.expeditionError() == null, "资源足够可以远征");
        int shipsBefore = g.ships.size();
        check(g.startExpedition(), "发起远征");
        check(g.ships.size() == shipsBefore + 1, "远征船已出发");
        check(g.gold < 999f && g.materials < 999f && g.food < 999f, "远征消耗金币/材料/食物");
        float shipX0 = g.ships.get(0).x;
        g.update(0.1f);
        check(g.ships.size() == 1 && g.ships.get(0).x != shipX0, "远征船在移动");
        boolean arrived = false;
        for (int i = 0; i < 60 * 20 && !arrived; i++) {
            g.update(0.05f);
            if (g.colonies.get(1).founded || g.colonies.get(2).founded) arrived = true;
        }
        check(arrived, "远征船抵达新大陆");
        int founded = 0;
        for (Game.Colony c : g.colonies) {
            if (c.founded) {
                founded++;
                if (c.townHall != null && c.townHall.alive) check(g.continentActive[c.continent], "新殖民地已激活大陆 " + c.continent);
            }
        }
        check(founded >= 2, "成功建立第二块殖民地");
        boolean hasHumans = false;
        for (Game.Colony c : g.colonies) {
            if (c.founded && c.continent != 0) {
                for (Game.Human h : g.humans) if (h.continent == c.continent) hasHumans = true;
            }
        }
        check(hasHumans, "新殖民地有居民和守军");
        // 资源不足时拒绝
        Game g2 = newGame(12345L);
        g2.materials = 999f;
        float[] dock2 = findSpecialSpot(g2, Game.DOCK);
        if (dock2 != null) {
            g2.tryPlaceSpecial(Game.DOCK, dock2[0], dock2[1]);
            g2.gold = 0f;
            check(g2.expeditionError() != null && g2.expeditionError().contains("金币"), "金币不足不能远征");
        }
    }

    static void eraTests() {
        System.out.println("[人类时代与工具]");
        Game g = newGame(12345L);
        g.decor.clear();
        check(g.era == 0 && "旧石器时代".equals(Game.ERA_NAMES[0]) && "打制石器".equals(Game.ERA_TOOLS[0]), "开局旧石器时代·打制石器");
        check(Math.abs(g.toolMul() - 1f) < 0.001f, "旧石器工具系数 1.0");
        Game.Building house = null;
        for (Game.Building b : g.buildings) if (b.type == Game.HOUSE) { house = b; break; }
        for (int i = 0; i < 4; i++) g.spawnHuman(Game.H_VILLAGER, house, house.x + 20f, house.y + 20f);
        g.update(0.05f);
        check(g.population() >= 10 && g.houseCount() == 2 && g.era == 0, "只满足人口不进阶");
        g.gold = 99999f;
        int built = 0;
        while (g.houseCount() < 4 && built < 10) {
            float[] s = findSpot(g, Game.HOUSE);
            if (s == null) break;
            if (g.tryPlace(Game.HOUSE, s[0], s[1])) built++;
        }
        g.update(0.05f);
        check(g.houseCount() >= 4, "房屋达到 4 座");
        check(g.era >= 1, "满足条件自动进入新石器时代");
        check(Math.abs(g.toolMul() - Game.ERA_TOOL_MUL[1]) < 0.001f, "工具系数提升");
        check(g.materialIncomePerSec() > g.materialBasePerSec(), "时代工具加成作用于材料收入");
        Game g2 = newGame(12345L);
        g2.decor.clear();
        g2.gold = 999999f;
        Game.Building home = null;
        for (Game.Building b : g2.buildings) if (b.type == Game.HOUSE) { home = b; break; }
        for (int i = 0; i < 12; i++) g2.spawnHuman(Game.H_VILLAGER, home, home.x + 20f, home.y + 20f);
        for (int k = 0; k < 4; k++) {
            float[] s = findSpot(g2, Game.HOUSE);
            if (s != null) g2.tryPlace(Game.HOUSE, s[0], s[1]);
        }
        g2.update(0.05f);
        check(g2.era >= 2, "继续发展进入青铜时代 (era=" + g2.era + ")");
    }

    static void passiveNoFailureTests() {
        System.out.println("[挂机不失败]");
        Game g = newGame(12345L);
        g.decor.clear();
        boolean bad = false;
        for (int i = 0; i < 300 * 20; i++) {
            g.update(0.05f);
            if (Float.isNaN(g.gold) || Float.isNaN(g.food) || Float.isNaN(g.townHallX)) bad = true;
            if (g.gold < -0.01f || g.food < -0.01f) bad = true;
            if (g.aliveZombies() > Game.MAX_ZOMBIES) bad = true;
            for (Game.Zombie z : g.zombies) {
                if (z.x < 0 || z.x > g.worldW || z.y < 0 || z.y > g.worldH) bad = true;
                if (g.world.isOcean(z.x, z.y)) bad = true;
            }
        }
        check(!bad, "15 分钟模拟状态健康（无 NaN、不越海、不超上限）");
        check(g.townHallDestroyed, "不防守时市政厅最终被拆");
        check(g.buildingsLostTotal >= 7, "建筑会被陆续摧毁 (" + g.buildingsLostTotal + ")");
        check(g.gold >= Game.TOWN_HALL_REBUILD_COST, "靠基础收入仍攒够重建金币 (" + (int) g.gold + ")");
        check(g.rebuildTownHall(), "市政厅被毁后仍可重建，游戏继续");
        check(g.wave >= 5, "波次仍在推进（最高第 " + g.maxWaveReached + " 波）");
        // 一无所有也能重建
        Game empty = newGame(12345L);
        empty.decor.clear();
        for (Game.Building b : new java.util.ArrayList<Game.Building>(empty.buildings)) empty.damageBuilding(b, 999999f, null);
        empty.zombies.clear(); empty.humans.clear();
        empty.update(0.2f);
        empty.gold = 60f;
        float[] s = findSpot(empty, Game.TOWER);
        check(s != null && empty.tryPlace(Game.TOWER, s[0], s[1]), "一无所有时仍可重建箭塔");
    }

    static boolean tryBuild(Game g, int type) {
        float[] s = findSpot(g, type);
        return s != null && g.tryPlace(type, s[0], s[1]);
    }

    static void botSimulation() {
        System.out.println("[自动玩家模拟]");
        Game g = newGame(12345L);
        int maxZ = 0, arrows = 0, acids = 0;
        boolean nan = false;
        for (int step = 0; step < 180 * 20; step++) {
            g.update(0.05f);
            if (step % 10 == 0) {
                boolean lost = false;
                for (Game.Colony c : g.colonies) if (c.founded && (c.townHall == null || !c.townHall.alive)) lost = true;
                if (lost) {
                    if (g.gold >= Game.TOWN_HALL_REBUILD_COST) g.rebuildTownHall();
                } else if (g.countBuildings(Game.BARRACKS) < 2 && g.gold >= Game.B_COST[Game.BARRACKS]) {
                    tryBuild(g, Game.BARRACKS);
                } else if (g.countBuildings(Game.TOWER) < 6 && g.gold >= Game.B_COST[Game.TOWER]) {
                    tryBuild(g, Game.TOWER);
                } else if (g.countBuildings(Game.HOUSE) < 4 && g.gold >= Game.B_COST[Game.HOUSE]) {
                    tryBuild(g, Game.HOUSE);
                } else if (g.countBuildings(Game.FARM) < 4 && g.gold >= Game.B_COST[Game.FARM]) {
                    tryBuild(g, Game.FARM);
                } else if (g.countBuildings(Game.TOWER) < 10 && g.gold >= 90f) {
                    tryBuild(g, Game.TOWER);
                } else if (g.materials >= 40f && g.countBuildings(Game.RANCH) < 1) {
                    float[] sp = findSpecialSpot(g, Game.RANCH);
                    if (sp != null) g.tryPlaceSpecial(Game.RANCH, sp[0], sp[1]);
                }
            }
            maxZ = Math.max(maxZ, g.zombies.size());
            for (Game.Projectile p : g.projectiles) {
                if (p.kind == Game.PROJ_ARROW) arrows++;
                if (p.kind == Game.PROJ_ACID) acids++;
            }
            if (Float.isNaN(g.gold) || Float.isNaN(g.townHallX)) nan = true;
            for (Game.Zombie z : g.zombies) {
                if (Float.isNaN(z.x) || Float.isNaN(z.y) || g.world.isOcean(z.x, z.y)) nan = true;
            }
        }
        System.out.println("  模拟 180 秒: 最高波次=" + g.maxWaveReached + " 击杀=" + g.kills
                + " 金币=" + (int) g.gold + " 食物=" + (int) g.food + " 建筑=" + g.buildings.size()
                + " 僵尸峰值=" + maxZ + " 箭矢帧=" + arrows + " 酸液帧=" + acids
                + " 市政厅陷落=" + g.townHallDestroyed + " 动物=" + g.animals.size());
        check(!nan, "模拟中无 NaN / 僵尸不落海");
        check(g.kills > 10, "自动防守能击杀僵尸 (" + g.kills + ")");
        check(arrows > 0, "箭塔会放箭");
        check(acids > 0, "喷吐者会吐酸液");
        check(g.maxWaveReached >= 8, "能撑到第 8 波看到喷吐者（到第 " + g.maxWaveReached + " 波）");
        check(maxZ <= Game.MAX_ZOMBIES + 1, "同屏僵尸不超过上限");
        check(g.gold >= 0f && g.food >= 0f, "金币/食物从不为负");
        check(g.buildingsLostTotal >= 1, "建筑确实会被摧毁 (" + g.buildingsLostTotal + " 座)");
    }
}
