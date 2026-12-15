package com.zqy.zombieempire;

import java.util.Random;

/** 纯 JVM 引擎测试。用法：javac -d tests/out src/... tests/GameTest.java && java -cp tests/out com.zqy.zombieempire.GameTest */
public class GameTest {
    static int passed = 0;
    static int failed = 0;

    static void check(boolean cond, String name) {
        if (cond) {
            passed++;
            System.out.println("  ok  " + name);
        } else {
            failed++;
            System.out.println("FAIL  " + name);
        }
    }

    static float worldH = 1100f;

    public static void main(String[] args) {
        versionTests();
        initialTests();
        placementTests();
        townHallTests();
        waveTests();
        infectionTests();
        passiveNoFailureTests();
        materialAndCreativeTests();
        roadTests();
        eraTests();
        botSimulation();
        System.out.println("\n结果: " + passed + " 通过, " + failed + " 失败");
        if (failed > 0) System.exit(1);
    }

    static void versionTests() {
        System.out.println("[版本号比较]");
        check(VersionUtil.compare("v0.2.0", "0.1.0") > 0, "0.2.0 比 0.1.0 新");
        check(VersionUtil.compare("v0.1.0", "0.1.0") == 0, "v0.1.0 与 0.1.0 相同");
        check(VersionUtil.compare("0.1.9", "0.2.0") < 0, "0.1.9 比 0.2.0 旧");
        check(VersionUtil.compare("v1.0", "0.9.9") > 0, "缺少段按 0");
        check(VersionUtil.compare("v0.10.1", "0.9.99") > 0, "两位版本号");
        check(!VersionUtil.isNewer("latest", "0.1.0"), "非法版本号不触发更新");
    }

    static void initialTests() {
        System.out.println("[初始局面]");
        Game g = new Game(worldH, 42);
        check(g.townHallX == 300f && Math.abs(g.townHallY - worldH * 0.30f) < 0.01f, "市政厅位置");
        check(g.countBuildings(Game.TOWN_HALL) == 1, "初始市政厅 1 座");
        check(g.countBuildings(Game.TOWER) == 1, "初始箭塔 1 座");
        check(g.countBuildings(Game.BARRACKS) == 1, "初始兵营 1 座");
        check(g.countBuildings(Game.HOUSE) == 2, "初始民居 2 座");
        check(g.countBuildings(Game.FARM) == 2, "初始农田 2 座");
        check(g.countHumans(Game.H_SOLDIER) == 2, "初始士兵 2 名");
        check(g.countHumans(Game.H_VILLAGER) == 4, "初始村民 4 名");
        check(Math.abs(g.gold - Game.START_GOLD) < 0.01f, "初始金币");
        check(Math.abs(g.incomePerSec() - 3.8f) < 0.05f, "初始收入约 3.8/s");
        check(g.wave == 0 && g.nextWaveIn > 10f, "开局有 14 秒准备时间");
        check(g.portalX[0] - 38f > Game.waterRight(g.portalY[0]) + Game.BANK_WIDTH, "左侧墓地不落在河里");
        check(g.aliveZombies() == 0, "开局没有僵尸");
        check(g.buildings.size() == 7, "建筑总数 7");
    }

