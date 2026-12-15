package com.zqy.zombieempire;

import java.util.ArrayList;
import java.util.Random;

/**
 * 《僵尸与帝国》纯 Java 游戏逻辑（不依赖 Android，方便在 JVM 上测试）。
 *
 * 玩家扮演帝国意志：上帝视角经营人类聚落，建造箭塔/兵营/民居/农田，
 * 抵御从墓地涌出的僵尸潮。任何建筑（包括市政厅）被摧毁都不会导致游戏失败，
 * 可以重建后继续玩。僵尸会无限来袭，记录“最高波次”。
 */
public class Game {

    public static final float WORLD_W = 600f;

    // —— 建筑 ——
    public static final int TOWN_HALL = 0, TOWER = 1, BARRACKS = 2, HOUSE = 3, FARM = 4;
    // 创造模式用“材料”建造的特殊建筑
    public static final int LUMBER_CAMP = 5, QUARRY = 6, BARRICADE = 7, BRAZIER = 8;
    public static final int BUILDING_TYPES = 9;
    /** 市政厅重建价 / 四种金币建筑价格（特殊建筑用材料，金币价为 0） */
    public static final int[] B_COST = {120, 45, 70, 35, 30, 0, 0, 0, 0};
    /** 特殊建筑需要的材料 */
    public static final int[] B_MAT_COST = {0, 0, 0, 0, 0, 25, 30, 10, 20};
    /** 同时存在上限（市政厅单独走重建） */
    public static final int[] B_CAP = {1, 10, 4, 8, 6, 4, 4, 8, 6};
    public static final float[] B_RADIUS = {44f, 22f, 32f, 24f, 34f, 28f, 28f, 16f, 16f};
    public static final float[] B_SPRITE_H = {96f, 84f, 72f, 58f, 56f, 50f, 54f, 34f, 42f};
    public static final float[] B_SPRITE_W = {96f, 56f, 76f, 60f, 84f, 60f, 64f, 44f, 40f};
    public static final float[] B_HP = {700f, 170f, 240f, 110f, 95f, 160f, 190f, 150f, 130f};
    public static final String[] B_NAMES = {"市政厅", "箭塔", "兵营", "民居", "农田",
            "伐木场", "采石场", "拒马", "火盆"};
    /** 创造模式网格边长（世界单位） */
    public static final float GRID = 32f;
    public static final float START_MATERIALS = 25f;
    /** 土路网格边长 / 在土路上人类移动速度倍率 */
    public static final float ROAD_CELL = 24f;
    public static final float ROAD_SPEED = 1.4f;
    public static final int MAX_ROAD_CELLS = 230;

    // —— 人类时代（自动演进，工具随时代升级） ——
    public static final String[] ERA_NAMES = {"旧石器时代", "新石器时代", "青铜时代", "铁器时代"};
    public static final String[] ERA_TOOLS = {"打制石器", "磨制石器", "青铜器", "铁器"};
    public static final float[] ERA_TOOL_MUL = {1.0f, 1.15f, 1.32f, 1.52f};
    public static final int[] ERA_POP_REQ = {0, 10, 14, 20};
    public static final int[] ERA_HOUSE_REQ = {0, 4, 6, 8};

    // —— 僵尸 ——
    public static final int Z_WALKER = 0, Z_RUNNER = 1, Z_BRUTE = 2, Z_SPITTER = 3;
    public static final int ZOMBIE_TYPES = 4;
    public static final float[] Z_HP = {38f, 24f, 150f, 34f};
    public static final float[] Z_DMG = {5f, 4f, 15f, 7f};
    public static final float[] Z_SPEED = {21f, 42f, 15f, 20f};
    public static final float[] Z_INTERVAL = {0.9f, 0.55f, 1.4f, 1.6f};
    public static final float[] Z_RANGE = {0f, 0f, 0f, 112f};
    public static final float[] Z_RADIUS = {11f, 10f, 16f, 11f};
    public static final float[] Z_SPRITE_H = {34f, 33f, 52f, 34f};
    public static final String[] Z_NAMES = {"行尸", "疾行者", "巨尸", "喷吐者"};
    public static final int MAX_ZOMBIES = 64;

    // —— 人类 ——
    public static final int H_VILLAGER = 0, H_SOLDIER = 1;
    public static final float[] H_SPRITE_H = {32f, 34f};

    // —— 装饰 ——
    public static final int D_TREE_BIG = 0, D_TREE_SMALL = 1, D_BUSH = 2, D_ROCK = 3, D_STUMP = 4, D_BONES = 5;
    public static final float[] D_RADIUS = {24f, 17f, 13f, 14f, 12f, 10f};
    public static final float[] D_SPRITE_H = {76f, 52f, 26f, 22f, 22f, 18f};

    // —— 贴地贴花 ——
    public static final int DECAL_BLOOD_RED = 0, DECAL_BLOOD_GREEN = 1,
            DECAL_CORPSE_HUMAN = 2, DECAL_CORPSE_ZOMBIE = 3, DECAL_RUIN = 4;

    // —— 投射物 ——
    public static final int PROJ_ARROW = 0, PROJ_ACID = 1;

    // —— 粒子 ——
    public static final int PART_DUST = 0, PART_SPARK = 1, PART_ICHOR = 2, PART_EMBER = 3;

    /**
     * 左侧河流的右岸线（世界单位），随 y 蜿蜒变化，大约在 x=35..81 之间。
     * 河水在 x < waterRight(y)；岸边长草/鹅卵石的镶边宽带 16，陆地活动区从 landMinX(y) 开始。
     */
    public static float waterRight(float y) {
        return 58f + 17f * (float) Math.sin(y * 0.0115f + 0.6f) + 6f * (float) Math.sin(y * 0.029f + 1.9f);
    }

    /** 岸边镶边宽度 */
    public static final float BANK_WIDTH = 16f;

    /** 陆地可活动的最左 x（随所在高度变化） */
    public static float landMinX(float y) { return waterRight(y) + BANK_WIDTH + 4f; }

    /** 右侧河流的左岸线（世界单位）：河在 x > riverRightEdge(y)，与左河一起蜿蜒夹住中间陆地 */
    public static float riverRightEdge(float y) {
        return WORLD_W - (54f + 15f * (float) Math.sin(y * 0.0125f + 2.2f) + 5f * (float) Math.sin(y * 0.033f + 0.4f));
    }

    /** 陆地可活动的最右 x（随所在高度变化） */
    public static float landMaxX(float y) { return riverRightEdge(y) - BANK_WIDTH - 4f; }

    public static final float START_GOLD = 85f;
    public static final float TOWN_HALL_REBUILD_COST = 120f;

    public static class Building {
        public int type;
        public float x, y; // 底部中心锚点
        public float hp, maxHp;
        public float hitFlash, attackAnim, actionTimer;
        public boolean alive = true;
        public float animT;

        public float attackY() { return y - B_RADIUS[type] * 0.35f; }
        public float centerY() { return y - B_SPRITE_H[type] * 0.5f; }
    }

    public static class Zombie {
        public int type;
        public int variant;
        public float x, y, hp, maxHp;
        public float speed, dmg, attackRange, attackInterval, cooldown;
        public float radius;
        public float retarget, hitFlash, attackAnim;
        public float facing = 1f;
        public float animPhase;
        public float vx, vy;
        public Building targetB;
        public Human targetH;
        public boolean alive = true;
    }

    public static class Human {
        public int type;
        public int variant;
        public float x, y, hp, maxHp;
        public float speed, dmg, attackRange, attackInterval, cooldown;
        public float radius;
        public float facing = 1f;
        public float animT;
        public float retarget;
        public Zombie target;
        public Building home;
        public float homeX, homeY;
        public float wanderTimer, wanderX, wanderY;
        public float hitFlash, attackAnim;
        public boolean alive = true;
    }

    public static class Projectile {
        public int kind;
        public float x, y;
        public float speed, dmg, angle;
        public float tx, ty;
        public Zombie targetZ;
        public Human targetH;
        public boolean done;
        public boolean fromTower;
    }

    public static class Decor {
        public int type;
        public float x, y, radius;
    }

    public static class Decal {
        public int kind;
        public int ruinType;
        public float x, y;
        public float life; // <0 表示永久（市政厅废墟）
        public float maxLife;
        public float rotation;
        public float scale = 1f;
    }

    public static class Particle {
        public int kind;
        public float x, y, vx, vy, life, maxLife, size;
    }

    public static class FloatText {
        public float x, y, life;
        public String text;
        public int style; // 0 金币，1 提示
    }

    private static class PendingSpawn {
        int type; float time; int portal;
    }

    private static class PendingInfect {
        float x, y, delay;
    }

    // ================== 公开状态 ==================
    public float worldH;
    public final Random rng;
    public float gold;
    public float materials;
    public int era;
    public float gameTime;
    public int wave;               // 已开始的最后一波（0 = 还没开始）
    public float nextWaveIn;       // 距离下一波开始
    public float waveSpawningLeft; // 本波还在陆续出怪的时间
    public int maxWaveReached;
    public int kills;
    public boolean hasRally;
    public float rallyX, rallyY;
    public boolean townHallDestroyed;
    public float townHallX, townHallY;
    public String message = "";
    public float messageTime;
    public int zombiesSpawnedTotal;
    public int buildingsLostTotal;

    public final ArrayList<Building> buildings = new ArrayList<Building>();
    public final ArrayList<Zombie> zombies = new ArrayList<Zombie>();
    public final ArrayList<Human> humans = new ArrayList<Human>();
    public final ArrayList<Decor> decor = new ArrayList<Decor>();
    public final ArrayList<Projectile> projectiles = new ArrayList<Projectile>();
    public final ArrayList<Decal> decals = new ArrayList<Decal>();
    public final ArrayList<Particle> particles = new ArrayList<Particle>();
    public final ArrayList<FloatText> texts = new ArrayList<FloatText>();

    private final ArrayList<PendingSpawn> pendingSpawns = new ArrayList<PendingSpawn>();
    private final ArrayList<PendingInfect> pendingInfects = new ArrayList<PendingInfect>();

    /** 土路网格（村民自动修建；人类走在上面会加速） */
    public int roadCols, roadRows;
    public byte[] road;
    public int roadCount;
    public float roadTimer;
    public final ArrayList<int[]> roadEvents = new ArrayList<int[]>();

    /** 三个墓地的锚点（底部中心） */
    public final float[] portalX = new float[3];
    public final float[] portalY = new float[3];

    private static final int MAX_DECALS = 70;
    private static final int MAX_PARTICLES = 160;

    public Game(float worldH, long seed) {
        this.worldH = Math.max(760f, worldH);
        this.rng = new Random(seed);
        reset();
    }

    /** 地面小路的中心线 x 坐标（渲染和装饰避让共用） */
    public static float pathX(float y) {
        return 300f + 34f * (float) Math.sin(y * 0.011f) + 12f * (float) Math.sin(y * 0.027f + 1.7f);
    }

    public float portalSpawnY() { return worldH - 80f; }

    // ================== 初始化 ==================
    public void reset() {
        buildings.clear(); zombies.clear(); humans.clear(); decor.clear();
        projectiles.clear(); decals.clear(); particles.clear(); texts.clear();
        pendingSpawns.clear(); pendingInfects.clear(); roadEvents.clear();
        gold = START_GOLD;
        materials = START_MATERIALS;
        era = 0;
        gameTime = 0f;
        wave = 0;
        nextWaveIn = 14f;
        waveSpawningLeft = 0f;
        maxWaveReached = 0;
        kills = 0;
        hasRally = false;
        townHallDestroyed = false;
        message = "";
        messageTime = 0f;
        zombiesSpawnedTotal = 0;
        buildingsLostTotal = 0;

        // 三个墓地每局位置随机（但都留在陆地上、不贴河）
        float pyL = worldH - 26f - rng.nextFloat() * 12f;
        portalY[0] = pyL;
        float lo0 = landMinX(pyL) + 42f, hi0 = Math.min(214f, landMaxX(pyL) - 46f);
        if (hi0 < lo0 + 1f) hi0 = lo0 + 1f;
        portalX[0] = lo0 + rng.nextFloat() * (hi0 - lo0);
        portalY[1] = worldH - 20f - rng.nextFloat() * 10f;
        portalX[1] = 280f + rng.nextFloat() * 40f;
        float pyR = worldH - 26f - rng.nextFloat() * 12f;
        portalY[2] = pyR;
        float hi2 = Math.min(448f, landMaxX(pyR) - 46f), lo2 = 400f;
        if (hi2 < lo2 + 1f) lo2 = hi2 - 1f;
        portalX[2] = lo2 + rng.nextFloat() * (hi2 - lo2);

        townHallX = 300f;
        townHallY = worldH * 0.30f;

        // 初始村落每局随机布局（市政厅位置固定，其它建筑在各自街区里随机）
        addBuildingRaw(TOWN_HALL, townHallX, townHallY, 1f);
        addInitialRandom(TOWER, 165f, 228f, 0.35f, 0.43f);
        addInitialRandom(BARRACKS, 378f, 446f, 0.38f, 0.45f);
        addInitialRandom(HOUSE, 155f, 222f, 0.46f, 0.54f);
        addInitialRandom(HOUSE, 380f, 446f, 0.48f, 0.56f);
        addInitialRandom(FARM, 160f, 228f, 0.60f, 0.68f);
        addInitialRandom(FARM, 385f, 445f, 0.60f, 0.69f);

        // 初始居民/守军
        for (int i = 0; i < buildings.size(); i++) {
            Building b = buildings.get(i);
            if (b.type == HOUSE) {
                for (int k = 0; k < 2; k++) spawnHuman(H_VILLAGER, b, b.x + rng.nextFloat() * 46f - 23f,
                        b.y + 8f + rng.nextFloat() * 14f);
            } else if (b.type == BARRACKS) {
                for (int k = 0; k < 2; k++) spawnHuman(H_SOLDIER, b, b.x + rng.nextFloat() * 40f - 20f,
                        b.y + 10f + rng.nextFloat() * 12f);
            } else if (b.type == TOWER) {
                b.actionTimer = 0.5f;
            }
        }
        seedDecor();
        initRoadGrid();
        roadTimer = 1.6f;
        say("墓地的泥土在动…… 准备迎战！");
        messageTime = 4f;
    }

    // ================== 土路 ==================
    /** 初始土路走廊（与渲染的土径一致）：主路 + 通往左右墓地的岔路 */
    public static boolean inInitialPath(float x, float y, float worldH, float portal0X, float portal0Y,
                                        float portal2X, float portal2Y) {
        if (y > worldH * 0.30f && Math.abs(x - pathX(y)) < 22f) return true;
        float baseY = worldH - 140f;
        for (int i = 0; i < 2; i++) {
            float ex = i == 0 ? portal0X : portal2X;
            float ey = i == 0 ? portal0Y : portal2Y;
            float ctrlX = (300f + ex) * 0.5f + (ex > 300f ? 60f : -60f);
            float ctrlY = (baseY + ey) * 0.5f;
            for (int k = 0; k <= 20; k++) {
                float t = k / 20f;
                float mt = 1f - t;
                float bx = mt * mt * 300f + 2f * mt * t * ctrlX + t * t * ex;
                float by = mt * mt * baseY + 2f * mt * t * ctrlY + t * t * ey;
                float dx = x - bx, dy = y - by;
                if (dx * dx + dy * dy < 14f * 14f) return true;
            }
        }
        return false;
    }