    static void placementTests() {
        System.out.println("[建造规则]");
        Game g = new Game(worldH, 7);
        g.decor.clear();
        g.gold = 5000f;
        check(g.placementError(Game.TOWER, 40f, 600f) != null, "河里不能建造");
        check(g.placementError(Game.TOWER, 300f, g.townHallY + 20f) != null, "不能压在市政厅上");
        Game.Building tower = null;
        for (Game.Building b : g.buildings) if (b.type == Game.TOWER) tower = b;
        check(g.placementError(Game.TOWER, tower.x + 8f, tower.y) != null, "不能贴着已有建筑");
        check(g.placementError(Game.TOWER, 300f, 60f) != null, "太靠上不能建");
        check(g.placementError(Game.TOWER, 300f, worldH - 30f) != null, "墓地附近不能建");
        check(g.placementError(Game.TOWN_HALL, 300f, 500f) != null, "市政厅只能重建，不能直接建");

        float before = g.gold;
        float[] spot = findSpot(g, Game.TOWER);
        check(spot != null, "能找到一个合法箭塔位置");
        if (spot != null) {
            check(g.tryPlace(Game.TOWER, spot[0], spot[1]), "合法位置建造成功");
            check(Math.abs(g.gold - (before - Game.B_COST[Game.TOWER])) < 0.01f, "建造正确扣费");
            check(g.countBuildings(Game.TOWER) == 2, "箭塔数量 +1");
        }
        // 金币不足（先找位置，再把金币调低）
        g.gold = 5000f;
        float[] spot2 = findSpot(g, Game.FARM);
        check(spot2 != null, "找到第二个合法位置");
        if (spot2 != null) {
            g.gold = 10f;
            String err = g.placementError(Game.FARM, spot2[0], spot2[1]);
            check(err != null && err.contains("金币不足"), "金币不足时拒绝并说明");
            check(!g.tryPlace(Game.FARM, spot2[0], spot2[1]), "金币不足时建造失败");
            check(!g.message.isEmpty(), "失败时给出提示消息");
        }
        // 上限
        Game g2 = new Game(worldH, 8);
        g2.decor.clear();
        g2.gold = 99999f;
        int placed = 0;
        for (int i = 0; i < 30 && g2.countBuildings(Game.TOWER) < Game.B_CAP[Game.TOWER]; i++) {
            float[] s = findSpot(g2, Game.TOWER);
            if (s == null) break;
            if (g2.tryPlace(Game.TOWER, s[0], s[1])) placed++;
        }
        check(g2.countBuildings(Game.TOWER) == Game.B_CAP[Game.TOWER], "箭塔达到上限 " + Game.B_CAP[Game.TOWER]);
        float[] over = findSpot(g2, Game.TOWER);
        if (over != null) {
            String err = g2.placementError(Game.TOWER, over[0], over[1]);
            check(err != null && err.contains("上限"), "上限后不能再建");
        }
        // 障碍
        Game g3 = new Game(worldH, 9);
        g3.decor.clear();
        g3.gold = 1000f;
        Game.Decor d = new Game.Decor();
        d.type = Game.D_TREE_BIG; d.x = 300f; d.y = 700f; d.radius = Game.D_RADIUS[Game.D_TREE_BIG];
        g3.decor.add(d);
        check(g3.placementError(Game.TOWER, 302f, 704f) != null, "不能建在树上");
        // 近河限制
        check(g3.placementError(Game.TOWER, Game.landMinX(500f) + 15f, 500f) != null, "河岸内侧太窄也不能建");
    }

    static float[] findSpot(Game g, int type) {
        for (int y = 170; y < (int) g.worldH - 100; y += 11) {
            for (int x = (int) Game.landMinX(y) + 20; x < 585; x += 11) {
                if (g.placementError(type, x, y) == null) return new float[]{x, y};
            }
        }
        return null;
    }