    private void initRoadGrid() {
        roadCols = (int) Math.ceil(WORLD_W / ROAD_CELL);
        roadRows = (int) Math.ceil(worldH / ROAD_CELL);
        road = new byte[roadCols * roadRows];
        roadCount = 0;
        for (int r = 0; r < roadRows; r++) {
            float cy = r * ROAD_CELL + ROAD_CELL * 0.5f;
            for (int c = 0; c < roadCols; c++) {
                float cx = c * ROAD_CELL + ROAD_CELL * 0.5f;
                if (inInitialPath(cx, cy, worldH, portalX[0], portalY[0], portalX[2], portalY[2])) {
                    road[r * roadCols + c] = 1;
                    roadCount++;
                }
            }
        }
    }

    /** 人类是否正站在土路上 */
    public boolean isOnRoad(float x, float y) {
        if (road == null) return false;
        int c = (int) (x / ROAD_CELL);
        int r = (int) (y / ROAD_CELL);
        if (c < 0 || r < 0 || c >= roadCols || r >= roadRows) return false;
        return road[r * roadCols + c] != 0;
    }

    /** 村民每隔一会儿自动修一段新土路（消耗 1 材料），原来土路不消耗 */
    private void updateRoads(float dt) {
        if (road == null) return;
        if (roadCount >= MAX_ROAD_CELLS) return;
        if (materials < 2f) return;
        roadTimer -= dt;
        if (roadTimer > 0f) return;
        roadTimer = 2.4f + rng.nextFloat() * 1.4f;
        int bestIdx = -1;
        float bestScore = -1e9f;
        for (int r = 1; r < roadRows - 1; r++) {
            float cy = r * ROAD_CELL + ROAD_CELL * 0.5f;
            for (int c = 1; c < roadCols - 1; c++) {
                int idx = r * roadCols + c;
                if (road[idx] != 0) continue;
                boolean adj = road[idx - 1] != 0 || road[idx + 1] != 0
                        || road[idx - roadCols] != 0 || road[idx + roadCols] != 0;
                if (!adj) continue;
                float cx = c * ROAD_CELL + ROAD_CELL * 0.5f;
                if (cx < landMinX(cy) + 12f || cx > landMaxX(cy) - 14f) continue;
                if (cy < 70f || cy > worldH - 16f) continue;
                float nearest = 1e9f;
                for (int i = 0; i < buildings.size(); i++) {
                    Building b = buildings.get(i);
                    if (!b.alive) continue;
                    float d = dist(cx, cy, b.x, b.y);
                    if (d < nearest) nearest = d;
                }
                for (int i = 0; i < portalX.length; i++) {
                    float d = dist(cx, cy, portalX[i], portalY[i]);
                    if (d < nearest) nearest = d;
                }
                float score = rng.nextFloat() * 18f - nearest * 0.05f;
                if (cy < worldH * 0.26f) score -= 18f;
                if (score > bestScore) { bestScore = score; bestIdx = idx; }
            }
        }
        if (bestIdx < 0) return;
        road[bestIdx] = 1;
        roadCount++;
        int bc = bestIdx % roadCols;
        int br = bestIdx / roadCols;
        float cx = bc * ROAD_CELL + ROAD_CELL * 0.5f;
        float cy = br * ROAD_CELL + ROAD_CELL * 0.5f;
        materials = Math.max(0f, materials - 1f);
        roadEvents.add(new int[]{bc, br});
        addDust(cx, cy, 2);
    }

    private Building addInitialRandom(int type, float xMin, float xMax, float fMin, float fMax) {
        for (int i = 0; i < 160; i++) {
            float x = xMin + rng.nextFloat() * (xMax - xMin);
            float y = worldH * (fMin + rng.nextFloat() * (fMax - fMin));
            if (siteError(type, x, y) == null) return addBuildingRaw(type, x, y, 1f);
        }
        // 兜底：按网格找合法位置
        for (int yy = (int) (worldH * fMin); yy <= (int) (worldH * fMax); yy += 8) {
            for (int xx = 100; xx < 520; xx += 8) {
                if (siteError(type, xx, yy) == null) return addBuildingRaw(type, xx, yy, 1f);
            }
        }
        return addBuildingRaw(type, (xMin + xMax) * 0.5f, worldH * (fMin + fMax) * 0.5f, 1f);
    }

    private void seedDecor() {
        int target = 16;
        int tries = 0;
        while (decor.size() < target && tries++ < 240) {
            float r = rng.nextFloat();
            int type;
            if (r < 0.20f) type = D_TREE_BIG;
            else if (r < 0.45f) type = D_TREE_SMALL;
            else if (r < 0.68f) type = D_BUSH;
            else if (r < 0.84f) type = D_ROCK;
            else if (r < 0.94f) type = D_STUMP;
            else type = D_BONES;
            float rad = D_RADIUS[type];
            float x = 30f + rng.nextFloat() * (WORLD_W - 60f);
            float y = 90f + rng.nextFloat() * (worldH - 190f);
            if (!validDecorSpot(type, x, y)) continue;
            Decor d = new Decor();
            d.type = type; d.x = x; d.y = y; d.radius = rad;
            decor.add(d);
        }
    }

    private boolean validDecorSpot(int type, float x, float y) {
        float rad = D_RADIUS[type];
        if (x - rad < waterRight(y) + BANK_WIDTH + 12f) return false;
        if (Math.abs(x - pathX(y)) < rad + 28f) return false;
        for (int i = 0; i < portalX.length; i++) {
            if (dist(x, y, portalX[i], portalY[i]) < 100f) return false;
        }
        if (dist(x, y, townHallX, townHallY) < 150f) return false;
        for (Building b : buildings) {
            float halfW = B_SPRITE_W[b.type] * 0.5f;
            if (Math.abs(x - b.x) < halfW + rad + 10f && y > b.y - B_SPRITE_H[b.type] - rad - 10f && y < b.y + rad + 12f) {
                return false;
            }
        }
        for (Decor d : decor) {
            if (dist(x, y, d.x, d.y) < rad + d.radius + 12f) return false;
        }
        // 不要贴着城镇最上方、屏幕边缘
        return y > 80f && y < worldH - 95f && x > landMinX(y) + rad + 8f && x < landMaxX(y) - rad - 8f;
    }

    private Building addBuildingRaw(int type, float x, float y, float hpMul) {
        Building b = new Building();
        b.type = type; b.x = x; b.y = y;
        b.maxHp = B_HP[type] * hpMul;
        b.hp = b.maxHp;
        if (type == TOWER) b.actionTimer = 0.4f + rng.nextFloat() * 0.3f;
        else if (type == BARRACKS) b.actionTimer = 3f + rng.nextFloat() * 2f;
        else if (type == HOUSE) b.actionTimer = 6f + rng.nextFloat() * 4f;
        else if (type == BRAZIER) b.actionTimer = 0.25f + rng.nextFloat() * 0.2f;
        buildings.add(b);
        return b;
    }