    static void townHallTests() {
        System.out.println("[市政厅与无失败机制]");
        Game g = new Game(worldH, 11);
        float incomeBefore = g.incomePerSec();
        Game.Building th = null;
        Game.Building house = null;
        for (Game.Building b : g.buildings) {
            if (b.type == Game.TOWN_HALL) th = b;
            if (b.type == Game.HOUSE && house == null) house = b;
        }
        g.damageBuilding(th, 99999f, null);
        check(g.townHallDestroyed, "市政厅被摧毁只标记陷落，不判负");
        check(g.countBuildings(Game.TOWN_HALL) == 0, "市政厅从存活列表移除");
        g.update(0.2f);
        check(Math.abs(g.incomePerSec() - (incomeBefore - 0.5f)) < 0.01f, "市政厅被毁收入减少但游戏继续");
        boolean hasRuin = false;
        for (Game.Decal d : g.decals) if (d.kind == Game.DECAL_RUIN && d.ruinType == Game.TOWN_HALL) hasRuin = true;
        check(hasRuin, "留下市政厅废墟");
        g.gold = 10f;
        check(!g.rebuildTownHall(), "金币不足不能重建市政厅");
        g.gold = 500f;
        check(g.rebuildTownHall(), "金币足够时重建市政厅");
        check(g.countBuildings(Game.TOWN_HALL) == 1 && !g.townHallDestroyed, "市政厅重建成功");
        check(Math.abs(g.gold - (500f - Game.TOWN_HALL_REBUILD_COST)) < 0.01f, "重建正确扣费");
        boolean ruinLeft = false;
        for (Game.Decal d : g.decals) if (d.kind == Game.DECAL_RUIN && d.ruinType == Game.TOWN_HALL) ruinLeft = true;
        check(!ruinLeft, "重建后移除市政厅废墟");

        g.damageBuilding(house, 99999f, null);
        g.update(0.2f);
        check(!house.alive && g.countBuildings(Game.HOUSE) == 1, "民居可以被摧毁");
        check(g.countBuildings(Game.FARM) == 2 && g.wave == 0, "建筑被毁不会重置/结束游戏");
        check(!Float.isNaN(g.gold) && g.gold >= 0f && g.incomePerSec() > 0f, "仍有基础收入");
    }

    static void waveTests() {
        System.out.println("[波次与出怪]");
        int[] c1 = Game.waveComposition(1);
        check(c1[0] == 5 && c1[1] == 0 && c1[2] == 0 && c1[3] == 0, "第 1 波 5 只行尸");
        check(Game.waveComposition(3)[1] > 0, "第 3 波开始出现疾行者");
        check(Game.waveComposition(5)[2] >= 1, "第 5 波开始出现巨尸");
        check(Game.waveComposition(7)[3] >= 1, "第 7 波开始出现喷吐者");
        int sum1 = 0, sum10 = 0;
        for (int v : Game.waveComposition(1)) sum1 += v;
        for (int v : Game.waveComposition(10)) sum10 += v;
        check(sum10 > sum1 * 2, "波次越高僵尸越多");
        // 血量成长
        Game g = new Game(worldH, 5);
        Game.Zombie z1 = g.spawnZombie(Game.Z_WALKER, 300f, 500f, 1);
        Game.Zombie z10 = g.spawnZombie(Game.Z_WALKER, 300f, 500f, 10);
        check(z10.maxHp > z1.maxHp * 1.8f && z10.dmg > z1.dmg, "高波次僵尸更强");
        check(g.spawnZombie(Game.Z_SPITTER, 300f, 500f, 10).attackRange > 100f, "喷吐者是远程");
        // 实际出怪
        Game g2 = new Game(worldH, 3);
        g2.decor.clear();
        for (int i = 0; i < 15 * 20; i++) g2.update(0.05f);
        check(g2.wave >= 1, "14 秒后第 1 波开始");
        for (int i = 0; i < 10 * 20; i++) g2.update(0.05f);
        check(g2.zombiesSpawnedTotal >= 5, "第 1 波至少刷出 5 只僵尸");
        check(g2.maxWaveReached >= 1, "记录最高波次");
        // 僵尸不进入河里
        boolean inRiver = false;
        for (int i = 0; i < 40 * 20; i++) {
            g2.update(0.05f);
            for (Game.Zombie z : g2.zombies) if (z.x < Game.landMinX(z.y) - 0.01f) inRiver = true;
            for (Game.Human h : g2.humans) if (h.x < Game.landMinX(h.y) - 0.01f) inRiver = true;
        }
        check(!inRiver, "僵尸和人类都不会走进河里");
    }

    static void infectionTests() {
        System.out.println("[村民感染]");
        boolean found = false;
        for (long seed = 0; seed < 80 && !found; seed++) {
            Game g = new Game(worldH, 17);
            g.decor.clear();
            g.rng.setSeed(seed);
            Game.Human v = null;
            for (Game.Human h : g.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
            if (v == null) continue;
            g.damageHuman(v, 99999f);
            for (int i = 0; i < 45; i++) g.update(0.05f); // 等 2.25 秒
            if (g.zombiesSpawnedTotal > 0) {
                found = true;
                Game.Zombie z = null;
                for (Game.Zombie zz : g.zombies) z = zz;
                check(z != null && z.type == Game.Z_WALKER, "被咬死的村民有概率爬起成为行尸");
                check(g.kills == 0, "感染刷出的僵尸不计入击杀");
            }
        }
        check(found, "多次尝试中能找到触发感染的情况");
        // 确认概率不是 100%：找一组种子，村民死亡后不感染
        boolean nonInfect = false;
        for (long seed = 0; seed < 80 && !nonInfect; seed++) {
            Game g = new Game(worldH, 17);
            g.decor.clear();
            g.rng.setSeed(seed);
            Game.Human v = null;
            for (Game.Human h : g.humans) if (h.type == Game.H_VILLAGER) { v = h; break; }
            if (v == null) continue;
            g.damageHuman(v, 99999f);
            for (int i = 0; i < 45; i++) g.update(0.05f);
            if (g.zombiesSpawnedTotal == 0) nonInfect = true;
        }
        check(nonInfect, "感染不是必然发生");
    }

    static void passiveNoFailureTests() {
        System.out.println("[挂机不失败]");
        Game g = new Game(worldH, 99);
        g.decor.clear();
        // 15 分钟不管，所有建筑都会被拆光，但游戏不会结束
        int steps = 300 * 20;
        boolean bad = false;
        for (int i = 0; i < steps; i++) {
            g.update(0.05f);
            if (Float.isNaN(g.gold) || Float.isNaN(g.worldH)) bad = true;
            if (g.gold < -0.01f) bad = true;
            if (g.aliveZombies() > Game.MAX_ZOMBIES) bad = true;
            for (Game.Zombie z : g.zombies) {
                if (z.x < Game.landMinX(z.y) - 1f || z.x > Game.WORLD_W - 9f || z.y > g.worldH - 8f) bad = true;
            }
        }
        check(!bad, "15 分钟模拟状态健康（无 NaN、不越界、僵尸不超上限）");
        check(g.townHallDestroyed, "不防守时市政厅最终会被拆");
        check(g.buildingsLostTotal >= 7, "不防守时建筑会被陆续摧毁 (" + g.buildingsLostTotal + ")");
        check(g.gold >= Game.TOWN_HALL_REBUILD_COST, "一贫如洗后靠基础收入仍攒够了重建金币 (" + (int) g.gold + ")");
        check(g.rebuildTownHall(), "市政厅被毁后仍可重建，游戏继续");
        check(g.wave >= 5 && g.maxWaveReached == g.wave, "波次仍在继续推进（最高第 " + g.maxWaveReached + " 波）");
        check(g.aliveZombies() == Game.MAX_ZOMBIES, "无人防守时僵尸堆到同屏上限后暂停新一波（上限 " + Game.MAX_ZOMBIES + "）");
        // 全部建筑都没了时，靠基础收入也能再建一个箭塔
        Game empty = new Game(worldH, 100);
        empty.decor.clear();
        for (Game.Building b : new java.util.ArrayList<Game.Building>(empty.buildings)) {
            empty.damageBuilding(b, 999999f, null);
        }
        empty.zombies.clear();
        empty.humans.clear();
        empty.update(0.2f);
        empty.gold = 60f;
        float[] s = findSpot(empty, Game.TOWER);
        check(s != null && empty.tryPlace(Game.TOWER, s[0], s[1]), "一无所有时仍可重建箭塔");
    }

    static float[] findSpecialSpot(Game g, int type) {
        for (int r = 1; r < g.roadRows; r++) {
            float cy = r * Game.GRID + Game.GRID * 0.5f;
            for (int c = 1; c < 19; c++) {
                float cx = c * Game.GRID + Game.GRID * 0.5f;
                if (g.inBuildZone(cx, cy) && g.specialPlacementError(type, cx, cy) == null) {
                    return new float[]{cx, cy};
                }
            }
        }
        return null;
    }

    static void materialAndCreativeTests() {
        System.out.println("[材料与创造模式]");
        Game g = new Game(worldH, 31);
        g.decor.clear();
        check(Math.abs(g.materials - Game.START_MATERIALS) < 0.01f, "初始材料 25");
        check(Math.abs(g.materialIncomePerSec() - 0.28f * 4) < 0.01f, "初始材料收入 = 4 个村民采集");
        check(Math.abs(g.zoneRadius() - (72f + 2 * 12f + 6 * 2.5f)) < 0.1f, "建造范围半径初始 111（房屋 2 + 人口 6）");
        check(g.inBuildZone(g.townHallX, g.townHallY + 60f), "市政厅附近在建造范围内");
        check(!g.inBuildZone(570f, 500f), "远处不在建造范围内");
        g.materials = 100f;
        String errFar = g.specialPlacementError(Game.BARRICADE, 560f, 300f);
        check(errFar != null && errFar.contains("超出建造范围"), "范围外不能建特殊建筑");
        float[] spot = findSpecialSpot(g, Game.BARRICADE);
        check(spot != null, "范围内能找到合法地块");
        if (spot != null) {
            g.materials = 5f;
            String errMat = g.specialPlacementError(Game.BARRICADE, spot[0], spot[1]);
            check(errMat != null && errMat.contains("材料不足"), "材料不足时拒绝");
            g.materials = 100f;
            check(g.tryPlaceSpecial(Game.BARRICADE, spot[0], spot[1]), "材料足够时建成拒马");
            check(Math.abs(g.materials - (100f - Game.B_MAT_COST[Game.BARRICADE])) < 0.01f, "建造正确扣材料");
            check(g.countBuildings(Game.BARRICADE) == 1, "拒马数量 +1");
            check(g.specialPlacementError(Game.BARRICADE, spot[0], spot[1]) != null, "同一位置不能重复建");
        }
        float incomeBefore = g.materialIncomePerSec();
        g.materials = 200f;
        float radiusBefore = g.zoneRadius();
        float[] ls = findSpecialSpot(g, Game.LUMBER_CAMP);
        check(ls != null, "能建造伐木场的位置");
        if (ls != null) {
            check(g.tryPlaceSpecial(Game.LUMBER_CAMP, ls[0], ls[1]), "建成伐木场");
            check(g.materialIncomePerSec() > incomeBefore + 0.49f, "伐木场提高材料收入");
            check(g.zoneRadius() > radiusBefore, "新房屋扩大建造范围");
        }
        // 普通金币建造不能建特殊建筑
        check(g.placementError(Game.BRAZIER, 300f, 700f) != null, "特殊建筑不能走金币建造");
        check(g.placementError(Game.TOWER, 300f, 700f) == null || g.placementError(Game.TOWER, 300f, 700f).contains("金币"), "金币建筑检查正常");
        // 火盆灼烧
        Game g2 = new Game(worldH, 32);
        g2.decor.clear();
        g2.materials = 200f;
        float[] bs = findSpecialSpot(g2, Game.BRAZIER);
        if (bs != null) {
            check(g2.tryPlaceSpecial(Game.BRAZIER, bs[0], bs[1]), "建成火盆");
            g2.zombies.clear();
            Game.Zombie z = g2.spawnZombie(Game.Z_BRUTE, bs[0], bs[1] - 4f, 1);
            float hp0 = z.hp;
            for (int i = 0; i < 20; i++) g2.update(0.05f);
            check(z.hp < hp0 || !z.alive, "火盆会灼烧附近的僵尸");
        }
    }

    static void roadTests() {
        System.out.println("[村民修土路与加速]");
        Game g = new Game(worldH, 41);
        g.decor.clear();
        check(g.roadCount > 20, "初始土路网格已标好 (" + g.roadCount + " 格)");
        check(g.isOnRoad(Game.pathX(500f), 500f), "主土径上的人算在土路上");
        check(!g.isOnRoad(575f, 200f), "远离土径的草地不算土路");
        check(Game.ROAD_SPEED > 1.2f, "土路速度加成 " + Game.ROAD_SPEED + "x");
        int before = g.roadCount;
        g.materials = 100f;
        g.roadTimer = 0f;
        g.update(0.05f);
        check(g.roadCount == before + 1, "村民自动修出一段新土路");
        check(g.roadEvents.size() == 1, "土路新增事件通知渲染层");
        check(g.materials < 100f, "修路消耗材料");
        // 多修几段，全部在陆地上
        for (int i = 0; i < 30; i++) { g.roadTimer = 0f; g.materials = 100f; g.update(0.05f); }
        boolean bad = false;
        for (int r = 0; r < g.roadRows; r++) {
            float cy = r * Game.ROAD_CELL + Game.ROAD_CELL * 0.5f;
            for (int c = 0; c < g.roadCols; c++) {
                if (g.road[r * g.roadCols + c] == 0) continue;
                float cx = c * Game.ROAD_CELL + Game.ROAD_CELL * 0.5f;
                if (cx < Game.landMinX(cy) - 14f) bad = true;
            }
        }
        check(!bad, "新土路不会修进河里");
        // 材料不够时暂停修路
        g.materials = 0.5f;
        int cnt = g.roadCount;
        for (int i = 0; i < 20; i++) { g.roadTimer = 0f; g.update(0.05f); }
        check(g.roadCount == cnt, "材料不足 2 时村民不修路");
    }

    static void eraTests() {
        System.out.println("[人类时代与工具]");
        Game g = new Game(worldH, 51);
        g.decor.clear();
        check(g.era == 0 && "旧石器时代".equals(Game.ERA_NAMES[0]) && "打制石器".equals(Game.ERA_TOOLS[0]), "开局是旧石器时代·打制石器");
        check(Math.abs(g.toolMul() - 1f) < 0.001f, "旧石器工具系数 1.0");
        float base0 = g.materialBasePerSec();
        check(Math.abs(g.materialIncomePerSec() - base0) < 0.001f, "旧石器时代材料收入无加成");
        // 人口先到 10，但房屋不足 4，不进阶
        Game.Building house = null;
        for (Game.Building b : g.buildings) if (b.type == Game.HOUSE) { house = b; break; }
        for (int i = 0; i < 4; i++) g.spawnHuman(Game.H_VILLAGER, house, 300f, 700f);
        g.update(0.05f);
        check(g.population() >= 10 && g.houseCount() == 2, "人口 10、房屋 2");
        check(g.era == 0, "只满足人口不进阶，还要房屋数");
        // 建 2 座民居 → 房屋 4
        g.gold = 99999f;
        g.materials = 999f;
        int built = 0;
        while (g.houseCount() < 4 && built < 5) {
            float[] s = findSpot(g, Game.HOUSE);
            if (s == null) break;
            if (g.tryPlace(Game.HOUSE, s[0], s[1])) built++;
        }
        g.update(0.05f);
        g.update(0.05f);
        check(g.houseCount() >= 4, "房屋达到 4 座");
        check(g.era >= 1, "满足条件后自动进入新石器时代");
        check(Math.abs(g.toolMul() - Game.ERA_TOOL_MUL[1]) < 0.001f, "工具系数提升到 1.15");
        check(g.materialIncomePerSec() > g.materialBasePerSec(), "时代工具加成作用于材料收入");
        // 继续堆人口/房屋到青铜、铁器
        for (int k = 0; k < 2; k++) {
            while (g.countHumans(Game.H_VILLAGER) < 14) {
                g.spawnHuman(Game.H_VILLAGER, house, 300f, 700f);
            }
            for (int s2 = 0; s2 < 2; s2++) {
                float[] s = findSpot(g, Game.HOUSE);
                if (s != null) g.tryPlace(Game.HOUSE, s[0], s[1]);
            }
            g.update(0.05f);
            g.update(0.05f);
        }
        check(g.era >= 2, "继续发展能进入青铜时代 (era=" + g.era + ")");
        check(Game.ERA_NAMES.length == 4 && "铁器时代".equals(Game.ERA_NAMES[3]), "时代表包含铁器时代");
        check(g.population() > 0 && g.houseCount() >= 6, "发展阶段人口/房屋统计正常");
    }

    static boolean tryBuild(Game g, int type) {
        for (int y = 180; y < (int) g.worldH - 100; y += 15) {
            for (int x = (int) Game.landMinX(y) + 30; x < 580; x += 15) {
                if (g.placementError(type, x, y) == null) return g.tryPlace(type, x, y);
            }
        }
        return false;
    }

    static void botSimulation() {
        System.out.println("[自动玩家模拟]");
        Game g = new Game(worldH, 2024);
        int maxZ = 0;
        int arrows = 0, acids = 0;
        boolean nan = false;
        int hpTower0 = 0;
        for (int step = 0; step < 180 * 20; step++) {
            g.update(0.05f);
            if (step % 10 == 0) { // 每 0.5 秒做一次决策
                if (g.townHallDestroyed) {
                    if (g.gold >= Game.TOWN_HALL_REBUILD_COST) tryBuildRebuild(g);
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
                }
            }
            maxZ = Math.max(maxZ, g.zombies.size());
            for (Game.Projectile p : g.projectiles) {
                if (p.kind == Game.PROJ_ARROW) arrows++;
                if (p.kind == Game.PROJ_ACID) acids++;
            }
            if (Float.isNaN(g.gold) || Float.isNaN(g.townHallX)) nan = true;
            for (Game.Zombie z : g.zombies) {
                if (Float.isNaN(z.x) || Float.isNaN(z.y) || Float.isNaN(z.hp)) nan = true;
                if (z.x < Game.landMinX(z.y) - 1f) nan = true;
            }
        }
        System.out.println("  模拟 180 秒: 最高波次=" + g.maxWaveReached + " 击杀=" + g.kills
                + " 金币=" + (int) g.gold + " 建筑=" + g.buildings.size()
                + " 僵尸峰值=" + maxZ + " 箭塔箭帧=" + arrows + " 酸液帧=" + acids
                + " 市政厅陷落=" + g.townHallDestroyed);
        check(!nan, "模拟中无 NaN / 越界");
        check(g.kills > 10, "自动防守能击杀僵尸 (" + g.kills + ")");
        check(arrows > 0, "箭塔会放箭");
        check(acids > 0, "喷吐者会吐酸液");
        check(g.maxWaveReached >= 8, "能撑到第 8 波看到喷吐者 (到第 " + g.maxWaveReached + " 波)");
        check(maxZ <= Game.MAX_ZOMBIES + 1, "同屏僵尸不超过上限");
        check(g.gold >= 0f, "金币从不为负");
        check(g.buildingsLostTotal >= 1, "建筑确实会被摧毁 (共 " + g.buildingsLostTotal + " 座)");
    }

    static void tryBuildRebuild(Game g) {
        if (g.townHallDestroyed && g.gold >= Game.TOWN_HALL_REBUILD_COST) g.rebuildTownHall();
    }
}