    // ================== 查询 ==================
    public float incomePerSec() {
        float v = 0.5f;
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (b.type == TOWN_HALL) v += 0.5f;
            else if (b.type == HOUSE) v += 0.8f;
            else if (b.type == FARM) v += 0.6f;
        }
        return v;
    }

    /** 当前时代的工具系数（影响人类攻击、箭塔、火盆与材料采集） */
    public float toolMul() { return ERA_TOOL_MUL[era]; }

    /** 下一个时代是否已满足条件（人口 + 房屋） */
    public boolean canAdvanceEra() {
        if (era + 1 >= ERA_NAMES.length) return false;
        return population() >= ERA_POP_REQ[era + 1] && houseCount() >= ERA_HOUSE_REQ[era + 1];
    }

    private void checkEraAdvance() {
        while (canAdvanceEra()) {
            era++;
            say("进入" + ERA_NAMES[era] + "！工具升级为" + ERA_TOOLS[era] + "，战斗与采集效率提高");
            messageTime = 3.4f;
            addDust(townHallX, townHallY - 30f, 8);
            for (int i = 0; i < 5; i++) addParticle(PART_SPARK, townHallX + rng.nextFloat() * 60f - 30f,
                    townHallY - 60f - rng.nextFloat() * 30f, rng.nextFloat() * 10f - 5f, -14f);
        }
    }

    /** 当前时代各种工具的总加成（材料/攻击）；材料收入用 skill 描述：村民与伐木场/采石场 */
    public float materialBasePerSec() {
        float v = 0.28f * countHumans(H_VILLAGER);
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (b.type == LUMBER_CAMP || b.type == QUARRY) v += 0.5f;
        }
        return v;
    }

    /** 村民与伐木场/采石场带来的材料收入（每秒，含时代工具加成） */
    public float materialIncomePerSec() {
        return materialBasePerSec() * toolMul();
    }

    /** 人口：存活的村民 + 士兵 */
    public int population() {
        return countHumans(H_VILLAGER) + countHumans(H_SOLDIER);
    }

    /** 房屋数：民居 + 伐木场 + 采石场（都算人类住的房子） */
    public int houseCount() {
        int n = 0;
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (b.type == HOUSE || b.type == LUMBER_CAMP || b.type == QUARRY) n++;
        }
        return n;
    }

    /** 创造模式的建造范围半径：由房屋数与人口共同决定 */
    public float zoneRadius() {
        float r = 72f + houseCount() * 12f + population() * 2.5f;
        return Math.min(200f, r);
    }

    /** 该点是否在可建造范围内（市政厅与每座房屋周围的一圈范围之并） */
    public boolean inBuildZone(float x, float y) {
        float r = zoneRadius() * zoneRadius();
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (b.type == TOWN_HALL || b.type == HOUSE || b.type == LUMBER_CAMP || b.type == QUARRY) {
                float dx = x - b.x, dy = y - b.y;
                if (dx * dx + dy * dy <= r) return true;
            }
        }
        return false;
    }

    public int countBuildings(int type) {
        int n = 0;
        for (Building b : buildings) if (b.alive && b.type == type) n++;
        return n;
    }

    public int aliveZombies() {
        int n = 0;
        for (Zombie z : zombies) if (z.alive) n++;
        return n;
    }

    public int countHumans(int type) {
        int n = 0;
        for (Human h : humans) if (h.alive && h.type == type) n++;
        return n;
    }

    public int pendingCount() { return pendingSpawns.size(); }

    public boolean isWaveSpawning() { return !pendingSpawns.isEmpty() || waveSpawningLeft > 0f; }

    public void say(String s) {
        message = s;
        messageTime = 2.4f;
    }

    public void setRally(float x, float y) {
        hasRally = true;
        rallyY = clamp(y, 12f, worldH - 12f);
        rallyX = clamp(x, landMinX(rallyY) + 2f, landMaxX(rallyY) - 2f);
    }

    // ================== 建造 ==================
    /** 位置本身是否可建（不含金币/材料/上限判定）。返回 null 表示位置可用。 */
    private String siteError(int type, float x, float y) {
        float halfW = B_SPRITE_W[type] * 0.5f;
        if (x - halfW < landMinX(y) + 10f) return "太靠近河边了";
        if (x + halfW > landMaxX(y) - 10f) return "太靠近河边了";
        if (y - B_SPRITE_H[type] < 6f) return "太靠上了";
        if (y > worldH - 82f) return "太靠近墓地了";
        if (dist(x, y, townHallX, townHallY) < 72f) return "离市政厅太近";
        for (int i = 0; i < portalX.length; i++) {
            if (dist(x, y, portalX[i], portalY[i]) < 92f) return "太靠近墓地了";
        }
        float rc = B_RADIUS[type];
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (dist(x, y, b.x, b.y) < rc + B_RADIUS[b.type] + 10f) return "离其他建筑太近";
        }
        for (Decor d : decor) {
            float hw = D_RADIUS[d.type] * 1.1f + halfW * 0.35f;
            if (Math.abs(x - d.x) < hw && y > d.y - D_SPRITE_H[d.type] && y < d.y + 14f) return "这里有障碍物";
            if (dist(x, y, d.x, d.y) < rc * 0.8f + d.radius + 4f) return "这里有障碍物";
        }
        return null;
    }

    /** 普通（金币）建筑的建造检查；返回 null 表示可以建。 */
    public String placementError(int type, float x, float y) {
        if (type < TOWER || type > FARM) return "这种建筑不能直接建造";
        if (gold + 0.001f < B_COST[type]) return "金币不足（需要 " + B_COST[type] + "）";
        if (countBuildings(type) >= B_CAP[type]) return B_NAMES[type] + "已达上限";
        return siteError(type, x, y);
    }

    /** 创造模式（材料）特殊建筑的建造检查；返回 null 表示可以建。 */
    public String specialPlacementError(int type, float x, float y) {
        if (type < LUMBER_CAMP || type > BRAZIER) return "这种建筑不能直接建造";
        if (materials + 0.001f < B_MAT_COST[type]) return "材料不足（需要 " + B_MAT_COST[type] + "）";
        if (countBuildings(type) >= B_CAP[type]) return B_NAMES[type] + "已达上限";
        if (!inBuildZone(x, y)) return "超出建造范围（多建民居、增加人口可扩大范围）";
        return siteError(type, x, y);
    }

    /** 用材料在创造模式里建造特殊建筑 */
    public boolean tryPlaceSpecial(int type, float x, float y) {
        String err = specialPlacementError(type, x, y);
        if (err != null) {
            say(err);
            return false;
        }
        materials -= B_MAT_COST[type];
        Building b = addBuildingRaw(type, x, y, 1f);
        addDust(x, y - B_SPRITE_H[type] * 0.3f, 5);
        if (type == BRAZIER) b.actionTimer = 0.25f;
        return true;
    }

    public boolean tryPlace(int type, float x, float y) {
        String err = placementError(type, x, y);
        if (err != null) {
            say(err);
            return false;
        }
        gold -= B_COST[type];
        Building b = addBuildingRaw(type, x, y, 1f);
        if (type == HOUSE) {
            // 新民居马上给一位村民
            spawnHuman(H_VILLAGER, b, x + rng.nextFloat() * 30f - 15f, y + 10f);
            b.actionTimer = 12f;
        } else if (type == BARRACKS) {
            spawnHuman(H_SOLDIER, b, x + rng.nextFloat() * 30f - 15f, y + 10f);
            b.actionTimer = 10f;
        }
        addDust(x, y - B_SPRITE_H[type] * 0.3f, 5);
        return true;
    }

    public boolean rebuildTownHall() {
        if (!townHallDestroyed) {
            say("市政厅还在");
            return false;
        }
        if (gold + 0.001f < TOWN_HALL_REBUILD_COST) {
            say("金币不足（重建需要 " + (int) TOWN_HALL_REBUILD_COST + "）");
            return false;
        }
        for (Building b : buildings) {
            if (b.alive && dist(townHallX, townHallY, b.x, b.y) < 70f) {
                say("市政厅原址被占用");
                return false;
            }
        }
        gold -= TOWN_HALL_REBUILD_COST;
        // 移除旧废墟贴花
        for (int i = decals.size() - 1; i >= 0; i--) {
            Decal d = decals.get(i);
            if (d.kind == DECAL_RUIN && d.ruinType == TOWN_HALL) decals.remove(i);
        }
        addBuildingRaw(TOWN_HALL, townHallX, townHallY, 1f);
        townHallDestroyed = false;
        say("市政厅重建完成！");
        addDust(townHallX, townHallY - 20f, 7);
        return true;
    }

    // ================== 主更新 ==================
    public void update(float dt) {
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;
        gameTime += dt;
        if (messageTime > 0f) messageTime -= dt;
        gold += incomePerSec() * dt;
        if (gold > 99999f) gold = 99999f;
        materials += materialIncomePerSec() * dt;
        if (materials > 99999f) materials = 99999f;

        checkEraAdvance();
        updateWaves(dt);
        updatePendingSpawns(dt);
        updateBuildings(dt);
        updateRoads(dt);
        updateHumans(dt);
        updateZombies(dt);
        updateProjectiles(dt);
        updateInfections(dt);
        separateZombies();
        removeDead();
        updateEffects(dt);
    }

    private void updateWaves(float dt) {
        if (wave == 0) {
            nextWaveIn -= dt;
            if (nextWaveIn <= 0f) startWave(1);
            return;
        }
        if (waveSpawningLeft > 0f) waveSpawningLeft -= dt;
        nextWaveIn -= dt;
        if (waveSpawningLeft <= 0f && pendingSpawns.isEmpty() && nextWaveIn <= 0f) {
            startWave(wave + 1);
        }
    }

    /** 第 n 波的僵尸构成：{行尸, 疾行者, 巨尸, 喷吐者}。 */
    public static int[] waveComposition(int n) {
        int total = 4 + (int) (n * 1.6f);
        int brutes = n >= 5 ? Math.min(6, 1 + (n - 5) / 4) : 0;
        int spitters = n >= 7 ? Math.min(5, 1 + (n - 7) / 3) : 0;
        int runners = n >= 3 ? Math.min((int) (total * 0.4f), (n - 1) * 2) : 0;
        int walkers = Math.max(1, total - brutes - spitters - runners);
        return new int[]{walkers, runners, brutes, spitters};
    }

    public void startWave(int n) {
        wave = n;
        if (n > maxWaveReached) maxWaveReached = n;
        ArrayList<Integer> list = new ArrayList<Integer>();
        int[] comp = waveComposition(n);
        for (int i = 0; i < comp[0]; i++) list.add(Z_WALKER);
        for (int i = 0; i < comp[1]; i++) list.add(Z_RUNNER);
        for (int i = 0; i < comp[2]; i++) list.add(Z_BRUTE);
        for (int i = 0; i < comp[3]; i++) list.add(Z_SPITTER);
        // 打乱
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = list.get(i); list.set(i, list.get(j)); list.set(j, t);
        }
        float duration = Math.min(10f, 2.5f + n * 0.35f);
        int m = list.size();
        for (int i = 0; i < m; i++) {
            PendingSpawn p = new PendingSpawn();
            p.type = list.get(i);
            p.time = m <= 1 ? 0f : duration * i / (m - 1);
            p.portal = rng.nextInt(3);
            pendingSpawns.add(p);
        }
        waveSpawningLeft = duration;
        float gap = Math.max(7f, 16f - n * 0.35f);
        nextWaveIn = duration + gap;
        String extra = "";
        if (n == 3) extra = " 疾行者出现了！";
        else if (n == 5) extra = " 巨尸出现了！";
        else if (n == 7) extra = " 喷吐者出现了！";
        say("第 " + n + " 波僵尸来袭！" + extra);
        messageTime = 2.8f;
    }

    private float hpScaleFor(int w) {
        w = Math.max(1, w);
        return 1f + 0.12f * (w - 1) + 0.0025f * (w - 1) * (w - 1);
    }

    private float dmgScaleFor(int w) {
        w = Math.max(1, w);
        return 1f + 0.055f * (w - 1) + 0.0007f * w * w;
    }

    private void updatePendingSpawns(float dt) {
        for (int i = pendingSpawns.size() - 1; i >= 0; i--) {
            PendingSpawn p = pendingSpawns.get(i);
            p.time -= dt;
            if (p.time > 0f) continue;
            if (aliveZombies() >= MAX_ZOMBIES) {
                p.time = 0.4f;
                continue;
            }
            float sx = portalX[p.portal] + rng.nextFloat() * 44f - 22f;
            float sy = portalY[p.portal] - 6f - rng.nextFloat() * 16f;
            spawnZombie(p.type, sx, sy, Math.max(1, wave));
            pendingSpawns.remove(i);
        }
    }

    public Zombie spawnZombie(int type, float x, float y, int waveForStats) {
        Zombie z = new Zombie();
        z.type = type;
        float hs = hpScaleFor(waveForStats);
        float ds = dmgScaleFor(waveForStats);
        z.maxHp = Z_HP[type] * hs;
        z.hp = z.maxHp;
        z.dmg = Z_DMG[type] * ds;
        z.speed = Math.min(Z_SPEED[type] * 1.2f, Z_SPEED[type] * (1f + 0.008f * (waveForStats - 1)));
        z.attackInterval = Z_INTERVAL[type];
        z.attackRange = Z_RANGE[type];
        z.radius = Z_RADIUS[type];
        z.y = clamp(y, 14f, worldH - 10f);
        z.x = clamp(x, landMinX(z.y) + 2f, landMaxX(z.y) - 2f);
        z.cooldown = rng.nextFloat() * 0.6f;
        z.retarget = rng.nextFloat() * 0.4f;
        z.animPhase = rng.nextFloat() * 6.28f;
        z.variant = rng.nextInt(3);
        zombies.add(z);
        zombiesSpawnedTotal++;
        return z;
    }

    public Human spawnHuman(int type, Building home, float x, float y) {
        Human h = new Human();
        h.type = type;
        h.home = home;
        h.homeX = home != null ? home.x : x;
        h.homeY = home != null ? home.y + 12f : y;
        if (type == H_SOLDIER) {
            h.maxHp = 78f * (1f + 0.08f * era); h.dmg = 10f; h.speed = 56f; h.attackInterval = 0.72f; h.radius = 11f;
        } else {
            h.maxHp = 26f; h.dmg = 0f; h.speed = 34f; h.attackInterval = 1f; h.radius = 9f;
        }
        h.hp = h.maxHp;
        h.y = clamp(y, 12f, worldH - 12f);
        h.x = clamp(x, landMinX(h.y), landMaxX(h.y));
        h.wanderX = h.homeX; h.wanderY = h.homeY + rng.nextFloat() * 30f;
        h.wanderTimer = 1f + rng.nextFloat() * 3f;
        h.animT = rng.nextFloat() * 5f;
        h.retarget = rng.nextFloat() * 0.3f;
        h.variant = rng.nextInt(4);
        humans.add(h);
        return h;
    }

    // ================== 建筑 ==================
    private void updateBuildings(float dt) {
        for (int i = 0; i < buildings.size(); i++) {
            Building b = buildings.get(i);
            if (!b.alive) continue;
            b.animT += dt;
            if (b.hitFlash > 0f) b.hitFlash -= dt;
            if (b.attackAnim > 0f) b.attackAnim -= dt;
            if (b.type == TOWER) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    Zombie z = nearestZombie(b.x, b.centerY(), 190f);
                    if (z != null) {
                        Projectile p = new Projectile();
                        p.kind = PROJ_ARROW;
                        p.x = b.x; p.y = b.y - B_SPRITE_H[TOWER] * 0.74f;
                        p.speed = 400f; p.dmg = 13f * toolMul();
                        p.targetZ = z;
                        p.tx = z.x; p.ty = z.y - 8f;
                        projectiles.add(p);
                        b.actionTimer = 0.9f;
                        b.attackAnim = 0.2f;
                    } else {
                        b.actionTimer = 0.1f;
                    }
                }
            } else if (b.type == BARRACKS) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    if (ownHumans(b, H_SOLDIER) < 2 && countHumans(H_SOLDIER) < 9) {
                        spawnHuman(H_SOLDIER, b, b.x + rng.nextFloat() * 30f - 15f, b.y + 8f + rng.nextFloat() * 8f);
                        addDust(b.x, b.y - 6f, 3);
                        b.actionTimer = 11f;
                    } else {
                        b.actionTimer = 1.5f;
                    }
                }
            } else if (b.type == HOUSE) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    if (ownHumans(b, H_VILLAGER) < 2 && countHumans(H_VILLAGER) < 14) {
                        spawnHuman(H_VILLAGER, b, b.x + rng.nextFloat() * 34f - 17f, b.y + 8f + rng.nextFloat() * 8f);
                        b.actionTimer = 13f;
                    } else {
                        b.actionTimer = 2f;
                    }
                }
            } else if (b.type == BRAZIER) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    b.actionTimer = 0.25f;
                    float bx = b.x, by = b.y - 14f;
                    for (int k = 0; k < zombies.size(); k++) {
                        Zombie z = zombies.get(k);
                        if (!z.alive) continue;
                        float dx = z.x - bx, dy = z.y - by;
                        if (dx * dx + dy * dy <= 62f * 62f) {
                            damageZombie(z, 1.6f * toolMul());
                        }
                    }
                    if (rng.nextFloat() < 0.5f) {
                        addParticle(PART_EMBER, bx + rng.nextFloat() * 12f - 6f, b.y - 34f,
                                rng.nextFloat() * 12f - 6f, -18f - rng.nextFloat() * 14f);
                    }
                }
            }
        }
    }

    private int ownHumans(Building b, int type) {
        int n = 0;
        for (Human h : humans) if (h.alive && h.type == type && h.home == b) n++;
        return n;
    }

    private Zombie nearestZombie(float x, float y, float range) {
        float best = range * range;
        Zombie bestZ = null;
        for (Zombie z : zombies) {
            if (!z.alive) continue;
            float dx = z.x - x, dy = (z.y - 10f) - y;
            float d2 = dx * dx + dy * dy;
            if (d2 <= best) { best = d2; bestZ = z; }
        }
        return bestZ;
    }

    // ================== 人类 ==================
    private void updateHumans(float dt) {
        for (int i = 0; i < humans.size(); i++) {
            Human h = humans.get(i);
            if (!h.alive) continue;
            h.animT += dt;
            if (h.hitFlash > 0f) h.hitFlash -= dt;
            if (h.attackAnim > 0f) h.attackAnim -= dt;
            if (h.cooldown > 0f) h.cooldown -= dt;
            if (h.type == H_SOLDIER) updateSoldier(h, dt);
            else updateVillager(h, dt);
        }
    }

    private void updateSoldier(Human h, float dt) {
        float speedMul = isOnRoad(h.x, h.y) ? ROAD_SPEED : 1f;
        h.retarget -= dt;
        if (h.target != null && (!h.target.alive || dist(h.x, h.y, h.target.x, h.target.y) > 420f)) {
            h.target = null;
        }
        if (h.retarget <= 0f) {
            h.retarget = 0.35f + rng.nextFloat() * 0.15f;
            Zombie z = nearestZombie(h.x, h.y, 300f);
            if (z != null) h.target = z;
        }
        if (h.target != null) {
            Zombie z = h.target;
            float dx = z.x - h.x, dy = z.y - h.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            h.facing = dx < 0 ? -1f : 1f;
            float reach = 15f + z.radius;
            if (d > reach) {
                float step = Math.min(h.speed * speedMul * dt, d - reach);
                if (d > 0.001f) {
                    h.x += dx / d * step;
                    h.y += dy / d * step;
                }
            } else if (h.cooldown <= 0f) {
                h.cooldown = h.attackInterval;
                h.attackAnim = 0.2f;
                damageZombie(z, h.dmg * toolMul());
            }
        } else {
            float tx, ty;
            if (hasRally) { tx = rallyX; ty = rallyY; }
            else { tx = h.homeX; ty = h.homeY + (h.home != null ? 14f : 0f); }
            float dx = tx - h.x, dy = ty - h.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 14f) {
                float step = Math.min(h.speed * 0.8f * speedMul * dt, d - 10f);
                h.x += dx / d * step;
                h.y += dy / d * step;
                h.facing = dx < 0 ? -1f : 1f;
            }
        }
        h.y = clamp(h.y, 12f, worldH - 12f);
        h.x = clamp(h.x, landMinX(h.y), landMaxX(h.y));
    }

    private void updateVillager(Human h, float dt) {
        float speedMul = isOnRoad(h.x, h.y) ? ROAD_SPEED : 1f;
        Zombie threat = nearestZombie(h.x, h.y, 88f);
        if (threat != null) {
            float dx = h.x - threat.x;
            float dy = h.y - threat.y;
            // 逃跑方向略偏向上方（往镇子里跑）
            dy -= 18f;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < 0.001f) { dx = 1f; dy = -1f; d = 1.414f; }
            h.x += dx / d * h.speed * speedMul * dt;
            h.y += dy / d * h.speed * speedMul * dt;
            h.facing = dx < 0 ? -1f : 1f;
        } else {
            h.wanderTimer -= dt;
            if (h.wanderTimer <= 0f) {
                h.wanderTimer = 2f + rng.nextFloat() * 3f;
                h.wanderX = clamp(h.homeX + rng.nextFloat() * 50f - 25f, 14f, WORLD_W - 14f);
                h.wanderY = clamp(h.homeY + rng.nextFloat() * 36f - 8f, 14f, worldH - 20f);
            }
            float dx = h.wanderX - h.x, dy = h.wanderY - h.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 6f) {
                float step = Math.min(20f * speedMul * dt, d);
                h.x += dx / d * step;
                h.y += dy / d * step;
                h.facing = dx < 0 ? -1f : 1f;
            }
        }
        h.y = clamp(h.y, 12f, worldH - 12f);
        h.x = clamp(h.x, landMinX(h.y), landMaxX(h.y));
    }

    // ================== 僵尸 ==================
    private void updateZombies(float dt) {
        for (int i = 0; i < zombies.size(); i++) {
            Zombie z = zombies.get(i);
            if (!z.alive) continue;
            if (z.hitFlash > 0f) z.hitFlash -= dt;
            if (z.attackAnim > 0f) z.attackAnim -= dt;
            if (z.cooldown > 0f) z.cooldown -= dt;
            z.retarget -= dt;
            boolean valid = false;
            if (z.targetB != null) valid = z.targetB.alive;
            else if (z.targetH != null) valid = z.targetH.alive;
            if (!valid || z.retarget <= 0f) {
                acquireTarget(z);
                z.retarget = 0.55f + rng.nextFloat() * 0.45f;
            }
            z.vx = 0f; z.vy = 0f;
            if (z.targetB != null && z.targetB.alive) {
                Building b = z.targetB;
                float tx = b.x, ty = b.attackY();
                float tr = B_RADIUS[b.type];
                moveOrAttackBuilding(z, tx, ty, tr, dt);
            } else if (z.targetH != null && z.targetH.alive) {
                Human h = z.targetH;
                moveOrAttackHuman(z, h, dt);
            } else {
                // 没有目标：往地图中间游荡，等新建筑出现
                float tx = 300f, ty = worldH * 0.5f;
                float dx = tx - z.x, dy = ty - z.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d > 30f) {
                    z.x += dx / d * z.speed * 0.5f * dt;
                    z.y += dy / d * z.speed * 0.5f * dt;
                    z.facing = dx < 0 ? -1f : 1f;
                }
            }
            z.y = clamp(z.y, 12f, worldH - 10f);
            z.x = clamp(z.x, landMinX(z.y), landMaxX(z.y));
        }
    }

    private void moveOrAttackBuilding(Zombie z, float tx, float ty, float targetRadius, float dt) {
        float dx = tx - z.x, dy = ty - z.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 0.001f) z.facing = dx < 0 ? -1f : 1f;
        if (z.type == Z_SPITTER) {
            float r = z.attackRange + targetRadius * 0.4f;
            if (d > r) {
                float step = z.speed * dt;
                z.x += dx / d * step; z.y += dy / d * step;
                z.vx = dx / d; z.vy = dy / d;
            } else if (z.cooldown <= 0f) {
                z.cooldown = z.attackInterval;
                z.attackAnim = 0.25f;
                fireAcid(z, null);
            }
            return;
        }
        float reach = 13f + targetRadius;
        if (d > reach) {
            float step = z.speed * dt;
            z.x += dx / d * step; z.y += dy / d * step;
            z.vx = dx / d; z.vy = dy / d;
        } else if (z.cooldown <= 0f) {
            z.cooldown = z.attackInterval;
            z.attackAnim = 0.2f;
            if (z.targetB != null) damageBuilding(z.targetB, z.dmg, z);
        }
    }

    private void moveOrAttackHuman(Zombie z, Human h, float dt) {
        float dx = h.x - z.x, dy = h.y - z.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 0.001f) z.facing = dx < 0 ? -1f : 1f;
        if (z.type == Z_SPITTER) {
            float r = z.attackRange + h.radius;
            if (d > r) {
                float step = z.speed * dt;
                z.x += dx / d * step; z.y += dy / d * step;
                z.vx = dx / d; z.vy = dy / d;
            } else if (z.cooldown <= 0f) {
                z.cooldown = z.attackInterval;
                z.attackAnim = 0.25f;
                fireAcid(z, h);
            }
            return;
        }
        float reach = 12f + h.radius;
        if (d > reach) {
            float step = z.speed * dt;
            z.x += dx / d * step; z.y += dy / d * step;
            z.vx = dx / d; z.vy = dy / d;
        } else if (z.cooldown <= 0f) {
            z.cooldown = z.attackInterval;
            z.attackAnim = 0.2f;
            damageHuman(h, z.dmg);
        }
    }

    private void fireAcid(Zombie z, Human targetH) {
        Projectile p = new Projectile();
        p.kind = PROJ_ACID;
        p.x = z.x; p.y = z.y - 14f;
        p.speed = 210f;
        p.dmg = z.dmg;
        if (targetH != null) {
            p.targetH = targetH; p.tx = targetH.x; p.ty = targetH.y - 8f;
        } else if (z.targetB != null) {
            p.tx = z.targetB.x; p.ty = z.targetB.attackY();
        } else {
            p.tx = z.x; p.ty = z.y - 20f;
        }
        projectiles.add(p);
    }

    private void acquireTarget(Zombie z) {
        float best = Float.MAX_VALUE;
        Building bestB = null;
        Human bestH = null;
        boolean brute = z.type == Z_BRUTE;
        boolean spitter = z.type == Z_SPITTER;
        for (int i = 0; i < buildings.size(); i++) {
            Building b = buildings.get(i);
            if (!b.alive) continue;
            float dx = b.x - z.x, dy = b.attackY() - z.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float w = 1f;
            if (brute) w = 0.68f;
            if (b.type == TOWN_HALL) w *= 0.95f;
            float v = d * w;
            if (v < best) { best = v; bestB = b; bestH = null; }
        }
        for (int i = 0; i < humans.size(); i++) {
            Human h = humans.get(i);
            if (!h.alive) continue;
            float dx = h.x - z.x, dy = h.y - z.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float w = 1f;
            if (spitter) w = 0.9f;
            if (h.type == H_SOLDIER) w *= 0.95f;
            if (brute) w *= 1.05f;
            float v = d * w;
            if (v < best) { best = v; bestB = null; bestH = h; }
        }
        z.targetB = bestB;
        z.targetH = bestH;
    }

    private void separateZombies() {
        int n = zombies.size();
        for (int i = 0; i < n; i++) {
            Zombie a = zombies.get(i);
            if (!a.alive) continue;
            for (int j = i + 1; j < n; j++) {
                Zombie b = zombies.get(j);
                if (!b.alive) continue;
                float dx = b.x - a.x, dy = b.y - a.y;
                float min = (a.radius + b.radius) * 0.85f;
                float d2 = dx * dx + dy * dy;
                if (d2 >= min * min) continue;
                float d = (float) Math.sqrt(d2);
                if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f; }
                float push = (min - d) * 0.5f;
                dx /= d; dy /= d;
                a.x -= dx * push; a.y -= dy * push;
                b.x += dx * push; b.y += dy * push;
            }
        }
        // 分离推挤后再夹一次边界，避免被挤进河里或挤出地图
        for (int i = 0; i < n; i++) {
            Zombie z = zombies.get(i);
            if (!z.alive) continue;
            z.y = clamp(z.y, 12f, worldH - 10f);
            z.x = clamp(z.x, landMinX(z.y), landMaxX(z.y));
        }
    }

    // ================== 伤害与死亡 ==================
    public void damageBuilding(Building b, float dmg, Zombie source) {
        if (!b.alive) return;
        b.hp -= dmg;
        b.hitFlash = 0.14f;
        if (b.hp <= 0f) {
            b.hp = 0f;
            destroyBuilding(b);
        }
    }

    private void destroyBuilding(Building b) {
        if (!b.alive) return;
        b.alive = false;
        buildingsLostTotal++;
        Decal d = new Decal();
        d.kind = DECAL_RUIN;
        d.ruinType = b.type;
        d.x = b.x; d.y = b.y;
        d.maxLife = b.type == TOWN_HALL ? -1f : 16f;
        d.life = d.maxLife;
        addDecal(d);
        addDust(b.x, b.y - B_SPRITE_H[b.type] * 0.35f, 8);
        for (int i = 0; i < 6; i++) addParticle(PART_EMBER, b.x + rng.nextFloat() * 40f - 20f,
                b.y - B_SPRITE_H[b.type] * 0.4f + rng.nextFloat() * 20f, rng.nextFloat() * 22f - 11f,
                -12f - rng.nextFloat() * 18f);
        if (b.type == TOWN_HALL) {
            townHallDestroyed = true;
            say("市政厅陷落！别灰心，攒 " + (int) TOWN_HALL_REBUILD_COST + " 金币可以重建");
            messageTime = 3.2f;
        } else {
            say(B_NAMES[b.type] + "被摧毁了！");
        }
    }

    public void damageZombie(Zombie z, float dmg) {
        if (!z.alive) return;
        z.hp -= dmg;
        z.hitFlash = 0.12f;
        if (z.hp <= 0f) killZombie(z);
    }

    private void killZombie(Zombie z) {
        if (!z.alive) return;
        z.alive = false;
        z.hp = 0f;
        kills++;
        int reward = 2;
        gold += reward;
        FloatText ft = new FloatText();
        ft.x = z.x; ft.y = z.y - 18f; ft.life = 0.9f; ft.text = "+" + reward; ft.style = 0;
        texts.add(ft);
        Decal corpse = new Decal();
        corpse.kind = DECAL_CORPSE_ZOMBIE;
        corpse.x = z.x; corpse.y = z.y; corpse.life = 9f; corpse.maxLife = 9f;
        corpse.rotation = rng.nextFloat() * 0.6f - 0.3f;
        addDecal(corpse);
        Decal blood = new Decal();
        blood.kind = DECAL_BLOOD_GREEN;
        blood.x = z.x + rng.nextFloat() * 8f - 4f; blood.y = z.y + rng.nextFloat() * 4f;
        blood.life = 24f; blood.maxLife = 24f;
        blood.rotation = rng.nextFloat() * 6.28f;
        addDecal(blood);
        for (int i = 0; i < 3; i++) addParticle(PART_ICHOR, z.x + rng.nextFloat() * 10f - 5f,
                z.y - 12f + rng.nextFloat() * 8f, rng.nextFloat() * 30f - 15f, -10f - rng.nextFloat() * 20f);
    }

    public void damageHuman(Human h, float dmg) {
        if (!h.alive) return;
        h.hp -= dmg;
        h.hitFlash = 0.12f;
        if (h.hp <= 0f) killHuman(h);
    }

    private void killHuman(Human h) {
        if (!h.alive) return;
        h.alive = false;
        h.hp = 0f;
        Decal corpse = new Decal();
        corpse.kind = DECAL_CORPSE_HUMAN;
        corpse.x = h.x; corpse.y = h.y; corpse.life = 10f; corpse.maxLife = 10f;
        corpse.rotation = rng.nextFloat() * 0.5f - 0.25f;
        addDecal(corpse);
        Decal blood = new Decal();
        blood.kind = DECAL_BLOOD_RED;
        blood.x = h.x + rng.nextFloat() * 6f - 3f; blood.y = h.y;
        blood.life = 24f; blood.maxLife = 24f;
        blood.rotation = rng.nextFloat() * 6.28f;
        addDecal(blood);
        if (h.type == H_VILLAGER && rng.nextFloat() < 0.35f) {
            PendingInfect pi = new PendingInfect();
            pi.x = h.x; pi.y = h.y; pi.delay = 1.6f;
            pendingInfects.add(pi);
        } else if (h.type == H_SOLDIER) {
            say("一名士兵倒下了");
        }
    }

    private void updateInfections(float dt) {
        for (int i = pendingInfects.size() - 1; i >= 0; i--) {
            PendingInfect pi = pendingInfects.get(i);
            pi.delay -= dt;
            if (pi.delay <= 0f) {
                if (aliveZombies() < MAX_ZOMBIES) {
                    spawnZombie(Z_WALKER, pi.x, pi.y, Math.max(1, wave));
                    addParticle(PART_SPARK, pi.x, pi.y - 10f, 0f, -10f);
                }
                pendingInfects.remove(i);
            }
        }
    }

    // ================== 投射物 ==================
    private void updateProjectiles(float dt) {
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            Projectile p = projectiles.get(i);
            if (p.done) { projectiles.remove(i); continue; }
            if (p.kind == PROJ_ARROW) {
                if (p.targetZ != null && p.targetZ.alive) {
                    p.tx = p.targetZ.x; p.ty = p.targetZ.y - 8f;
                } else if (p.targetZ != null) {
                    projectiles.remove(i);
                    continue;
                }
            } else {
                if (p.targetH != null && p.targetH.alive) {
                    p.tx = p.targetH.x; p.ty = p.targetH.y - 8f;
                } else if (p.targetH != null) {
                    projectiles.remove(i);
                    continue;
                }
            }
            float dx = p.tx - p.x, dy = p.ty - p.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            p.angle = (float) Math.atan2(dy, dx);
            float step = p.speed * dt;
            if (d <= step + 5f) {
                if (p.kind == PROJ_ARROW) {
                    if (p.targetZ != null && p.targetZ.alive) damageZombie(p.targetZ, p.dmg);
                } else {
                    if (p.targetH != null && p.targetH.alive) {
                        damageHuman(p.targetH, p.dmg);
                        addParticle(PART_ICHOR, p.tx, p.ty, rng.nextFloat() * 16f - 8f, -12f);
                    } else if (p.targetH == null) {
                        // 酸液命中建筑：找最近的建筑
                        Building tb = nearestBuilding(p.tx, p.ty, 70f);
                        if (tb != null) {
                            // 酸液对建筑的溅射伤害
                            damageBuilding(tb, p.dmg * 0.9f, null);
                        }
                        addParticle(PART_ICHOR, p.tx, p.ty, 0f, -8f);
                    }
                }
                projectiles.remove(i);
            } else if (d > 0.001f) {
                p.x += dx / d * step;
                p.y += dy / d * step;
            }
        }
    }

    private Building nearestBuilding(float x, float y, float range) {
        float best = range * range;
        Building bestB = null;
        for (Building b : buildings) {
            if (!b.alive) continue;
            float dx = b.x - x, dy = b.attackY() - y;
            float d2 = dx * dx + dy * dy;
            if (d2 <= best) { best = d2; bestB = b; }
        }
        return bestB;
    }

    // ================== 清理与特效 ==================
    private void removeDead() {
        for (int i = zombies.size() - 1; i >= 0; i--) if (!zombies.get(i).alive) zombies.remove(i);
        for (int i = humans.size() - 1; i >= 0; i--) if (!humans.get(i).alive) humans.remove(i);
        for (int i = buildings.size() - 1; i >= 0; i--) if (!buildings.get(i).alive) buildings.remove(i);
    }

    private void updateEffects(float dt) {
        for (int i = decals.size() - 1; i >= 0; i--) {
            Decal d = decals.get(i);
            if (d.life < 0f) continue; // 永久
            d.life -= dt;
            if (d.life <= 0f) decals.remove(i);
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= dt;
            if (p.life <= 0f) { particles.remove(i); continue; }
            p.x += p.vx * dt; p.y += p.vy * dt;
            if (p.kind == PART_DUST) p.vx *= 0.98f;
            if (p.kind == PART_ICHOR) p.vy += 60f * dt;
            if (p.kind == PART_EMBER) p.vy -= 12f * dt;
        }
        for (int i = texts.size() - 1; i >= 0; i--) {
            FloatText t = texts.get(i);
            t.life -= dt;
            if (t.life <= 0f) { texts.remove(i); continue; }
            t.y -= 20f * dt;
        }
    }

    private void addDecal(Decal d) {
        decals.add(d);
        if (decals.size() > MAX_DECALS) {
            // 优先删掉最老的、临时的贴花（保留永久废墟）
            for (int i = 0; i < decals.size(); i++) {
                if (decals.get(i).life >= 0f) { decals.remove(i); break; }
            }
            if (decals.size() > MAX_DECALS) decals.remove(0);
        }
    }

    private void addDust(float x, float y, int count) {
        for (int i = 0; i < count; i++) {
            addParticle(PART_DUST, x + rng.nextFloat() * 24f - 12f, y + rng.nextFloat() * 12f - 6f,
                    rng.nextFloat() * 18f - 9f, -6f - rng.nextFloat() * 12f);
        }
    }

    private void addParticle(int kind, float x, float y, float vx, float vy) {
        if (particles.size() >= MAX_PARTICLES) return;
        Particle p = new Particle();
        p.kind = kind; p.x = x; p.y = y; p.vx = vx; p.vy = vy;
        p.maxLife = kind == PART_DUST ? 0.6f : 0.45f;
        p.life = p.maxLife;
        p.size = kind == PART_DUST ? 1.2f : 1f;
        particles.add(p);
    }

    // ================== 小工具 ==================
    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
