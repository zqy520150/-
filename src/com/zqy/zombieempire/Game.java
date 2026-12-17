package com.zqy.zombieempire;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Random;
import java.io.Serializable;

/**
 * 《僵尸与帝国》v0.2 引擎：多大陆大世界、海洋/河流地形、人类与僵尸、动物、食物、畜牧、远征殖民。
 * 纯 Java，不依赖 Android。
 */
public class Game implements Serializable {
    private static final long serialVersionUID = 1L;

    // ================== 建筑 ==================
    public static final int TOWN_HALL = 0, TOWER = 1, BARRACKS = 2, HOUSE = 3, FARM = 4,
            LUMBER_CAMP = 5, QUARRY = 6, BARRICADE = 7, BRAZIER = 8,
            RANCH = 9, HUNTER_LODGE = 10, DOCK = 11, ACADEMY = 12;
    public static final int BUILDING_TYPES = 13;
    /** 金币建造已取消：四种基础建筑的价格改为木材（materials） */
    public static final int[] B_COST = {80, 25, 35, 15, 18, 0, 0, 0, 0, 0, 0, 0, 0};
    public static final int[] B_MAT_COST = {0, 0, 0, 0, 0, 20, 25, 10, 15, 25, 20, 25, 40};
    public static final int[] B_CAP = {1, 10, 4, 8, 6, 4, 4, 8, 6, 4, 4, 4, 2};
    public static final float[] B_RADIUS = {44f, 22f, 32f, 24f, 34f, 28f, 28f, 16f, 16f, 30f, 26f, 26f, 30f};
    public static final float[] B_SPRITE_H = {96f, 84f, 72f, 58f, 56f, 50f, 54f, 34f, 42f, 54f, 48f, 44f, 58f};
    public static final float[] B_SPRITE_W = {96f, 56f, 76f, 60f, 84f, 60f, 64f, 44f, 40f, 68f, 56f, 52f, 58f};
    public static final float[] B_HP = {700f, 170f, 240f, 110f, 95f, 160f, 190f, 150f, 130f, 170f, 150f, 200f, 120f};
    public static final String[] B_NAMES = {"市政厅", "箭塔", "兵营", "民居", "农田",
            "伐木场", "采石场", "拒马", "火盆", "牧场", "猎人小屋", "码头", "学宫"};
    /** 建造模式六边形轮盘里的全部建筑（基础建筑也走轮盘） */
    public static final int[] SPECIAL_TYPES = {HOUSE, FARM, TOWER, BARRACKS, RANCH,
            HUNTER_LODGE, LUMBER_CAMP, DOCK, BARRICADE, BRAZIER, ACADEMY};
    /** 创造模式六边形边长（世界单位，尖顶朝上） */
    public static final float HEX_R = 27f;
    public static final float TREE_GROW_TIME = 60f;
    public static final float SEED_LIFE = 45f;
    public static final int MAX_SEEDS = 18;
    public static final float START_MATERIALS = 0f;
    public static final float START_FOOD = 30f;
    public static final float ROAD_CELL = 24f;
    public static final float ROAD_SPEED = 1.4f;
    public static final int MAX_ROAD_CELLS = 280;

    // ================== 时代 ==================
    public static final String[] ERA_NAMES = {"旧石器时代", "新石器时代", "青铜时代", "铁器时代"};
    public static final String[] ERA_TOOLS = {"打制石器", "磨制石器", "青铜器", "铁器"};
    public static final float[] ERA_TOOL_MUL = {1.0f, 1.15f, 1.32f, 1.52f};
    public static final int[] ERA_POP_REQ = {0, 12, 18, 24};
    public static final int[] ERA_HOUSE_REQ = {0, 4, 7, 10};
    /** 进入下个时代还必须领悟的科技（文明阶段由科技树带领） */
    public static final int[] ERA_TECH_REQ = {-1, 3, 6, 8}; // TECH_GRIND_STONE / TECH_BRONZE / TECH_IRON
    // ================== 人类文明科技树 ==================
    public static final int TECH_STONE_BLADE = 0, TECH_FIRE = 1, TECH_WOOD_SPEAR = 2,
            TECH_GRIND_STONE = 3, TECH_FARMING = 4, TECH_KNOT = 5,
            TECH_BRONZE = 6, TECH_WRITING = 7, TECH_IRON = 8;
    public static final int TECH_COUNT = 9;
    public static final String[] TECH_NAMES = {
            "尖锐石块", "火种", "木柄长矛", "磨制石器", "农耕", "结绳记事",
            "青铜冶炼", "文字", "铁器冶炼"};
    /** 所属时代（旧石器0/新石器1/青铜2/铁器3） */
    public static final int[] TECH_ERA = {0, 0, 0, 0, 1, 1, 1, 2, 2};
    public static final int[] TECH_PREREQ = {-1, 0, 1, 2, 3, 4, 5, 6, 7};
    /** >0 = 靠时间慢慢领悟（秒）；0 = 需要学宫里的科研人员积累研究点 */
    public static final float[] TECH_AUTO_TIME = {0f, 55f, 75f, 95f, 90f, 100f, 0f, 0f, 0f};
    public static final float[] TECH_RESEARCH_COST = {0f, 0f, 0f, 0f, 0f, 0f, 24f, 18f, 36f};
    public static final String[] TECH_DESC = {
            "敲击石块做出锋利石片：旧石器时代的唯一武器",
            "学会保留火种与熟食，部落开始更快发展",
            "把尖锐石块绑上木柄做成木柄尖石矛",
            "磨制石器：可以做出真正的石制长矛",
            "农耕：农田与牧场每次收获 +1 食物",
            "结绳记事：可以建造学宫/祭坛，产生有学问的人",
            "青铜冶炼：需要研究者积累研究点，解锁青铜剑甲",
            "文字：研究效率 +25%",
            "铁器冶炼：需要研究者积累研究点，解锁铁剑铁甲"};
    /** 各时代“研究建筑”的叫法 */
    public static final String[] ERA_ACADEMY_NAMES = {"长老棚", "祭坛", "学宫", "书院"};
    /** 各时代“科研人员”的叫法（不能只叫科研人员） */
    public static final String[] ERA_RESEARCHER_NAMES = {"长老", "巫祝", "史官", "学者"};
    public static final String[] ERA_STUDY_TOOLS = {"刻痕石片", "结绳", "竹简刻刀", "笔墨纸砚"};
    public static final String[] ERA_SOLDIER_ARMOR = {"兽皮衣", "麻布衣", "青铜甲", "铁甲"};
    public static final float SCHOLAR_RESEARCH_PER_SEC = 0.25f;

    // ================== 僵尸 ==================
    public static final int Z_WALKER = 0, Z_RUNNER = 1, Z_BRUTE = 2, Z_SPITTER = 3;
    public static final float[] Z_HP = {38f, 24f, 150f, 34f};
    public static final float[] Z_DMG = {5f, 4f, 15f, 7f};
    public static final float[] Z_SPEED = {21f, 42f, 15f, 20f};
    public static final float[] Z_INTERVAL = {0.9f, 0.55f, 1.4f, 1.6f};
    public static final float[] Z_RANGE = {0f, 0f, 0f, 112f};
    public static final float[] Z_RADIUS = {11f, 10f, 16f, 11f};
    public static final float[] Z_SPRITE_H = {34f, 33f, 52f, 34f};
    public static final int MAX_ZOMBIES = 64;
    /** 僵尸只守在自己的聚落附近：索敌/追击半径，超过就回巢（不再全图追杀） */
    public static final float ZOMBIE_SIGHT = 230f;
    public static final float ZOMBIE_LEASH = 320f;
    public static final float RAID_FIRST_DELAY = 180f, RAID_INTERVAL = 300f, RAID_WARN_TIME = 12f;

    // ================== 人类 ==================
    public static final int H_VILLAGER = 0, H_SOLDIER = 1, H_HUNTER = 2, H_SCHOLAR = 3;
    public static final float[] H_SPRITE_H = {32f, 34f, 34f, 32f};
    public static final String[] H_NAMES = {"村民", "士兵", "猎人", "学者"};
    public static final String[] Z_NAMES = {"行尸", "疾行者", "巨尸", "喷吐者"};
    public static final String[] Z_WEAPONS = {
            "爪牙撕咬（近战）", "利爪扑击（近战）", "巨拳砸击（近战）", "腐蚀酸液（射程 112）"};
    /** 士兵只守在自己的哨位（兵营/市政厅或玩家点的集结点）附近，不跨地图冲锋 */
    public static final float SOLDIER_SIGHT = 250f;
    public static final float SOLDIER_LEASH = 190f;

    // ================== 动物 ==================
    public static final int A_DEER = 0, A_BOAR = 1, A_RABBIT = 2, A_COW = 3, A_SHEEP = 4, A_CHICKEN = 5;
    public static final int ANIMAL_TYPES = 6;
    public static final boolean[] A_WILD = {true, true, true, false, false, false};
    public static final float[] A_HP = {40f, 60f, 16f, 80f, 55f, 18f};
    public static final float[] A_SPEED = {42f, 30f, 46f, 16f, 18f, 14f};
    public static final float[] A_RADIUS = {13f, 13f, 8f, 14f, 12f, 7f};
    public static final float[] A_SPRITE_H = {34f, 30f, 18f, 32f, 28f, 16f};
    public static final float[] A_FOOD_YIELD = {10f, 12f, 4f, 0f, 0f, 0f}; // 狩猎所得
    public static final float[] A_PRODUCE = {0f, 0f, 0f, 0.30f, 0.22f, 0.12f}; // 畜牧每秒产食物
    public static final String[] A_NAMES = {"鹿", "野猪", "野兔", "牛", "羊", "鸡"};
    public static final String[] A_SPRITES = {"animal_deer", "animal_boar", "animal_rabbit",
            "animal_cow", "animal_sheep", "animal_chicken"};

    // ================== 装饰 / 贴花 / 投射物 ==================
    public static final int D_TREE_BIG = 0, D_TREE_SMALL = 1, D_BUSH = 2, D_ROCK = 3, D_STUMP = 4, D_BONES = 5;
    public static final float[] D_RADIUS = {24f, 17f, 13f, 14f, 12f, 10f};
    public static final float[] D_SPRITE_H = {64f, 44f, 26f, 22f, 22f, 18f};
    public static final int DECAL_BLOOD_RED = 0, DECAL_BLOOD_GREEN = 1,
            DECAL_CORPSE_HUMAN = 2, DECAL_CORPSE_ZOMBIE = 3, DECAL_RUIN = 4;
    public static final int PROJ_ARROW = 0, PROJ_ACID = 1;
    public static final int PART_DUST = 0, PART_SPARK = 1, PART_ICHOR = 2, PART_EMBER = 3;

    public static final float TOWN_HALL_REBUILD_COST = 80f;
    public static final float EXPEDITION_MATERIALS = 50f, EXPEDITION_FOOD = 30f;

    // ================== 实体 ==================
    public static class Building implements Serializable {
        public int type;
        public float x, y;
        public float hp, maxHp;
        public float hitFlash, attackAnim, actionTimer;
        public boolean alive = true;
        public float animT;
        public int continent;
        public float avoidUntil;   // 暂时不可达/走不到，村民会忽略到该时刻
        public float attackY() { return y - B_RADIUS[type] * 0.35f; }
        public float centerY() { return y - B_SPRITE_H[type] * 0.5f; }
    }

    /** 可砍伐的树（grow 到 TREE_GROW_TIME 成材；树苗靠村民捡种子种下） */
    public static class Tree implements Serializable {
        public float x, y;
        public float grow;       // 生长进度（秒），成材为 TREE_GROW_TIME
        public boolean big, alive = true;
        public int chops;
        public float shake;
        public boolean falling;
        public float fallT;
        public float hurtFlash;
        public float avoidUntil;   // 暂时走不到，村民先换棵树
    }

    /** 掉在地上的种子，村民会捡走并种成树苗 */
    public static class Seed implements Serializable {
        public float x, y;
        public boolean alive = true;
        public float avoidUntil;
        public float life = SEED_LIFE;
    }

    public static class Zombie implements Serializable {
        public int type, variant, continent, level = 1;
        public float x, y, hp, maxHp;
        public int nest = -1, slot;
        public float homeX, homeY;
        public float speed, dmg, attackRange, attackInterval, cooldown;
        public float radius, retarget, hitFlash, attackAnim, facing = 1f, animPhase;
        public float vx, vy;
        public float wanderTimer, wanderX, wanderY;
        /** 尸潮/夜袭：会离开聚落扑向殖民地；受伤或时间到了会撤回聚落 */
        public boolean raiding;
        public float raidTime;
        /** Lv3-4 发现敌人回巢报信 */
        public boolean reporting;
        public float reportTimer;
        /** Lv5-6 重伤撤退 */
        public boolean retreating;
        public Building targetB;
        public Human targetH;
        public NestPart targetN;
        public boolean alive = true;
    }

    /** 僵尸聚落建筑：墓地出怪、骨塔守卫、骨图腾升级聚落（可被侦察/攻打/清理） */
    public static class NestPart implements Serializable {
        public int portal, kind;
        public float x, y, hp, maxHp, hitFlash;
        public boolean alive = true;
    }

    public static class Human implements Serializable {
        public int type, variant, continent;
        public float x, y, hp, maxHp;
        public float speed, dmg, attackRange, attackInterval, cooldown;
        public float radius, facing = 1f, animT, retarget;
        public Zombie target;
        public NestPart targetNest;
        public Animal targetAnimal;
        public Building home;
        public float homeX, homeY;
        public float wanderTimer, wanderX, wanderY;
        public float hitFlash, attackAnim;
        public boolean alive = true;
        // 村民劳作状态：0 找活,1 走向树,2 砍树,3 走向种子,4 走向种植点,5 走向食物点,6 收获
        public Tree targetTree;
        public Seed targetSeed;
        public Berry targetBerry;
        public Building workB;
        public int jobState = 0;
        public float workTimer;
        public float plantX, plantY;
        // 防卡死：走向目标时一段时间内没位移就放弃该目标
        public float stuckTime, stuckX, stuckY;
        // 士兵巡逻
        public float patrolTimer, patrolX, patrolY;
        // 遇袭报警：村民跑去向守卫/兵营报信
        public boolean reporting, reported;
        public float alertTimer, guardX, guardY, guardTimer;
        public float dangerX, dangerY;
        // 报警逃命寻路（BFS 路径点）
        public ArrayList<float[]> path;
        public int pathIdx;
        public float pathTimer, pathGoalX, pathGoalY;
    }

    /** 野果丛：村民采浆果获取食物，过一会儿会重新结果 */
    public static class Berry implements Serializable {
        public float x, y;
        public float regen = 0f;
        public boolean alive = true;
        public float avoidUntil;
    }

    public static class Animal implements Serializable {
        public int type, variant, continent;
        public boolean fleeing;
        public float faceHold;
        public float x, y, hp, maxHp;
        public float speed, radius, facing = 1f, animT, hitFlash, vx, vy;
        public float wanderTimer, wanderX, wanderY;
        public boolean wild, alive = true;
        public Building home;
        public float homeX, homeY;
    }

    public static class Projectile implements Serializable {
        public int kind;
        public float x, y, speed, dmg, angle, tx, ty;
        public Zombie targetZ;
        public Human targetH;
        public NestPart targetN;
        public boolean done;
    }

    public static class Decor implements Serializable {
        public int type;
        public float x, y, radius;
    }

    public static class Decal implements Serializable {
        public int kind, ruinType;
        public float x, y, life, maxLife, rotation, scale = 1f;
    }

    public static class Particle implements Serializable {
        public int kind;
        public float x, y, vx, vy, life, maxLife, size;
    }

    public static class FloatText implements Serializable {
        public float x, y, life;
        public String text;
        public int style; // 0 金币，1 提示，2 食物
    }

    public static class Ship implements Serializable {
        public float x, y, tx, ty, speed;
        public float angle;
        public int targetContinent;
        public boolean alive = true;
    }

    public static class Colony implements Serializable {
        public int continent;
        public float x, y;
        public boolean founded;
        public Building townHall;
    }

    private static class PendingInfect implements Serializable { float x, y, delay; }

    // ================== 状态 ==================
    public final World world;
    public final float worldW, worldH;
    public final Random rng;
    public float materials, food;
    public float gameTime;
    public int era;
    public int kills, zombiesSpawnedTotal, buildingsLostTotal;
    // 科技树
    public final boolean[] techUnlocked = new boolean[TECH_COUNT];
    public final float[] techProgress = new float[TECH_COUNT];
    public float researchPoints;
    // 时间与天气：现实 24 分钟 = 游戏 24 小时
    public static final float DAY_LENGTH = 24f * 60f;
    public static final float START_HOUR = 8f;
    public static final int PHASE_DAWN = 0, PHASE_DAY = 1, PHASE_DUSK = 2, PHASE_NIGHT = 3;
    public static final String[] PHASE_NAMES = {"凌晨", "白天", "黄昏", "黑夜"};
    public static final int WEATHER_NONE = 0, WEATHER_RAIN = 1, WEATHER_FOG = 2,
            WEATHER_WIND = 3, WEATHER_STORM = 4;
    public static final String[] WEATHER_NAMES = {"晴朗", "小雨", "薄雾", "微风", "雷暴"};
    public static final float WEATHER_ORDINARY_CHANCE = 0.18f, WEATHER_DANGER_CHANCE = 0.04f;
    public int weatherKind = WEATHER_NONE;
    public float weatherTime;
    public int weatherDay = -1;
    public int weatherOrdinaryCount, weatherDangerCount;
    // 每个时代不同的危机
    public static final int CRISIS_NONE = 0, CRISIS_COLD = 1, CRISIS_FLOOD = 2,
            CRISIS_DROUGHT = 3, CRISIS_HORDE = 4;
    public static final String[] CRISIS_NAMES = {"平静", "寒潮", "洪水", "旱灾", "尸潮"};
    public static final float CRISIS_FIRST_DELAY = 90f, CRISIS_INTERVAL = 210f, CRISIS_DURATION = 40f;
    public int crisisKind = CRISIS_NONE;
    public float crisisTime, crisisCooldown = CRISIS_FIRST_DELAY;
    public float crisisDamageTimer;
    public int crisisStartLost;
    public int crisisCount, crisisSurvived;
    // 定时尸潮夜袭（聚落集结、提前预警）
    public float raidCooldown = RAID_FIRST_DELAY;
    public boolean raidWarned;
    public int raidCount;
    public boolean townHallDestroyed;
    public float townHallX, townHallY;
    public String message = "";
    public float messageTime;
    public float foodWarnTimer = 0f;
    public float alarmTime = 0f, alarmX = 0f, alarmY = 0f;
    public int alarmContinent = -1;

    public final ArrayList<Building> buildings = new ArrayList<Building>();
    public final ArrayList<Zombie> zombies = new ArrayList<Zombie>();
    public final ArrayList<Human> humans = new ArrayList<Human>();
    public final ArrayList<Animal> animals = new ArrayList<Animal>();
    public final ArrayList<Decor> decor = new ArrayList<Decor>();
    public final ArrayList<Tree> trees = new ArrayList<Tree>();
    public final ArrayList<Seed> seeds = new ArrayList<Seed>();
    public final ArrayList<Berry> berries = new ArrayList<Berry>();
    public final int[] nestLevel = new int[World.CONTINENTS * 2];
    public final float[] nestSpawnTimer = new float[World.CONTINENTS * 2];
    /** 开局先免费放一座主建筑（市政厅），放好之前不刷僵尸、不耗食物 */
    public boolean awaitingMain = true;
    public final ArrayList<Projectile> projectiles = new ArrayList<Projectile>();
    public final ArrayList<Decal> decals = new ArrayList<Decal>();
    public final ArrayList<Particle> particles = new ArrayList<Particle>();
    public final ArrayList<FloatText> texts = new ArrayList<FloatText>();
    public final ArrayList<Ship> ships = new ArrayList<Ship>();
    public final ArrayList<Colony> colonies = new ArrayList<Colony>();

    public final float[] portalX = new float[World.CONTINENTS * 2];
    public final float[] portalY = new float[World.CONTINENTS * 2];
    public final int[] portalContinent = new int[World.CONTINENTS * 2];
    public final float[] nestAlert = new float[World.CONTINENTS * 2];
    public final ArrayList<NestPart> nestParts = new ArrayList<NestPart>();
    public int portalCount = 0;
    public final boolean[] continentActive = new boolean[World.CONTINENTS];

    public final String[] continentNames = buildContinentNames();

    private static String[] buildContinentNames() {
        String[] base = {"故土大陆", "东境大陆", "北境大陆", "南屿大陆", "西荒大陆", "中州大陆"};
        String[] out = new String[World.CONTINENTS];
        for (int i = 0; i < out.length; i++) out[i] = i < base.length ? base[i] : ("第 " + (i + 1) + " 大陆");
        return out;
    }

    // 土路网格（与地形格同尺寸，road 标记）
    public int roadCols, roadRows;
    public byte[] road;
    public int roadCount;
    public float roadTimer;
    public final ArrayList<int[]> roadEvents = new ArrayList<int[]>();

    // 镜头聚焦（远征成功时让画面移过去）
    public float focusX, focusY;
    public boolean focusPending = false;

    private final ArrayList<PendingInfect> pendingInfects = new ArrayList<PendingInfect>();
    private static final int MAX_DECALS = 90;
    private static final int MAX_PARTICLES = 200;

    public Game(World world, long seed) {
        this.world = world;
        this.worldW = world.width;
        this.worldH = world.height;
        this.rng = new Random(seed);
        world.shapeMountainsIfNeeded();
        reset();
    }

    // ================== 查询 ==================
    public static boolean isHouseType(int type) {
        return type == HOUSE || type == LUMBER_CAMP || type == QUARRY || type == RANCH || type == HUNTER_LODGE;
    }

    public float toolMul() { return ERA_TOOL_MUL[era]; }

    public int countBuildings(int type) {
        int n = 0;
        for (Building b : buildings) if (b.alive && b.type == type) n++;
        return n;
    }

    public int aliveZombies() { int n = 0; for (Zombie z : zombies) if (z.alive) n++; return n; }
    public int countHumans(int type) { int n = 0; for (Human h : humans) if (h.alive && h.type == type) n++; return n; }
    public int population() {
        return countHumans(H_VILLAGER) + countHumans(H_SOLDIER) + countHumans(H_HUNTER) + countHumans(H_SCHOLAR);
    }

    public int houseCount() {
        int n = 0;
        for (Building b : buildings) if (b.alive && isHouseType(b.type)) n++;
        return n;
    }

    public float zoneRadius() {
        return Math.min(200f, 95f + houseCount() * 12f + population() * 2.5f);
    }

    public boolean inBuildZone(float x, float y) {
        float r2 = zoneRadius() * zoneRadius();
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (b.type == TOWN_HALL || isHouseType(b.type)) {
                float dx = x - b.x, dy = y - b.y;
                if (dx * dx + dy * dy <= r2) return true;
            }
        }
        return false;
    }

    /** 口粮：每人基础 0.06，士兵/猎人/学者还要多消耗（维护费），人口越多消耗越大 */
    public float foodConsumptionPerSec() {
        float base = population() * 0.06f
                + (countHumans(H_SOLDIER) + countHumans(H_HUNTER) + countHumans(H_SCHOLAR)) * 0.02f;
        return base * crisisFoodMul();
    }

    /** 砍倒一棵成材树能得到的木材（受时代工具与伐木场加成） */
    public int woodPerTree() {
        int extra = Math.min(2, countBuildings(LUMBER_CAMP));
        return Math.max(1, (int) ((4f + 1f * extra) * toolMul() + 0.5f));
    }

    public void say(String s) { message = s; messageTime = 2.6f; }

    /** 聚落警戒（被进攻时回防） */
    public void alertNest(int portal, float seconds) {
        if (portal < 0 || portal >= portalCount) return;
        nestAlert[portal] = Math.max(nestAlert[portal], seconds);
    }

    public boolean raidWarningActive() { return raidWarned || (raidCooldown > 0f && raidCooldown <= RAID_WARN_TIME); }
    public int raidSecondsLeft() { return (int) Math.ceil(Math.max(0f, raidCooldown)); }

    /** 人类/生物身体半径内是否都可站立（避免只按中心点判断而卡进山体/海里） */
    public boolean canStand(float x, float y, float r) {
        if (!world.isWalkable(x, y) || world.isOcean(x, y)) return false;
        if (r <= 0f) return true;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0;
            float px = x + (float) Math.cos(a) * r;
            float py = y + (float) Math.sin(a) * r;
            if (!world.isWalkable(px, py) || world.isOcean(px, py)) return false;
        }
        return true;
    }

    /** 村民发现僵尸：设置警报，让附近士兵前往查看/迎战 */
    public void raiseAlarm(float x, float y, int continent) {
        boolean fresh = alarmTime <= 0f || alarmContinent != continent
                || dist(alarmX, alarmY, x, y) > 140f;
        alarmX = x; alarmY = y; alarmContinent = continent;
        alarmTime = Math.max(alarmTime, 12f);
        if (fresh && !awaitingMain) {
            say("村民发现僵尸，正跑去向士兵报信！");
            messageTime = 2.4f;
        }
    }

    /** 按等级给僵尸不同的视野/活动范围：越高越聪明 */
    public float zombieSight(Zombie z) {
        if (z.raidTime > 0f) return 380f;
        if (z.level >= 5) return 300f;
        if (z.level >= 3) return 250f;
        return 180f;
    }

    public float zombieLeash(Zombie z) {
        if (z.raidTime > 0f) return 1e6f;
        if (z.level >= 5) return 390f;
        if (z.level >= 3) return 340f;
        return 270f;
    }

    public boolean onRoadCell(float x, float y) {
        int c = (int) (x / World.TILE), r = (int) (y / World.TILE);
        if (c < 0 || r < 0 || c >= roadCols || r >= roadRows) return false;
        return road[r * roadCols + c] != 0;
    }

    public float humanSpeedMul(float x, float y) {
        float m = world.landSpeedFactor(x, y);
        if (onRoadCell(x, y)) m *= ROAD_SPEED;
        return m * crisisMoveMul();
    }

    public boolean isWildAnimalAlive() {
        for (Animal a : animals) if (a.alive && a.wild) return true;
        return false;
    }

    // ================== 时间 / 自然现象 ==================
    /** 现实 24 分钟 = 游戏 24 小时（1 游戏小时 = 60 秒现实时间），开局 08:00 */
    public float hourOfDay() {
        float t = (START_HOUR * 3600f + gameTime * 60f) % 86400f;
        if (t < 0f) t += 86400f;
        return t / 3600f;
    }

    public int dayPhase() {
        float h = hourOfDay();
        if (h >= 4f && h < 7f) return PHASE_DAWN;
        if (h >= 7f && h < 17f) return PHASE_DAY;
        if (h >= 17f && h < 20f) return PHASE_DUSK;
        return PHASE_NIGHT;
    }

    public String phaseName() { return PHASE_NAMES[dayPhase()]; }

    public String clockText() {
        float h = hourOfDay();
        int hh = (int) h;
        int mm = (int) ((h - hh) * 60f);
        return String.format("%02d:%02d %s", hh, mm, phaseName());
    }

    /** 自然现象概率：危险现象 4% 低于普通现象 18%（按每个游戏日 roll 一次） */
    public static int decideWeather(float roll) {
        if (roll < 0f) roll = 0f;
        if (roll < WEATHER_DANGER_CHANCE) return WEATHER_STORM;
        if (roll < WEATHER_DANGER_CHANCE + WEATHER_ORDINARY_CHANCE) {
            float r2 = (roll - WEATHER_DANGER_CHANCE) / WEATHER_ORDINARY_CHANCE;
            if (r2 < 0.34f) return WEATHER_RAIN;
            if (r2 < 0.67f) return WEATHER_FOG;
            return WEATHER_WIND;
        }
        return WEATHER_NONE;
    }

    public String weatherName() { return WEATHER_NAMES[weatherKind]; }

    private void updateWeather(float dt) {
        int day = (int) Math.floor((START_HOUR * 60f + gameTime) / DAY_LENGTH);
        if (day != weatherDay) {
            weatherDay = day;
            int kind = decideWeather(rng.nextFloat());
            if (kind != WEATHER_NONE) {
                weatherKind = kind;
                weatherTime = 40f + rng.nextFloat() * 50f;
                if (kind == WEATHER_STORM) weatherDangerCount++;
                else weatherOrdinaryCount++;
                if (!awaitingMain) say("自然现象：" + WEATHER_NAMES[kind] + "（持续一会儿）");
            }
        }
        if (weatherTime > 0f) {
            weatherTime -= dt;
            if (weatherTime <= 0f) { weatherTime = 0f; weatherKind = WEATHER_NONE; }
        }
    }

    // ================== 各时代危机 ==================
    public float crisisFoodMul() {
        if (crisisKind == CRISIS_COLD) return 1.5f;
        if (crisisKind == CRISIS_FLOOD) return 1.12f;
        if (crisisKind == CRISIS_DROUGHT) return 1.22f;
        return 1f;
    }

    public float crisisHarvestMul() {
        if (crisisKind == CRISIS_COLD) return 0.85f;
        if (crisisKind == CRISIS_FLOOD) return 0.5f;
        if (crisisKind == CRISIS_DROUGHT) return 0.72f;
        return 1f;
    }

    public float crisisMoveMul() {
        if (crisisKind == CRISIS_FLOOD) return 0.82f;
        if (crisisKind == CRISIS_COLD) return 0.92f;
        return 1f;
    }

    /** 浆果 regener 倒计时倍率（<1 表示结果更慢） */
    public float crisisBerryRegenMul() {
        if (crisisKind == CRISIS_DROUGHT) return 0.28f;
        if (crisisKind == CRISIS_COLD) return 0.55f;
        return 1f;
    }

    public static int crisisKindForEra(int era) {
        if (era <= 0) return CRISIS_COLD;
        if (era == 1) return CRISIS_FLOOD;
        if (era == 2) return CRISIS_DROUGHT;
        return CRISIS_HORDE;
    }

    public String crisisDesc() {
        switch (crisisKind) {
            case CRISIS_COLD: return "食物消耗 ×1.5、收获减少、浆果结果变慢，注意囤粮";
            case CRISIS_FLOOD: return "暴雨泥泞：农田/牧场减产、道路被冲毁、行动变慢";
            case CRISIS_DROUGHT: return "热浪龟裂：农田/牧场减产、浆果几乎不结果";
            case CRISIS_HORDE: return "尸潮扑向殖民地，让士兵和箭塔迎战！";
            default: return "";
        }
    }

    private void updateCrisis(float dt) {
        if (crisisKind != CRISIS_NONE) {
            crisisTime -= dt;
            crisisDamageTimer -= dt;
            if (crisisDamageTimer <= 0f) {
                crisisDamageTimer = 4f;
                applyCrisisDamage();
            }
            if (crisisTime <= 0f) endCrisis();
            return;
        }
        crisisCooldown -= dt;
        if (crisisCooldown <= 0f) startCrisis();
    }

    private void startCrisis() {
        if (awaitingMain) { crisisCooldown = 20f; return; }
        crisisKind = crisisKindForEra(era);
        crisisTime = CRISIS_DURATION + rng.nextFloat() * 8f;
        crisisDamageTimer = 3f;
        crisisStartLost = buildingsLostTotal;
        crisisCount++;
        if (crisisKind == CRISIS_HORDE) spawnHordeCrisis();
        say("危机降临：" + CRISIS_NAMES[crisisKind] + "！" + crisisDesc());
        messageTime = 4.4f;
    }

    private void endCrisis() {
        if (crisisKind == CRISIS_NONE) return;
        String nm = CRISIS_NAMES[crisisKind];
        crisisKind = CRISIS_NONE;
        crisisTime = 0f;
        boolean held = buildingsLostTotal <= crisisStartLost;
        if (held) {
            crisisSurvived++;
            researchPoints += 1f;
            if (!awaitingMain) say("撑过了" + nm + "，文明从中获得 1 研究点。");
        } else {
            if (!awaitingMain) say(nm + "造成了损失，建筑被毁但可以重建；收拾残局重建家园。");
            messageTime = 3.4f;
        }
        crisisCooldown = CRISIS_INTERVAL + rng.nextFloat() * 60f;
    }

    /** 危机真实效果：会冻伤、毁农田、冲毁道路、让浆果绝收，尸潮则不断增援 */
    private void applyCrisisDamage() {
        if (crisisKind == CRISIS_COLD) {
            // 冻伤：村民/猎人/学者生命缓慢下降但不会直接冻死（最低 1）
            for (Human h : humans) {
                if (!h.alive || h.type == H_SOLDIER) continue;
                if (rng.nextFloat() < 0.35f) {
                    h.hp = Math.max(1f, h.hp - 1.5f);
                    h.hitFlash = 0.1f;
                }
            }
        } else if (crisisKind == CRISIS_FLOOD) {
            damageRandomBuilding(FARM, 6f, RANCH, 4f);
            // 冲毁一段土路（每 4 秒 1 段）
            if (road != null && roadCount > 0) {
                for (int attempt = 0; attempt < 30; attempt++) {
                    int idx = rng.nextInt(road.length);
                    if (road[idx] == 0) continue;
                    road[idx] = 0;
                    roadCount--;
                    roadEvents.add(new int[]{idx % roadCols, idx / roadCols});
                    break;
                }
            }
        } else if (crisisKind == CRISIS_DROUGHT) {
            damageRandomBuilding(FARM, 4f, RANCH, 2f);
            // 浆果几乎停止结果
            for (Berry b : berries) if (b.regen > 0f) b.regen += 2f;
        } else if (crisisKind == CRISIS_HORDE) {
            if (aliveZombies() < MAX_ZOMBIES - 2) spawnHordeReinforcement();
        }
    }

    private void damageRandomBuilding(int typeA, float dmgA, int typeB, float dmgB) {
        ArrayList<Building> pool = new ArrayList<Building>();
        for (Building b : buildings) if (b.alive && (b.type == typeA || b.type == typeB)) pool.add(b);
        if (pool.isEmpty()) return;
        Building b = pool.get(rng.nextInt(pool.size()));
        damageBuilding(b, b.type == typeA ? dmgA : dmgB, null);
        addDust(b.x, b.y - 8f, 3);
    }

    /** 铁器时代尸潮：在殖民地附近生成一小队僵尸（在哨位防御范围内，可被士兵/箭塔迎战） */
    private void spawnHordeCrisis() {
        int count = 6 + era + Math.min(4, population() / 8);
        int made = 0;
        for (int attempt = 0; attempt < 160 && made < count; attempt++) {
            if (aliveZombies() >= MAX_ZOMBIES) break;
            float ang = rng.nextFloat() * 6.2832f;
            float rr = (attempt < 100 ? 130f : 70f) + rng.nextFloat() * 70f;
            float px = clamp(townHallX + (float) Math.cos(ang) * rr, 20f, worldW - 20f);
            float py = clamp(townHallY + (float) Math.sin(ang) * rr * 0.8f, 20f, worldH - 20f);
            if (world.continentAt(px, py) != 0) continue;
            if (!world.isWalkable(px, py) || world.isOcean(px, py)) continue;
            int type = made == 0 ? Z_BRUTE : (made <= 2 ? Z_RUNNER : Z_WALKER);
            Zombie z = spawnZombieAt(type, px, py, 1, 0, 2 + Math.min(2, era));
            int nest = nearestNestIndex(0, townHallX, townHallY);
            if (nest >= 0) {
                z.nest = nest;
                z.homeX = portalX[nest]; z.homeY = portalY[nest];
            }
            z.raiding = true;
            z.raidTime = 75f;
            z.retreating = false;
            made++;
        }
        say("尸潮来袭！");
        messageTime = 3f;
    }

    private void spawnHordeReinforcement() {
        int made = 0;
        for (int attempt = 0; attempt < 80 && made < 2; attempt++) {
            if (aliveZombies() >= MAX_ZOMBIES) break;
            float ang = rng.nextFloat() * 6.2832f;
            float rr = 150f + rng.nextFloat() * 90f;
            float px = clamp(townHallX + (float) Math.cos(ang) * rr, 20f, worldW - 20f);
            float py = clamp(townHallY + (float) Math.sin(ang) * rr * 0.8f, 20f, worldH - 20f);
            if (world.continentAt(px, py) != 0 || !world.isWalkable(px, py) || world.isOcean(px, py)) continue;
            Zombie z = spawnZombieAt(rng.nextFloat() < 0.35f ? Z_RUNNER : Z_WALKER, px, py, 1, 0, 2 + era);
            int nest = nearestNestIndex(0, townHallX, townHallY);
            if (nest >= 0) { z.nest = nest; z.homeX = portalX[nest]; z.homeY = portalY[nest]; }
            z.raiding = true;
            z.raidTime = 75f;
            made++;
        }
    }

    /** 定时尸潮夜袭：提前 12 秒预警，从最近的僵尸聚落派队伍扑向殖民地 */
    private void updateRaids(float dt) {
        if (awaitingMain) { raidCooldown = Math.max(raidCooldown, 20f); return; }
        if (raidCooldown > RAID_WARN_TIME) raidWarned = false;
        raidCooldown -= dt;
        if (raidCooldown <= RAID_WARN_TIME && raidCooldown > 0f && !raidWarned) {
            raidWarned = true;
            say("尸潮夜袭预警：僵尸聚落正在集结，约 " + (int) Math.ceil(raidCooldown) + " 秒后扑来！");
            messageTime = 3.6f;
        }
        if (raidCooldown <= 0f) {
            startRaid();
            raidCooldown = RAID_INTERVAL + rng.nextFloat() * 60f;
            raidWarned = false;
        }
    }

    private void startRaid() {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < portalCount; i++) {
            if (!continentActive[portalContinent[i]] || !nestCoreAlive(i)) continue;
            float d = dist(portalX[i], portalY[i], townHallX, townHallY);
            if (d < bestD) { bestD = d; best = i; }
        }
        if (best < 0) return;
        int lvl = Math.max(1, Math.min(6, nestLevel[best]));
        int count = Math.min(10, 2 + lvl + era + rng.nextInt(2));
        int made = 0;
        // 聚落通常离殖民地很远：队伍从聚落出发，在预警结束时已行军到殖民地外围
        boolean farAway = bestD > 420f;
        for (int k = 0; k < count; k++) {
            if (aliveZombies() >= MAX_ZOMBIES) break;
            float ang = rng.nextFloat() * 6.2832f;
            float sx, sy;
            if (farAway) {
                float rr = 250f + rng.nextFloat() * 80f;
                sx = clamp(townHallX + (float) Math.cos(ang) * rr, 20f, worldW - 20f);
                sy = clamp(townHallY + (float) Math.sin(ang) * rr * 0.8f, 20f, worldH - 20f);
            } else {
                float rr = 12f + rng.nextFloat() * 40f;
                sx = portalX[best] + (float) Math.cos(ang) * rr;
                sy = portalY[best] + (float) Math.sin(ang) * rr * 0.7f;
            }
            if (world.continentAt(sx, sy) != portalContinent[best] || !world.isWalkable(sx, sy)) continue;
            float r = rng.nextFloat();
            int type = Z_WALKER;
            if (lvl >= 5 && r < 0.16f) type = Z_SPITTER;
            else if (lvl >= 4 && r < 0.34f) type = Z_BRUTE;
            else if (lvl >= 2 && r < 0.6f) type = Z_RUNNER;
            Zombie z = spawnZombieAt(type, sx, sy, 1, portalContinent[best], Math.min(6, Math.max(2, lvl - (rng.nextFloat() < 0.4f ? 1 : 0))));
            z.nest = best;
            z.homeX = portalX[best]; z.homeY = portalY[best];
            z.raiding = true;
            z.raidTime = 90f;
            z.reporting = false;
            made++;
        }
        if (made > 0) {
            raidCount++;
            raidWarned = false;
            say("尸潮夜袭！" + made + " 只僵尸从" + continentName(portalContinent[best]) + "的聚落扑来，守住殖民地！");
            messageTime = 4f;
        }
    }

    /** 维护费：建筑有少量木材维护；受损建筑会自动花木材修复（没有木材就先搁置） */
    private void updateMaintenance(float dt) {
        if (awaitingMain) return;
        int aliveBuildings = 0;
        for (Building b : buildings) if (b.alive) aliveBuildings++;
        for (NestPart p : nestParts) if (p.hitFlash > 0f) p.hitFlash -= dt;
        // 建筑维护：每座每秒 0.003 木材，只从已有木材里扣，不会扣成负数
        float upkeep = aliveBuildings * 0.003f * dt;
        if (materials > 0f) materials = Math.max(0f, materials - Math.min(materials, upkeep));
        // 受损建筑木材自动维修：每 10 点耐久花 1 木材
        for (Building b : buildings) {
            if (!b.alive || b.hp >= b.maxHp - 0.01f) continue;
            if (materials < 0.05f) break;
            float need = b.maxHp - b.hp;
            float heal = Math.min(need, 2.5f * dt);
            float cost = heal / 10f;
            if (materials < cost) { heal = materials * 10f; cost = materials; }
            if (heal <= 0f) continue;
            b.hp += heal;
            materials -= cost;
            if (materials < 0f) materials = 0f;
        }
    }

    // ================== 文明科技树 ==================
    public boolean hasTech(int id) {
        return id >= 0 && id < TECH_COUNT && techUnlocked[id];
    }

    public int nextTechId() {
        for (int id = 0; id < TECH_COUNT; id++) if (!techUnlocked[id]) return id;
        return -1;
    }

    public String nextTechText() {
        int id = nextTechId();
        if (id < 0) return "科技树已全部领悟";
        if (era < TECH_ERA[id]) return "下一项「" + TECH_NAMES[id] + "」需进入" + ERA_NAMES[TECH_ERA[id]];
        if (TECH_AUTO_TIME[id] > 0f) {
            float p = Math.min(1f, techProgress[id] / TECH_AUTO_TIME[id]);
            return "领悟中：" + TECH_NAMES[id] + " " + (int) (p * 100) + "%";
        }
        return "研究中：" + TECH_NAMES[id] + " " + (int) Math.min(researchPoints, TECH_RESEARCH_COST[id])
                + "/" + (int) TECH_RESEARCH_COST[id] + " 研究点";
    }

    private void unlockTech(int id) {
        if (id < 0 || id >= TECH_COUNT || techUnlocked[id]) return;
        techUnlocked[id] = true;
        techProgress[id] = Math.max(techProgress[id], TECH_AUTO_TIME[id]);
        say("文明领悟了「" + TECH_NAMES[id] + "」：" + TECH_DESC[id]);
    }

    /** 前期科技靠时间慢慢领悟；后期靠学宫里的科研人员积累研究点 */
    private void updateTech(float dt) {
        for (int id = 0; id < TECH_COUNT; id++) {
            if (techUnlocked[id]) continue;
            int pre = TECH_PREREQ[id];
            if (pre >= 0 && !techUnlocked[pre]) break;
            if (era < TECH_ERA[id]) break;
            if (TECH_AUTO_TIME[id] > 0f) {
                techProgress[id] += dt;
                if (techProgress[id] >= TECH_AUTO_TIME[id]) unlockTech(id);
            } else if (researchPoints + 0.001f >= TECH_RESEARCH_COST[id]) {
                researchPoints -= TECH_RESEARCH_COST[id];
                unlockTech(id);
            }
            break; // 一次领悟/研究一项
        }
    }

    public float researchRateMul() { return hasTech(TECH_WRITING) ? 1.25f : 1f; }

    /** 士兵装备等级完全跟着科技树走：0 尖石/1 木柄石矛/2 磨制石矛/3 青铜/4 铁器 */
    public int soldierGearTier() {
        if (hasTech(TECH_IRON)) return 4;
        if (hasTech(TECH_BRONZE)) return 3;
        if (hasTech(TECH_GRIND_STONE)) return 2;
        if (hasTech(TECH_WOOD_SPEAR)) return 1;
        return 0;
    }

    public String soldierWeaponItem() {
        switch (soldierGearTier()) {
            case 0: return "尖锐石块（打制石器）";
            case 1: return "木柄尖石矛";
            case 2: return "石制长矛";
            case 3: return "青铜剑";
            default: return "铁剑";
        }
    }

    public String soldierArmorItem() {
        int t = soldierGearTier();
        if (t <= 1) return "兽皮衣";
        if (t == 2) return "麻布衣";
        if (t == 3) return "青铜甲";
        return "铁甲";
    }

    public float techSoldierDamageMul() {
        float[] m = {0.9f, 1.0f, 1.15f, 1.4f, 1.7f};
        return m[Math.max(0, Math.min(4, soldierGearTier()))];
    }

    public String researcherName() {
        return ERA_RESEARCHER_NAMES[Math.max(0, Math.min(3, era))];
    }

    public String academyName() {
        return ERA_ACADEMY_NAMES[Math.max(0, Math.min(3, era))];
    }

    public String academyStudyTool() {
        return ERA_STUDY_TOOLS[Math.max(0, Math.min(3, era))];
    }

    public String humanDisplayName(Human h) {
        if (h == null) return "";
        if (h.type == H_SCHOLAR) return researcherName();
        return (h.type >= 0 && h.type < H_NAMES.length) ? H_NAMES[h.type] : "人类";
    }

    public String buildingTypeName(int type) {
        if (type == ACADEMY) return academyName();
        return (type >= 0 && type < B_NAMES.length) ? B_NAMES[type] : "建筑";
    }

    // ================== 重置/开局 ==================
    public void reset() {
        buildings.clear(); zombies.clear(); humans.clear(); animals.clear(); decor.clear();
        trees.clear(); seeds.clear(); berries.clear();
        projectiles.clear(); decals.clear(); particles.clear(); texts.clear();
        nestParts.clear();
        ships.clear(); colonies.clear();
        pendingInfects.clear(); roadEvents.clear();
        materials = START_MATERIALS;
        food = START_FOOD;
        awaitingMain = true;
        for (int i = 0; i < nestLevel.length; i++) { nestLevel[i] = 1; nestSpawnTimer[i] = 16f + rng.nextFloat() * 8f; }
        era = 0;
        gameTime = 0f;
        kills = 0;
        townHallDestroyed = false;
        message = "";
        messageTime = 0f;
        zombiesSpawnedTotal = 0;
        buildingsLostTotal = 0;
        foodWarnTimer = 0f;
        focusPending = false;
        for (int i = 0; i < TECH_COUNT; i++) { techUnlocked[i] = false; techProgress[i] = 0f; }
        techUnlocked[TECH_STONE_BLADE] = true; // 开局只有打制石器的尖锐石块
        researchPoints = 0f;
        weatherKind = WEATHER_NONE; weatherTime = 0f; weatherDay = -1;
        weatherOrdinaryCount = 0; weatherDangerCount = 0;
        crisisKind = CRISIS_NONE; crisisTime = 0f; crisisCooldown = CRISIS_FIRST_DELAY;
        crisisDamageTimer = 0f; crisisStartLost = 0;
        crisisCount = 0; crisisSurvived = 0;
        raidCooldown = RAID_FIRST_DELAY; raidWarned = false; raidCount = 0;
        alarmTime = 0f; alarmContinent = -1; alarmX = 0f; alarmY = 0f;

        portalCount = world.portalCount;
        for (int i = 0; i < portalCount && i < portalX.length; i++) {
            portalX[i] = world.portalX[i];
            portalY[i] = world.portalY[i];
            portalContinent[i] = world.portalContinent[i];
        }

        for (int c = 0; c < World.CONTINENTS; c++) {
            Colony col = new Colony();
            col.continent = c;
            col.x = world.siteX[c];
            col.y = world.siteY[c];
            col.founded = false;
            colonies.add(col);
            continentActive[c] = false;
        }
        townHallX = world.siteX[0];
        townHallY = world.siteY[0];
        for (int i = 0; i < nestAlert.length; i++) nestAlert[i] = 0f;
        rebuildNestParts();
        seedDecor();
        seedTrees();
        seedBerries();
        seedAnimals();
        say("选一块草地建造主建筑（免费），然后让村民砍树、捡种子种树、采浆果发展聚落");
        messageTime = 6f;
    }

    /** 开局免费主建筑落成。返回错误原因，null 表示可以建。 */
    public String mainPlacementError(float x, float y) {
        if (!awaitingMain) return "主建筑已经建好了";
        byte t = world.terrainAt(x, y);
        if (World.isOceanTerrain(t)) return "水里不能建造";
        if (t == World.RIVER) return "河里不能建造";
        if (!world.buildableArea(x, y, 28f)) return "主建筑要建在草地或森林里";
        if (world.continentAt(x, y) != 0) return "主建筑要建在故土大陆的草地上";
        for (int i = 0; i < portalCount; i++) {
            if (portalContinent[i] == 0 && dist(x, y, portalX[i], portalY[i]) < 150f) return "离僵尸聚落太近";
        }
        return null;
    }

    public boolean tryPlaceMain(float x, float y) {
        String err = mainPlacementError(x, y);
        if (err != null) { say(err); return false; }
        awaitingMain = false;
        // 自动清理落点周围的小树、树苗和灌木，给市政厅腾地方
        for (int i = trees.size() - 1; i >= 0; i--) if (dist(x, y, trees.get(i).x, trees.get(i).y) < 125f) trees.remove(i);
        for (int i = decor.size() - 1; i >= 0; i--) if (dist(x, y, decor.get(i).x, decor.get(i).y) < 120f) decor.remove(i);
        for (int i = berries.size() - 1; i >= 0; i--) if (dist(x, y, berries.get(i).x, berries.get(i).y) < 120f) berries.remove(i);
        for (int i = seeds.size() - 1; i >= 0; i--) if (dist(x, y, seeds.get(i).x, seeds.get(i).y) < 120f) seeds.remove(i);
        Colony home = colonies.get(0);
        home.x = x; home.y = y;
        home.founded = true;
        continentActive[0] = true;
        townHallX = x; townHallY = y;
        home.townHall = addBuildingRaw(TOWN_HALL, x, y, 1f);
        for (int k = 0; k < 3; k++) {
            spawnHuman(H_VILLAGER, home.townHall, x + rng.nextFloat() * 44f - 22f, y + 12f + rng.nextFloat() * 10f);
        }
        spawnHuman(H_SOLDIER, home.townHall, x + rng.nextFloat() * 30f - 15f, y + 20f);
        seedResourcesAround(x, y);
        relocatePortalsAway(x, y, 0);
        rebuildNestParts();
        for (int i = 0; i < nestAlert.length; i++) nestAlert[i] = 0f;
        initRoads();
        for (int i = 0; i < portalCount; i++) {
            if (portalContinent[i] == 0) nestSpawnTimer[i] = 14f + rng.nextFloat() * 8f;
        }
        focusX = x; focusY = y; focusPending = true;
        say("主建筑落成！村民会砍树、捡种子种树、采浆果；攒木材再建民居、箭塔、农田与兵营");
        messageTime = 4.5f;
        return true;
    }

    private void seedResourcesAround(float x, float y) {
        int made = 0, tries = 0;
        while (made < 22 && tries++ < 300) {
            float ang = rng.nextFloat() * 6.2832f;
            float rr = 140f + rng.nextFloat() * 290f;
            float tx = x + (float) Math.cos(ang) * rr;
            float ty = y + (float) Math.sin(ang) * rr * 0.85f;
            if (!treeSpotOk(tx, ty)) continue;
            addTree(tx, ty, rng.nextBoolean(), TREE_GROW_TIME);
            made++;
        }
        made = 0; tries = 0;
        while (made < 7 && tries++ < 200) {
            float ang = rng.nextFloat() * 6.2832f;
            float rr = 140f + rng.nextFloat() * 230f;
            float bx = x + (float) Math.cos(ang) * rr;
            float by = y + (float) Math.sin(ang) * rr * 0.85f;
            if (!berrySpotOk(bx, by)) continue;
            addBerry(bx, by);
            made++;
        }
    }

    /** 把某块大陆上的僵尸聚落挪到远离新殖民地的位置（至少 480 世界单位，尽量更远） */
    private void relocatePortalsAway(float cx, float cy, int cont) {
        for (int i = 0; i < portalCount; i++) {
            if (portalContinent[i] != cont) continue;
            if (dist(portalX[i], portalY[i], cx, cy) >= 520f) continue;
            float bestX = portalX[i], bestY = portalY[i], bestD = dist(portalX[i], portalY[i], cx, cy);
            for (int r = 1; r < world.rows - 1; r++) {
                for (int c = 1; c < world.cols - 1; c++) {
                    if (world.continentCell(c, r) != cont) continue;
                    byte t = world.terrainCell(c, r);
                    if (t != World.GRASS && t != World.FOREST && t != World.BEACH) continue;
                    float wx = (c + 0.5f) * World.TILE, wy = (r + 0.5f) * World.TILE;
                    boolean bad = false;
                    for (int dr = -1; dr <= 1 && !bad; dr++) for (int dc = -1; dc <= 1; dc++) {
                        byte nt = world.terrainCell(c + dc, r + dr);
                        if (World.isOceanTerrain(nt) || nt == World.ROCK) { bad = true; break; }
                    }
                    if (bad) continue;
                    boolean clash = false;
                    for (int j = 0; j < portalCount; j++) {
                        if (j != i && portalContinent[j] == cont && dist(wx, wy, portalX[j], portalY[j]) < 180f) { clash = true; break; }
                    }
                    if (clash) continue;
                    float d = dist(wx, wy, cx, cy);
                    if (d > bestD) { bestD = d; bestX = wx; bestY = wy; }
                }
            }
            portalX[i] = bestX; portalY[i] = bestY;
        }
    }

    private Building addInitialNear(int type, Colony colony, float minR, float maxR, int count) {
        int made = 0;
        for (int attempt = 0; attempt < 500 && made < count; attempt++) {
            float ang = rng.nextFloat() * 6.2832f;
            float rr = minR + rng.nextFloat() * (maxR - minR);
            float x = colony.x + (float) Math.cos(ang) * rr;
            float y = colony.y + (float) Math.sin(ang) * rr * 0.8f;
            if (siteError(type, x, y) != null) continue;
            addBuildingRaw(type, x, y, 1f);
            made++;
        }
        if (made < count) {
            // 兜底：网格搜索
            for (int rr = (int) (minR * 0.7f); rr < 260 && made < count; rr += 10) {
                for (int angStep = 0; angStep < 24 && made < count; angStep++) {
                    double ang = angStep * Math.PI / 12;
                    float x = colony.x + (float) Math.cos(ang) * rr;
                    float y = colony.y + (float) Math.sin(ang) * rr * 0.8f;
                    if (siteError(type, x, y) != null) continue;
                    addBuildingRaw(type, x, y, 1f);
                    made++;
                }
            }
        }
        return null;
    }

    private Building addBuildingRaw(int type, float x, float y, float hpMul) {
        Building b = new Building();
        b.type = type; b.x = x; b.y = y;
        b.maxHp = B_HP[type] * hpMul;
        b.hp = b.maxHp;
        b.continent = world.continentAt(x, y);
        if (type == TOWER) b.actionTimer = 0.4f + rng.nextFloat() * 0.3f;
        else if (type == BARRACKS) b.actionTimer = 3f + rng.nextFloat() * 2f;
        else if (type == HOUSE) b.actionTimer = 6f + rng.nextFloat() * 4f;
        else if (type == BRAZIER) b.actionTimer = 0.25f + rng.nextFloat() * 0.2f;
        else if (type == RANCH) b.actionTimer = 5f + rng.nextFloat() * 3f;
        else if (type == HUNTER_LODGE) b.actionTimer = 4f + rng.nextFloat() * 2f;
        else if (type == ACADEMY) b.actionTimer = 6f + rng.nextFloat() * 2f;
        buildings.add(b);
        return b;
    }

    private void seedDecor() {
        int target = 160, tries = 0, made = 0;
        while (made < target && tries++ < 4000) {
            float r = rng.nextFloat();
            int type;
            // v0.5：不再遍地树桩；灌丛/石头/少量骨头
            if (r < 0.40f) type = D_BUSH;
            else if (r < 0.78f) type = D_ROCK;
            else type = D_BONES;
            float x = 30f + rng.nextFloat() * (worldW - 60f);
            float y = 30f + rng.nextFloat() * (worldH - 60f);
            if (!validDecorSpot(type, x, y)) continue;
            Decor d = new Decor();
            d.type = type; d.x = x; d.y = y; d.radius = D_RADIUS[type];
            decor.add(d);
            made++;
        }
    }

    private boolean validDecorSpot(int type, float x, float y) {
        float rad = D_RADIUS[type];
        byte t = world.terrainAt(x, y);
        if (t != World.GRASS && t != World.FOREST && t != World.BEACH) return false;
        for (int i = 0; i < colonies.size(); i++) {
            if (dist(x, y, colonies.get(i).x, colonies.get(i).y) < 130f) return false;
        }
        for (int i = 0; i < portalCount; i++) {
            if (dist(x, y, portalX[i], portalY[i]) < 80f) return false;
        }
        for (Building b : buildings) {
            float halfW = B_SPRITE_W[b.type] * 0.5f;
            if (Math.abs(x - b.x) < halfW + rad + 10f && y > b.y - B_SPRITE_H[b.type] - rad - 10f && y < b.y + rad + 12f) {
                return false;
            }
        }
        for (Decor d : decor) {
            if (dist(x, y, d.x, d.y) < rad + d.radius + 12f) return false;
        }
        return true;
    }

    // ================== 树与种子 ==================
    private void seedTrees() {
        trees.clear();
        seeds.clear();
        Colony home = colonies.get(0);
        int made = 0, tries = 0;
        while (made < 60 && tries++ < 1500) {
            float ang = rng.nextFloat() * 6.2832f;
            float rr = 75f + rng.nextFloat() * 430f;
            float x = home.x + (float) Math.cos(ang) * rr;
            float y = home.y + (float) Math.sin(ang) * rr * 0.8f;
            if (!treeSpotOk(x, y)) continue;
            addTree(x, y, rng.nextBoolean(), TREE_GROW_TIME);
            made++;
        }
        for (int ci = 0; ci < World.CONTINENTS; ci++) {
            int target = ci == 0 ? 55 : 24;
            java.util.ArrayList<int[]> cells = world.landCells[ci];
            if (cells == null || cells.isEmpty()) continue;
            made = 0; tries = 0;
            while (made < target && tries++ < 1600) {
                int[] rc = cells.get(rng.nextInt(cells.size()));
                float x = (rc[0] + 0.5f) * World.TILE + rng.nextFloat() * 12f - 6f;
                float y = (rc[1] + 0.5f) * World.TILE + rng.nextFloat() * 12f - 6f;
                if (ci == 0 && dist(x, y, home.x, home.y) < 560f) continue;
                if (!treeSpotOk(x, y)) continue;
                addTree(x, y, rng.nextBoolean(), TREE_GROW_TIME);
                made++;
            }
        }
    }

    private boolean treeSpotOk(float x, float y) {
        byte t = world.terrainAt(x, y);
        if (t != World.GRASS && t != World.FOREST) return false;
        if (!world.isWalkable(x, y) || world.isOcean(x, y)) return false;
        for (int i = 0; i < colonies.size(); i++) {
            if (dist(x, y, colonies.get(i).x, colonies.get(i).y) < 66f) return false;
        }
        for (int i = 0; i < portalCount; i++) {
            if (dist(x, y, portalX[i], portalY[i]) < 70f) return false;
        }
        for (Building b : buildings) {
            if (!b.alive) continue;
            float halfW = B_SPRITE_W[b.type] * 0.5f + 16f;
            if (Math.abs(x - b.x) < halfW && y > b.y - B_SPRITE_H[b.type] - 20f && y < b.y + 16f) return false;
        }
        for (Decor d : decor) if (dist(x, y, d.x, d.y) < d.radius + 14f) return false;
        for (Tree tt : trees) if (tt.alive && dist(x, y, tt.x, tt.y) < 30f) return false;
        return true;
    }

    public Tree addTree(float x, float y, boolean big, float grow) {
        Tree t = new Tree();
        t.x = x; t.y = y; t.big = big;
        t.grow = grow;
        t.alive = true;
        trees.add(t);
        return t;
    }

    private boolean canPlantTree(float x, float y) {
        byte t = world.terrainAt(x, y);
        if (t != World.GRASS && t != World.FOREST) return false;
        if (world.continentAt(x, y) < 0) return false;
        if (!world.isWalkable(x, y)) return false;
        for (Building b : buildings) {
            if (!b.alive) continue;
            float dx = x - b.x, dy = y - b.y;
            if (dx * dx + dy * dy < (B_RADIUS[b.type] + 16f) * (B_RADIUS[b.type] + 16f)) return false;
        }
        for (Tree t2 : trees) {
            if (!t2.alive) continue;
            float dx = x - t2.x, dy = y - t2.y;
            if (dx * dx + dy * dy < 28f * 28f) return false;
        }
        for (Decor d : decor) if (dist(x, y, d.x, d.y) < d.radius + 10f) return false;
        for (int i = 0; i < portalCount; i++) if (dist(x, y, portalX[i], portalY[i]) < 64f) return false;
        return true;
    }

    private void finishFellTree(Tree t) {
        if (!t.alive) return;
        t.alive = false;
        t.falling = false;
        int wood = woodPerTree();
        materials += wood;
        if (materials > 99999f) materials = 99999f;
        FloatText ft = new FloatText();
        ft.x = t.x; ft.y = t.y - 26f; ft.life = 1.1f;
        ft.text = "+" + wood + " 木材"; ft.style = 0;
        texts.add(ft);
        addDust(t.x, t.y - 10f, 4);
        for (int i = 0; i < 3; i++) {
            addParticle(PART_ICHOR, t.x + rng.nextFloat() * 16f - 8f, t.y - 22f - rng.nextFloat() * 14f,
                    rng.nextFloat() * 20f - 10f, -8f - rng.nextFloat() * 10f);
        }
        // 种子会过期、总数有上限；掉落减量（不再满地种子）
        int aliveSeeds = 0;
        for (int i = 0; i < seeds.size(); i++) if (seeds.get(i).alive) aliveSeeds++;
        int drops = 0;
        // 保证树能延续（每棵最多 1 颗），但地面种子总量有上限、且会过期
        if (aliveSeeds < MAX_SEEDS * 0.6f) drops = 1;
        else if (aliveSeeds < MAX_SEEDS && rng.nextFloat() < 0.35f) drops = 1;
        for (int k = 0; k < drops; k++) {
            Seed sd = new Seed();
            sd.x = clamp(t.x + rng.nextFloat() * 16f - 8f + k * 6f, 6f, worldW - 6f);
            sd.y = clamp(t.y + rng.nextFloat() * 10f - 5f, 6f, worldH - 6f);
            seeds.add(sd);
        }
        // 超过上限时清掉最老的种子
        while (seeds.size() > MAX_SEEDS) {
            boolean removed = false;
            for (int i = 0; i < seeds.size(); i++) if (seeds.get(i).alive) { seeds.remove(i); removed = true; break; }
            if (!removed) break;
        }
    }

    private void updateTrees(float dt) {
        for (int i = 0; i < trees.size(); i++) {
            Tree t = trees.get(i);
            if (!t.alive) continue;
            if (t.hurtFlash > 0f) t.hurtFlash -= dt;
            if (t.shake > 0f) t.shake -= dt;
            if (t.falling) {
                t.fallT += dt;
                if (t.fallT >= 0.55f) finishFellTree(t);
                continue;
            }
            if (t.grow < TREE_GROW_TIME) t.grow = Math.min(TREE_GROW_TIME, t.grow + dt);
        }
        // 种子会慢慢过期（地面不再长期铺满种子）
        for (int i = seeds.size() - 1; i >= 0; i--) {
            Seed sd = seeds.get(i);
            if (!sd.alive) continue;
            sd.life -= dt;
            if (sd.life <= 0f) sd.alive = false;
        }
    }

    private boolean berrySpotOk(float x, float y) {
        byte t = world.terrainAt(x, y);
        if (t != World.GRASS && t != World.FOREST) return false;
        if (world.continentAt(x, y) < 0) return false;
        if (!world.isWalkable(x, y)) return false;
        for (int i = 0; i < portalCount; i++) if (dist(x, y, portalX[i], portalY[i]) < 64f) return false;
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (dist(x, y, b.x, b.y) < B_RADIUS[b.type] + 18f) return false;
        }
        for (Decor d : decor) if (dist(x, y, d.x, d.y) < d.radius + 10f) return false;
        for (Tree t2 : trees) if (t2.alive && dist(x, y, t2.x, t2.y) < 22f) return false;
        for (Berry br : berries) if (br.alive && dist(x, y, br.x, br.y) < 28f) return false;
        for (Seed sd : seeds) if (sd.alive && dist(x, y, sd.x, sd.y) < 12f) return false;
        return true;
    }

    public Berry addBerry(float x, float y) {
        Berry b = new Berry();
        b.x = x; b.y = y; b.regen = 0f; b.alive = true;
        berries.add(b);
        return b;
    }

    private void seedBerries() {
        berries.clear();
        for (int ci = 0; ci < World.CONTINENTS; ci++) {
            java.util.ArrayList<int[]> cells = world.landCells[ci];
            if (cells == null || cells.isEmpty()) continue;
            int made = 0, tries = 0;
            while (made < 24 && tries++ < 800) {
                int[] rc = cells.get(rng.nextInt(cells.size()));
                float x = (rc[0] + 0.5f) * World.TILE + rng.nextFloat() * 12f - 6f;
                float y = (rc[1] + 0.5f) * World.TILE + rng.nextFloat() * 12f - 6f;
                if (!berrySpotOk(x, y)) continue;
                addBerry(x, y);
                made++;
            }
            made = 0; tries = 0;
            while (made < 10 && tries++ < 300) {
                float ang = rng.nextFloat() * 6.2832f;
                float rr = 70f + rng.nextFloat() * 220f;
                float x = world.siteX[ci] + (float) Math.cos(ang) * rr;
                float y = world.siteY[ci] + (float) Math.sin(ang) * rr * 0.8f;
                if (!berrySpotOk(x, y)) continue;
                addBerry(x, y);
                made++;
            }
        }
    }

    private void updateBerries(float dt) {
        for (int i = 0; i < berries.size(); i++) {
            Berry b = berries.get(i);
            if (b.regen > 0f) b.regen -= dt * crisisBerryRegenMul();
        }
    }

    private void seedAnimals() {
        int[] wild = {A_DEER, A_BOAR, A_RABBIT};
        for (int ci = 0; ci < World.CONTINENTS; ci++) {
            java.util.ArrayList<int[]> cells = world.landCells[ci];
            if (cells == null || cells.isEmpty()) continue;
            int made = 0, tries = 0;
            while (made < 20 && tries++ < 800) {
                int[] rc = cells.get(rng.nextInt(cells.size()));
                float x = (rc[0] + 0.5f) * World.TILE, y = (rc[1] + 0.5f) * World.TILE;
                if (world.isOcean(x, y)) continue;
                byte t = world.terrainAt(x, y);
                if (t == World.RIVER || t == World.ROCK) continue;
                if (dist(x, y, colonies.get(Math.min(ci, colonies.size() - 1)).x, colonies.get(Math.min(ci, colonies.size() - 1)).y) < 120f) continue;
                spawnAnimal(wild[rng.nextInt(wild.length)], x, y, true, null);
                made++;
            }
        }
    }

    private void initRoads() {
        roadCols = world.cols;
        roadRows = world.rows;
        road = new byte[roadCols * roadRows];
        roadCount = 0;
        roadTimer = 1.6f;
        roadEvents.clear();
        if (colonies.isEmpty()) return;
        Colony home = colonies.get(0);
        // 只在市政厅附近修十字小径，不再给僵尸墓地铺一条横穿大陆的长路
        markRoadLine(home.x, home.y - 30f, home.x, home.y + 150f);
        markRoadLine(home.x - 120f, home.y + 40f, home.x + 120f, home.y + 40f);
    }

    private void markRoadLine(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) (len / 10f));
        int lastC = -1, lastR = -1;
        for (int s = 0; s <= steps; s++) {
            float t = s / (float) steps;
            float x = x0 + dx * t, y = y0 + dy * t;
            int c = (int) (x / World.TILE), r = (int) (y / World.TILE);
            if (c == lastC && r == lastR) continue;
            lastC = c; lastR = r;
            if (!World.inBounds(c, r)) break;
            byte ter = world.terrainCell(c, r);
            if (World.isOceanTerrain(ter) || ter == World.ROCK || ter == World.GRAVE) break;
            if (ter == World.RIVER) {
                world.setTerrainCell(c, r, World.BRIDGE);
            } else if (ter != World.GRASS && ter != World.FOREST && ter != World.BEACH && ter != World.BRIDGE) {
                continue;
            }
            int id = r * roadCols + c;
            if (road[id] == 0) {
                road[id] = 1;
                roadCount++;
                roadEvents.add(new int[]{c, r});
            }
        }
    }

    // ================== 建造 ==================
    private String siteError(int type, float x, float y) {
        if (type < 0 || type >= BUILDING_TYPES) return "未知建筑";
        float halfW = B_SPRITE_W[type] * 0.5f;
        if (x - halfW < 4f || x + halfW > worldW - 4f) return "太靠边了";
        if (y - B_SPRITE_H[type] < 4f || y > worldH - 6f) return "太靠边了";
        if (!world.buildableArea(x, y, Math.min(30f, B_RADIUS[type] * 0.75f))) {
            byte t = world.terrainAt(x, y);
            if (World.isOceanTerrain(t)) return "水里不能建造";
            if (t == World.RIVER) return "河里不能建造";
            return "这里的地形不能建造";
        }
        int ci = world.continentAt(x, y);
        if (ci < 0 || !continentActive[ci]) return "这里还没被殖民，先航海远征";
        if (type == DOCK && !world.nearOcean(x, y, 52f)) return "码头必须建在海边";
        for (int i = 0; i < portalCount; i++) {
            if (dist(x, y, portalX[i], portalY[i]) < 96f) return "太靠近墓地了";
        }
        float rc = B_RADIUS[type];
        for (Building b : buildings) {
            if (!b.alive) continue;
            if (dist(x, y, b.x, b.y) < rc + B_RADIUS[b.type] + 10f) return "离其他建筑太近";
        }
        for (Tree t : trees) {
            if (!t.alive) continue;
            if (Math.abs(x - t.x) < 18f + halfW * 0.3f && y > t.y - (t.big ? 56f : 38f) && y < t.y + 12f) return "这里有树";
            if (dist(x, y, t.x, t.y) < rc * 0.5f + 12f) return "这里有树";
        }
        for (Decor d : decor) {
            float hw = D_RADIUS[d.type] * 1.1f + halfW * 0.35f;
            if (Math.abs(x - d.x) < hw && y > d.y - D_SPRITE_H[d.type] && y < d.y + 14f) return "这里有障碍物";
            if (dist(x, y, d.x, d.y) < rc * 0.8f + d.radius + 4f) return "这里有障碍物";
        }
        return null;
    }

    public String placementError(int type, float x, float y) {
        if (type < TOWER || type > FARM) return "这种建筑不能直接建造";
        if (materials + 0.001f < B_COST[type]) return "木材不足（需要 " + B_COST[type] + " 木材）";
        if (countBuildings(type) >= B_CAP[type]) return B_NAMES[type] + "已达上限";
        return siteError(type, x, y);
    }

    public boolean tryPlace(int type, float x, float y) {
        String err = placementError(type, x, y);
        if (err != null) { say(err); return false; }
        materials -= B_COST[type];
        Building b = addBuildingRaw(type, x, y, 1f);
        if (type == HOUSE) {
            if (food >= 3f && countHumans(H_VILLAGER) < 16) {
                spawnHuman(H_VILLAGER, b, x + rng.nextFloat() * 30f - 15f, y + 10f);
            }
            b.actionTimer = 12f;
        } else if (type == BARRACKS) {
            if (food >= 3f && countHumans(H_SOLDIER) < 10) {
                spawnHuman(H_SOLDIER, b, x + rng.nextFloat() * 30f - 15f, y + 10f);
            }
            b.actionTimer = 10f;
        }
        addDust(x, y - B_SPRITE_H[type] * 0.3f, 5);
        return true;
    }

    public String specialPlacementError(int type, float x, float y) {
        if (type < LUMBER_CAMP || type > ACADEMY) return "这种建筑不能直接建造";
        if (type == ACADEMY && !hasTech(TECH_KNOT)) return "需要先领悟「结绳记事」才能建造" + academyName();
        if (materials + 0.001f < B_MAT_COST[type]) return "木材不足（需要 " + B_MAT_COST[type] + " 木材）";
        if (countBuildings(type) >= B_CAP[type]) return B_NAMES[type] + "已达上限";
        if (type == DOCK) {
            int ci = world.continentAt(x, y);
            if (ci < 0 || !continentActive[ci]) return "码头要建在已殖民大陆的海边";
        } else if (!inBuildZone(x, y)) {
            return "超出建造范围（多建民居、增加人口可扩大范围）";
        }
        return siteError(type, x, y);
    }

    public boolean tryPlaceSpecial(int type, float x, float y) {
        String err = specialPlacementError(type, x, y);
        if (err != null) { say(err); return false; }
        materials -= B_MAT_COST[type];
        Building b = addBuildingRaw(type, x, y, 1f);
        addDust(x, y - B_SPRITE_H[type] * 0.3f, 5);
        if (type == BRAZIER) b.actionTimer = 0.25f;
        if (type == RANCH) b.actionTimer = 6f;
        if (type == HUNTER_LODGE) b.actionTimer = 5f;
        if (type == ACADEMY) b.actionTimer = 6f;
        return true;
    }

    private Colony colonyWithLostTownHall() {
        for (Colony c : colonies) {
            if (!c.founded) continue;
            if (c.townHall == null || !c.townHall.alive) return c;
        }
        return null;
    }

    public boolean rebuildTownHall() {
        Colony c = colonyWithLostTownHall();
        if (c == null) { say("市政厅都还在"); return false; }
        if (materials + 0.001f < TOWN_HALL_REBUILD_COST) {
            say("木材不足（重建需要 " + (int) TOWN_HALL_REBUILD_COST + " 木材）");
            return false;
        }
        String err = siteError(TOWN_HALL, c.x, c.y);
        if (err != null) { say("重建失败：" + err); return false; }
        materials -= TOWN_HALL_REBUILD_COST;
        for (int i = decals.size() - 1; i >= 0; i--) {
            Decal d = decals.get(i);
            if (d.kind == DECAL_RUIN && d.ruinType == TOWN_HALL
                    && Math.abs(d.x - c.x) < 2f && Math.abs(d.y - c.y) < 2f) decals.remove(i);
        }
        c.townHall = addBuildingRaw(TOWN_HALL, c.x, c.y, 1f);
        if (c.continent == 0) townHallDestroyed = false;
        say(continentName(c.continent) + "市政厅重建完成！");
        addDust(c.x, c.y - 20f, 7);
        return true;
    }

    public String continentName(int c) {
        return (c >= 0 && c < continentNames.length) ? continentNames[c] : "未知大陆";
    }

    // ================== 观察者模式：真实数据面板 ==================
    /** 建筑详情（每行一条，给观察者模式面板显示）；全部取当前真实数值 */
    public String buildingSummary(Building b) {
        if (b == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(buildingTypeName(b.type)).append(b.alive ? "" : "（已被摧毁）").append("\n");
        if (b.alive) {
            sb.append("耐久 ").append((int) Math.ceil(b.hp)).append("/").append((int) b.maxHp)
                    .append(" · 造价 ").append(wheelCost(b.type)).append(" 木材").append("\n");
        }
        switch (b.type) {
            case TOWN_HALL:
                sb.append("作用：殖民地核心，提供建造范围锚点与人口基础\n");
                sb.append("当前建造范围 ").append((int) zoneRadius()).append("（上限 200，随房屋/人口增长）\n");
                sb.append("被摧毁后可在原址花 ").append((int) TOWN_HALL_REBUILD_COST).append(" 木材重建，不会失败\n");
                sb.append("所在：").append(continentName(b.continent)).append(" · 人口 ").append(population())
                        .append(" · 房屋 ").append(houseCount());
                break;
            case TOWER:
                sb.append("作用：自动射击射程 200 内的同大陆僵尸\n");
                sb.append("每 0.9 秒 1 箭，单箭 ").append((int) (13f * toolMul()))
                        .append(" 伤害（").append(ERA_TOOLS[era]).append("）\n");
                sb.append("理论输出 ").append((int) (13f * toolMul() * 60f / 0.9f))
                        .append(" 伤害/分钟（有目标时）");
                break;
            case BARRACKS:
                sb.append("作用：训练士兵（需要食物 ≥ 5）\n");
                sb.append("每 11 秒 1 名 · 本营上限 2 名 · 全图上限 10 名\n");
                sb.append("当前本营士兵 ").append(ownHumans(b, H_SOLDIER)).append("/2，全图 " + countHumans(H_SOLDIER) + "/10\n");
                sb.append("士兵只在本营/市政厅附近巡逻守备（没有集结点）\n");
                sb.append("居住人口 ").append(ownHumans(b, H_SOLDIER)).append(" · 计时 ")
                        .append(Math.max(0, (int) Math.ceil(b.actionTimer))).append("s");
                break;
            case HOUSE:
                sb.append("作用：添村民并扩大建造范围（需要食物 ≥ 5）\n");
                sb.append("每 13 秒添 1 名村民 · 本户上限 2 名 · 村民上限 16 名\n");
                sb.append("当前本户村民 ").append(ownHumans(b, H_VILLAGER)).append("/2\n");
                sb.append("为建造范围 +12（当前范围 ").append((int) zoneRadius()).append("，上限 200）\n");
                sb.append("计时 ").append(Math.max(0, (int) Math.ceil(b.actionTimer))).append("s");
                break;
            case FARM:
                sb.append("作用：由村民来收获食物（没有自动产出）\n");
                sb.append("每次收获 +").append((int) Math.round(4f * toolMul() + (hasTech(TECH_FARMING) ? 1f : 0f)))
                        .append(" 食物（").append(ERA_TOOLS[era])
                        .append(hasTech(TECH_FARMING) ? "+农耕" : "").append("）\n");
                sb.append("食物不足（<28）时村民会优先来收；平时先砍树\n");
                sb.append("本身不产食物，需要有村民来干活");
                break;
            case RANCH:
                sb.append("作用：养牲畜并由村民收获食物\n");
                sb.append("每 12 秒养 1 只家畜 · 本场上限 3 只 · 当前 ")
                        .append(countOwnAnimals(b)).append("/3\n");
                sb.append("村民每次收获 +").append((int) Math.round(3f * toolMul() + (hasTech(TECH_FARMING) ? 1f : 0f))).append(" 食物\n");
                sb.append("计入房屋数，扩大建造范围");
                break;
            case LUMBER_CAMP:
                sb.append("作用：提高村民砍树产出（最多计 2 座）\n");
                sb.append("每座每棵树 +1 木材（当前 +").append(Math.min(2, countBuildings(LUMBER_CAMP))).append("）\n");
                sb.append("当前每棵树给 ").append(woodPerTree()).append(" 木材（含").append(ERA_TOOLS[era]).append("）\n");
                sb.append("计入房屋数，扩大建造范围");
                break;
            case HUNTER_LODGE:
                sb.append("作用：派出猎人自动猎杀野生动物（需要食物 ≥ 2）\n");
                sb.append("每 15 秒 1 名 · 本屋上限 1 名 · 全图上限 5 名\n");
                sb.append("当前本屋猎人 ").append(ownHumans(b, H_HUNTER)).append("/1，全图 ")
                        .append(countHumans(H_HUNTER)).append("/5\n");
                sb.append("计入房屋数，扩大建造范围");
                break;
            case DOCK:
                sb.append("作用：航海远征，殖民未殖民的大陆\n");
                sb.append("每次消耗 50 木材 + 30 食物，抵达后建市政厅+3 村民+1 士兵\n");
                sb.append("必须建在已殖民大陆的海边；还有 ").append(uncolonizedContinents())
                        .append(" 块大陆可殖民");
                break;
            case BARRICADE:
                sb.append("作用：高耐久路障，拖住僵尸\n");
                sb.append("本身不攻击；耐久 ").append((int) B_HP[BARRICADE]).append("\n");
                sb.append("放在僵尸来袭方向给箭塔争取时间");
                break;
            case BRAZIER:
                sb.append("作用：灼烧附近 62 范围内的僵尸\n");
                sb.append("每 0.25 秒造成 ").append(String.format("%.1f", 1.6f * toolMul()))
                        .append(" 伤害 → 约 ").append((int) (1.6f * toolMul() * 4 * 60)).append(" 伤害/分钟\n");
                sb.append("需要僵尸进入范围才生效");
                break;
            case ACADEMY:
                sb.append("作用：产生").append(researcherName()).append("，为文明研究科技（青铜/铁器需要）\n");
                sb.append("该建筑在").append(ERA_NAMES[era]).append("称「").append(academyName()).append("」\n");
                sb.append("每 20 秒产生 1 名").append(researcherName()).append("（本建筑上限 1 名）\n");
                sb.append("当前研究人员 ").append(ownHumans(b, H_SCHOLAR)).append("/1 · 全图 ")
                        .append(countHumans(H_SCHOLAR)).append(" 名\n");
                sb.append("研究点 ").append((int) researchPoints).append(" · 每名每秒 +")
                        .append(String.format("%.2f", SCHOLAR_RESEARCH_PER_SEC * researchRateMul())).append("\n");
                sb.append("食物 ").append((int) food).append(" · 学者也要吃饭");
                break;
            default:
                sb.append("该建筑暂未启用");
                break;
        }
        return sb.toString();
    }

    private int countOwnAnimals(Building b) {
        int n = 0;
        for (Animal a : animals) if (a.alive && a.home == b) n++;
        return n;
    }

    public String humanStatus(Human h) {
        if (!h.alive) return "已死亡";
        if (h.type == H_VILLAGER) {
            if (h.reporting) return "发现僵尸，跑去向士兵报信";
            if (nearestZombie(h.x, h.y, 120f, h.continent) != null) return "发现僵尸，准备报信";
            switch (h.jobState) {
                case 0: return "找活/闲逛";
                case 1: return "走向树";
                case 2: return "砍树";
                case 3: return "走向种子";
                case 4: return "去种树";
                case 5: return "走向农田/牧场";
                case 6: return "收获食物";
                case 7: return "走向浆果丛";
                case 8: return "采浆果";
                default: return "找活";
            }
        }
        if (h.type == H_SOLDIER) {
            if (h.target != null && h.target.alive) return "迎战中：" + Z_NAMES[h.target.type] + " Lv." + h.target.level;
            if (alarmTime > 0f && alarmContinent == h.continent) return "收到村民报信，前往查看";
            return "巡逻/守备";
        }
        if (h.type == H_SCHOLAR) return "钻研学问 / 在" + academyName() + "附近思考";
        if (nearestZombie(h.x, h.y, 100f, h.continent) != null) return "自卫迎战";
        if (h.targetAnimal != null && h.targetAnimal.alive) return "狩猎中：" + A_NAMES[h.targetAnimal.type];
        return "巡逻/待命";
    }

    /** 人类/村民/士兵/猎人的装备与状态 */
    public String humanSummary(Human h) {
        if (h == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(humanDisplayName(h)).append(" · ").append(h.alive ? "存活" : "已死亡").append("\n");
        if (h.alive) {
            sb.append("生命 ").append((int) Math.ceil(h.hp)).append("/").append((int) h.maxHp)
                    .append(" · 速度 ").append((int) h.speed).append("\n");
        }
        if (h.type == H_VILLAGER) {
            sb.append("状态：").append(humanStatus(h)).append("\n");
            sb.append("物品：").append(ERA_TOOLS[era]).append("（干活工具，不参战）\n");
            sb.append("归属：").append(h.home != null ? B_NAMES[h.home.type] : "市政厅")
                    .append(" · ").append(continentName(h.continent));
        } else if (h.type == H_SOLDIER) {
            sb.append("状态：").append(humanStatus(h)).append("\n");
            sb.append("物品：武器 ").append(soldierWeaponItem()).append(" · 护甲 ").append(soldierArmorItem()).append("\n");
            sb.append("攻击 ").append((int) (h.dmg * toolMul() * techSoldierDamageMul()))
                    .append(" · 间隔 ").append(String.format("%.2f", h.attackInterval)).append("s\n");
            sb.append("守备：").append(h.home != null ? B_NAMES[h.home.type] : "市政厅")
                    .append(" · ").append(continentName(h.continent));
        } else if (h.type == H_SCHOLAR) {
            sb.append("身份：").append(researcherName()).append("（").append(ERA_NAMES[era]).append("的科研人员）\n");
            sb.append("状态：").append(humanStatus(h)).append("\n");
            sb.append("物品：").append(academyStudyTool()).append("\n");
            sb.append("产出：研究点 +").append(String.format("%.2f", SCHOLAR_RESEARCH_PER_SEC * researchRateMul()))
                    .append("/秒 · 当前研究点 ").append((int) researchPoints).append("\n");
            sb.append("归属：").append(h.home != null ? buildingTypeName(h.home.type) : "学宫")
                    .append(" · ").append(continentName(h.continent));
        } else {
            sb.append("状态：").append(humanStatus(h)).append("\n");
            sb.append("物品：武器 木弓 + 石箭\n");
            sb.append("对动物 ").append((int) (h.dmg * toolMul())).append(" · 对僵尸 ")
                    .append((int) (h.dmg * 0.7f * toolMul())).append(" · 间隔 ")
                    .append(String.format("%.2f", h.attackInterval)).append("s\n");
            sb.append("归属：").append(h.home != null ? B_NAMES[h.home.type] : "野外")
                    .append(" · ").append(continentName(h.continent));
        }
        return sb.toString();
    }

    public String zombieStatus(Zombie z) {
        if (!z.alive) return "已死亡";
        if (z.retreating) return "重伤撤回聚落休整";
        if (z.reporting) return "回巢报信";
        if (z.raiding) {
            if (z.targetH != null && z.targetH.alive) return "夜袭追击" + H_NAMES[z.targetH.type];
            if (z.targetB != null && z.targetB.alive) return "夜袭攻击：" + B_NAMES[z.targetB.type];
            return "夜袭扑向殖民地";
        }
        if (z.targetH != null && z.targetH.alive) return "追击" + H_NAMES[z.targetH.type];
        if (z.targetB != null && z.targetB.alive) return "攻击建筑：" + B_NAMES[z.targetB.type];
        if (z.nest >= 0 && z.nest < portalCount && nestAlert[z.nest] > 0f) return "聚落遇袭，回防";
        if (dist(z.x, z.y, z.homeX, z.homeY) > 55f) return "返回聚落";
        return "守卫聚落";
    }

    public String zombieSummary(Zombie z) {
        if (z == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(Z_NAMES[z.type]).append(" Lv.").append(z.level).append(" · ")
                .append(z.alive ? "存活" : "已死亡").append("\n");
        if (z.alive) {
            sb.append("生命 ").append((int) Math.ceil(z.hp)).append("/").append((int) z.maxHp)
                    .append(" · 速度 ").append((int) z.speed).append("\n");
        }
        sb.append("攻击 ").append((int) Math.ceil(z.dmg)).append(" · 间隔 ")
                .append(String.format("%.2f", z.attackInterval)).append("s\n");
        sb.append("武器/攻击：").append(Z_WEAPONS[z.type]).append("\n");
        sb.append("状态：").append(zombieStatus(z)).append("\n");
        String role = z.level >= 5 ? "组队夜袭/优先拆箭塔兵营/重伤撤退"
                : (z.level >= 3 ? "巡逻/发现敌人回巢报信/绕障" : "聚落附近游荡/本能追击");
        sb.append("智力：Lv.").append(z.level).append(" ").append(role).append("\n");
        int nest = z.nest;
        if (nest >= 0 && nest < portalCount) {
            int guard = 0, totem = 0; boolean core = false;
            for (NestPart p : nestParts) {
                if (p.portal != nest || !p.alive) continue;
                if (p.kind == NEST_SPAWN) core = true;
                else if (p.kind == NEST_GUARD) guard++;
                else totem++;
            }
            sb.append("所属聚落：Lv.").append(nestLevel[nest]).append(" · 墓地")
                    .append(core ? "完好" : "已毁").append(" · 骨塔 ").append(guard)
                    .append(" · 图腾 ").append(totem).append("\n");
        }
        sb.append("离聚落 ").append((int) dist(z.x, z.y, z.homeX, z.homeY)).append(" 单位");
        return sb.toString();
    }

    // ================== 建造模式轮盘 ==================
    /** 轮盘建筑统一价格（木材） */
    public static int wheelCost(int type) {
        return (type >= TOWER && type <= FARM) ? B_COST[type] : B_MAT_COST[type];
    }

    public String wheelPlacementError(int type, float x, float y) {
        if (inBuildZone(x, y) == false) {
            if (type == DOCK) {
                int ci = world.continentAt(x, y);
                if (ci < 0 || !continentActive[ci]) return "码头要建在已殖民大陆的海边";
            } else {
                return "超出建造范围（多建民居、增加人口可扩大范围）";
            }
        }
        if (type >= TOWER && type <= FARM) return placementError(type, x, y);
        return specialPlacementError(type, x, y);
    }

    public boolean tryPlaceWheel(int type, float x, float y) {
        String err = wheelPlacementError(type, x, y);
        if (err != null) { say(err); return false; }
        if (type >= TOWER && type <= FARM) return tryPlace(type, x, y);
        return tryPlaceSpecial(type, x, y);
    }

    // ================== 远征殖民 ==================
    public String expeditionError() {
        boolean hasDock = false;
        for (Building b : buildings) if (b.alive && b.type == DOCK) { hasDock = true; break; }
        if (!hasDock) return "先建一座码头（创造模式）才能出海远征";
        boolean anyTarget = false;
        for (int c = 0; c < World.CONTINENTS; c++) if (!continentActive[c]) anyTarget = true;
        if (!anyTarget) return "所有大陆都已经殖民了";
        if (materials + 0.001f < EXPEDITION_MATERIALS) return "木材不足（远征需要 " + (int) EXPEDITION_MATERIALS + " 木材）";
        if (food + 0.001f < EXPEDITION_FOOD) return "食物不足（远征需要 " + (int) EXPEDITION_FOOD + " 食物）";
        return null;
    }

    public boolean startExpedition() {
        String err = expeditionError();
        if (err != null) { say(err); return false; }
        // 选一个未殖民大陆，再选离它最近的码头
        int bestCont = -1;
        float bestTotal = 1e9f;
        Building bestDock = null;
        for (int c = 0; c < World.CONTINENTS; c++) {
            if (continentActive[c]) continue;
            float sx = world.siteX[c], sy = world.siteY[c];
            for (Building b : buildings) {
                if (!b.alive || b.type != DOCK) continue;
                float d = dist(b.x, b.y, sx, sy);
                if (d < bestTotal) { bestTotal = d; bestCont = c; bestDock = b; }
            }
        }
        if (bestDock == null || bestCont < 0) return false;
        materials -= EXPEDITION_MATERIALS;
        food -= EXPEDITION_FOOD;
        Ship s = new Ship();
        s.x = bestDock.x; s.y = bestDock.y;
        s.tx = world.siteX[bestCont]; s.ty = world.siteY[bestCont];
        s.targetContinent = bestCont;
        s.speed = 150f;
        s.angle = (float) Math.atan2(s.ty - s.y, s.tx - s.x);
        ships.add(s);
        say("远征船出发，前往" + continentName(bestCont) + "！");
        return true;
    }

    private void updateShips(float dt) {
        for (int i = ships.size() - 1; i >= 0; i--) {
            Ship s = ships.get(i);
            float dx = s.tx - s.x, dy = s.ty - s.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            s.angle = (float) Math.atan2(dy, dx);
            float step = s.speed * dt;
            if (d <= step + 12f) {
                ships.remove(i);
                foundColony(s.targetContinent);
            } else {
                s.x += dx / d * step;
                s.y += dy / d * step;
            }
        }
    }

    private void foundColony(int ci) {
        if (ci < 0 || ci >= colonies.size()) return;
        Colony col = colonies.get(ci);
        if (col.founded) return;
        col.founded = true;
        continentActive[ci] = true;
        // 若目标点被占用/河湖阻挡，就近找可建位置
        float bx = col.x, by = col.y;
        if (siteError(TOWN_HALL, bx, by) != null) {
            boolean found = false;
            for (int r = 2; r <= 16 && !found; r++) {
                for (int a = 0; a < 16 && !found; a++) {
                    double ang = a * Math.PI / 8;
                    float xx = col.x + (float) Math.cos(ang) * r * World.TILE;
                    float yy = col.y + (float) Math.sin(ang) * r * World.TILE;
                    if (world.continentAt(xx, yy) == ci && siteError(TOWN_HALL, xx, yy) == null) {
                        bx = xx; by = yy; found = true;
                    }
                }
            }
        }
        col.x = bx; col.y = by;
        for (int i = trees.size() - 1; i >= 0; i--) if (dist(bx, by, trees.get(i).x, trees.get(i).y) < 100f) trees.remove(i);
        for (int i = decor.size() - 1; i >= 0; i--) if (dist(bx, by, decor.get(i).x, decor.get(i).y) < 100f) decor.remove(i);
        for (int i = berries.size() - 1; i >= 0; i--) if (dist(bx, by, berries.get(i).x, berries.get(i).y) < 100f) berries.remove(i);
        // 清除会挡住主建筑落点的树/装饰/浆果
        col.townHall = addBuildingRaw(TOWN_HALL, bx, by, 1f);
        // 新殖民地只带一座市政厅和最初几名拓荒者，之后慢慢建民居、农田、塔防
        for (int k = 0; k < 3; k++) spawnHuman(H_VILLAGER, col.townHall, bx + rng.nextFloat() * 40f - 20f, by + 12f + rng.nextFloat() * 10f);
        spawnHuman(H_SOLDIER, col.townHall, bx + rng.nextFloat() * 30f - 15f, by + 18f);
        seedResourcesAround(bx, by);
        relocatePortalsAway(bx, by, ci);
        rebuildNestParts();
        for (int i = 0; i < nestAlert.length; i++) nestAlert[i] = 0f;
        for (int i = 0; i < portalCount; i++) {
            if (portalContinent[i] == ci) nestSpawnTimer[i] = 12f + rng.nextFloat() * 8f;
        }
        // 新殖民地前的小路
        markRoadLine(bx, by, bx + 90f, by + 60f);
        markRoadLine(bx, by, bx - 90f, by + 60f);
        focusX = bx; focusY = by; focusPending = true;
        say("远征成功！在" + continentName(ci) + "建立了新殖民地");
        messageTime = 3.4f;
    }

    public int uncolonizedContinents() {
        int n = 0;
        for (int c = 0; c < World.CONTINENTS; c++) if (!continentActive[c]) n++;
        return n;
    }

    // ================== 僵尸聚落（持续缓慢出怪，无波次） ==================
    private float hpScaleFor(int w) {
        w = Math.max(1, w);
        return 1f + 0.12f * (w - 1) + 0.0025f * (w - 1) * (w - 1);
    }

    private float dmgScaleFor(int w) {
        w = Math.max(1, w);
        return 1f + 0.055f * (w - 1) + 0.0007f * w * w;
    }

    /** 僵尸聚落随时间慢慢扩建（Lv.1..6），并一个一个地慢慢走出僵尸；没有波次概念 */
    private void updateZombieNests(float dt) {
        int wantLevel = Math.min(6, 1 + (int) (gameTime / 80f));
        boolean grew = false;
        for (int i = 0; i < portalCount; i++) {
            if (!continentActive[portalContinent[i]]) continue;
            if (!nestCoreAlive(i)) continue;
            if (nestLevel[i] < wantLevel) {
                nestLevel[i] = wantLevel;
                grew = true;
                ensureNestPartsFor(i, wantLevel);
            }
        }
        if (grew) {
            say("僵尸聚落慢慢扩建到了 Lv." + wantLevel + "，骨堆越来越多……");
            messageTime = 2.6f;
        }
        for (int i = 0; i < portalCount; i++) {
            if (!continentActive[portalContinent[i]]) continue;
            if (!nestCoreAlive(i)) continue;
            if (nestAlert[i] > 0f) nestAlert[i] = Math.max(0f, nestAlert[i] - dt);
            nestSpawnTimer[i] -= dt;
            if (nestSpawnTimer[i] > 0f) continue;
            if (aliveZombies() >= MAX_ZOMBIES) { nestSpawnTimer[i] = 2.5f; continue; }
            int lvl = nestLevel[i];
            nestSpawnTimer[i] = Math.max(4.5f, 16f - 1.8f * (lvl - 1)) + rng.nextFloat() * 3f;
            spawnFromNest(i);
        }
    }

    private void spawnFromNest(int portal) {
        int lvl = nestLevel[portal];
        float r = rng.nextFloat();
        int type = Z_WALKER;
        if (lvl >= 4 && r < 0.15f) type = Z_SPITTER;
        else if (lvl >= 3 && r < 0.28f) type = Z_BRUTE;
        else if (lvl >= 2 && r < 0.46f) type = Z_RUNNER;
        int level = Math.min(6, lvl + (rng.nextFloat() < 0.25f ? 1 : 0));
        float sx = portalX[portal] + rng.nextFloat() * 44f - 22f;
        float sy = portalY[portal] - 6f - rng.nextFloat() * 16f;
        Zombie z = spawnZombieAt(type, sx, sy, 1, portalContinent[portal], level);
        z.nest = portal;
        z.homeX = portalX[portal];
        z.homeY = portalY[portal];
    }

    public Zombie spawnZombieAt(int type, float x, float y, int waveForStats, int continent) {
        return spawnZombieAt(type, x, y, waveForStats, continent, 1);
    }

    public Zombie spawnZombieAt(int type, float x, float y, int waveForStats, int continent, int level) {
        Zombie z = new Zombie();
        z.type = type;
        z.continent = continent;
        z.level = Math.max(1, Math.min(6, level));
        float hs = hpScaleFor(waveForStats);
        float ds = dmgScaleFor(waveForStats);
        float lvlHp = 1f + 0.16f * (z.level - 1);
        float lvlDmg = 1f + 0.12f * (z.level - 1);
        z.maxHp = Z_HP[type] * hs * lvlHp;
        z.hp = z.maxHp;
        z.dmg = Z_DMG[type] * ds * lvlDmg;
        z.speed = Math.min(Z_SPEED[type] * 1.2f, Z_SPEED[type] * (1f + 0.008f * (waveForStats - 1)));
        z.attackInterval = Z_INTERVAL[type];
        z.attackRange = Z_RANGE[type];
        z.radius = Z_RADIUS[type];
        z.x = x; z.y = y;
        z.homeX = x; z.homeY = y;
        z.wanderX = x; z.wanderY = y;
        z.wanderTimer = rng.nextFloat() * 2.5f;
        z.cooldown = rng.nextFloat() * 0.6f;
        z.retarget = rng.nextFloat() * 0.4f;
        z.animPhase = rng.nextFloat() * 6.28f;
        z.variant = rng.nextInt(3);
        z.slot = zombiesSpawnedTotal;
        z.nest = nearestNestIndex(continent, x, y);
        zombies.add(z);
        zombiesSpawnedTotal++;
        return z;
    }

    /** 测试/调试用：在世界任意位置生成僵尸（自动取所在大陆） */
    public Zombie spawnZombie(int type, float x, float y, int waveForStats) {
        return spawnZombieAt(type, x, y, waveForStats, world.continentAt(x, y));
    }

    // ================== 僵尸聚落建筑（分工：墓地出怪 / 骨塔守卫 / 图腾升级） ==================
    public static final int NEST_SPAWN = 0, NEST_GUARD = 1, NEST_TOTEM = 2;
    private static final float[][] NEST_GUARD_OFF = {{-54f, 0f}, {52f, -6f}, {-32f, 6f}};
    private static final float[][] NEST_TOTEM_OFF = {{34f, 8f}, {2f, 4f}};

    private void rebuildNestParts() {
        nestParts.clear();
        for (int i = 0; i < portalCount; i++) {
            ensureNestPartsFor(i, Math.max(1, nestLevel[i]));
        }
    }

    private void ensureNestPartsFor(int portal, int lvl) {
        if (portal < 0 || portal >= portalCount) return;
        int guards = 0, totems = 0;
        boolean hasCore = false;
        for (NestPart p : nestParts) {
            if (p.portal != portal) continue;
            if (p.kind == NEST_GUARD) guards++;
            else if (p.kind == NEST_TOTEM) totems++;
            else if (p.kind == NEST_SPAWN && p.alive) hasCore = true;
        }
        if (!hasCore) {
            // 只在该聚落的墓地从未被摧毁时补建主墓地
            boolean everCore = false;
            for (NestPart p : nestParts) if (p.portal == portal && p.kind == NEST_SPAWN) everCore = true;
            if (!everCore) addNestPart(portal, NEST_SPAWN, portalX[portal], portalY[portal]);
        }
        int needGuards = lvl >= 6 ? 3 : (lvl >= 4 ? 2 : (lvl >= 2 ? 1 : 0));
        int needTotems = lvl >= 5 ? 2 : (lvl >= 3 ? 1 : 0);
        while (guards < needGuards) {
            float[] off = NEST_GUARD_OFF[Math.min(guards, NEST_GUARD_OFF.length - 1)];
            addNestPart(portal, NEST_GUARD, portalX[portal] + off[0], portalY[portal] + off[1]);
            guards++;
        }
        while (totems < needTotems) {
            float[] off = NEST_TOTEM_OFF[Math.min(totems, NEST_TOTEM_OFF.length - 1)];
            addNestPart(portal, NEST_TOTEM, portalX[portal] + off[0], portalY[portal] + off[1]);
            totems++;
        }
    }

    private NestPart addNestPart(int portal, int kind, float x, float y) {
        NestPart p = new NestPart();
        p.portal = portal; p.kind = kind; p.x = x; p.y = y;
        p.maxHp = kind == NEST_SPAWN ? 260f : (kind == NEST_GUARD ? 150f : 110f);
        p.hp = p.maxHp;
        p.alive = true;
        nestParts.add(p);
        return p;
    }

    public boolean nestCoreAlive(int portal) {
        boolean any = false;
        for (NestPart p : nestParts) {
            if (p.portal != portal || p.kind != NEST_SPAWN) continue;
            any = true;
            if (p.alive) return true;
        }
        return !any; // 还没生成结构时按存活处理
    }

    public int nearestNestIndex(int continent, float x, float y) {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < portalCount; i++) {
            if (portalContinent[i] != continent) continue;
            float d = dist(portalX[i], portalY[i], x, y);
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private NestPart nearestNestPart(float x, float y, float range, int continent) {
        float best = range * range;
        NestPart found = null;
        for (NestPart p : nestParts) {
            if (!p.alive || p.portal < 0 || p.portal >= portalCount) continue;
            if (portalContinent[p.portal] != continent) continue;
            float dx = p.x - x, dy = p.y - y;
            float d2 = dx * dx + dy * dy;
            if (d2 <= best) { best = d2; found = p; }
        }
        return found;
    }

    public void damageNestPart(NestPart p, float dmg) {
        if (p == null || !p.alive) return;
        p.hp -= dmg;
        p.hitFlash = 0.14f;
        alertNest(p.portal, 8f);
        if (p.hp <= 0f) {
            p.hp = 0f; p.alive = false;
            String nm = p.kind == NEST_SPAWN ? "墓地" : (p.kind == NEST_GUARD ? "骨塔" : "图腾");
            say("摧毁了僵尸聚落的一处" + nm + "！");
            addDust(p.x, p.y - 12f, 6);
            for (int i = 0; i < 4; i++) addParticle(PART_ICHOR, p.x + rng.nextFloat() * 20f - 10f,
                    p.y - 12f, rng.nextFloat() * 20f - 10f, -10f - rng.nextFloat() * 12f);
        }
    }

    public Human spawnHuman(int type, Building home, float x, float y) {
        Human h = new Human();
        h.type = type;
        h.home = home;
        h.homeX = home != null ? home.x : x;
        h.homeY = home != null ? home.y + 12f : y;
        h.continent = world.continentAt(x, y);
        if (type == H_SOLDIER) {
            h.maxHp = 78f * (1f + 0.08f * era); h.dmg = 10f; h.speed = 56f; h.attackInterval = 0.72f; h.radius = 11f;
        } else if (type == H_HUNTER) {
            h.maxHp = 62f * (1f + 0.08f * era); h.dmg = 12f; h.speed = 55f; h.attackInterval = 0.8f; h.radius = 11f;
        } else if (type == H_SCHOLAR) {
            h.maxHp = 28f; h.dmg = 0f; h.speed = 26f; h.attackInterval = 1f; h.radius = 9f;
        } else {
            h.maxHp = 26f; h.dmg = 0f; h.speed = 34f; h.attackInterval = 1f; h.radius = 9f;
        }
        h.hp = h.maxHp;
        h.x = x; h.y = y;
        h.wanderX = h.homeX; h.wanderY = h.homeY + rng.nextFloat() * 30f;
        h.wanderTimer = 1f + rng.nextFloat() * 3f;
        h.animT = rng.nextFloat() * 5f;
        h.retarget = rng.nextFloat() * 0.3f;
        h.variant = rng.nextInt(4);
        humans.add(h);
        return h;
    }

    private Animal spawnAnimal(int type, float x, float y, boolean wild, Building home) {
        Animal a = new Animal();
        a.type = type;
        a.variant = rng.nextInt(2);
        a.wild = wild;
        a.home = home;
        a.x = clamp(x, 4f, worldW - 4f);
        a.y = clamp(y, 4f, worldH - 4f);
        a.homeX = home != null ? home.x : a.x;
        a.homeY = home != null ? home.y : a.y;
        a.maxHp = A_HP[type];
        a.hp = a.maxHp;
        a.speed = A_SPEED[type];
        a.radius = A_RADIUS[type];
        a.continent = world.continentAt(a.x, a.y);
        a.wanderX = a.x; a.wanderY = a.y;
        a.wanderTimer = rng.nextFloat() * 3f;
        a.animT = rng.nextFloat() * 5f;
        animals.add(a);
        return a;
    }

    // ================== 主循环 ==================
    public void update(float dt) {
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;
        gameTime += dt;
        if (messageTime > 0f) messageTime -= dt;
        if (foodWarnTimer > 0f) foodWarnTimer -= dt;
        updateWeather(dt);
        if (awaitingMain) {
            // 还没放主建筑：只有动物、树和果子随时间变化，不刷僵尸也不消耗食物
            updateTrees(dt);
            updateBerries(dt);
            updateAnimals(dt);
            updateEffects(dt);
            return;
        }

        // 资源不再自动每秒增长：木材靠村民砍树、食物靠村民收获/猎人打猎，人口按秒消耗食物
        food -= foodConsumptionPerSec() * dt;
        if (food < 0f) food = 0f;
        if (food < 3f && foodWarnTimer <= 0f && population() >= 6) {
            foodWarnTimer = 22f;
            say("食物不足：村民会放下砍树先去农田/牧场收获，人口增长与征兵暂停");
        }
        checkEraAdvance();
        updateCrisis(dt);
        updateRaids(dt);
        updateMaintenance(dt);
        if (alarmTime > 0f) alarmTime = Math.max(0f, alarmTime - dt);
        int scholars = countHumans(H_SCHOLAR);
        if (scholars > 0) {
            researchPoints += scholars * SCHOLAR_RESEARCH_PER_SEC * researchRateMul() * dt;
        }
        updateTech(dt);

        updateZombieNests(dt);
        updateBuildings(dt);
        updateRoads(dt);
        updateShips(dt);
        updateHumans(dt);
        separateHumans();
        updateTrees(dt);
        updateBerries(dt);
        updateAnimals(dt);
        updateZombies(dt);
        updateProjectiles(dt);
        updateInfections(dt);
        separateZombies();
        removeDead();
        updateEffects(dt);
    }

    private void checkEraAdvance() {
        while (era + 1 < ERA_NAMES.length && population() >= ERA_POP_REQ[era + 1]
                && houseCount() >= ERA_HOUSE_REQ[era + 1]
                && hasTech(ERA_TECH_REQ[era + 1])) {
            era++;
            say("进入" + ERA_NAMES[era] + "！工具升级为" + ERA_TOOLS[era] + "，新的时代危机也在路上……");
            messageTime = 4f;
            // 新时代尽快迎来属于这个时代的危机
            if (crisisKind == CRISIS_NONE) crisisCooldown = Math.min(crisisCooldown, 10f);
            addDust(townHallX, townHallY - 20f, 8);
            for (int i = 0; i < 5; i++) addParticle(PART_SPARK, townHallX + rng.nextFloat() * 60f - 30f,
                    townHallY - 40f - rng.nextFloat() * 30f, rng.nextFloat() * 10f - 5f, -14f);
        }
    }

    // ================== 土路 ==================
    private void updateRoads(float dt) {
        if (road == null) return;
        if (roadCount >= MAX_ROAD_CELLS) return;
        // 土路是村民自发修的，不消耗木材（之前每 2~4 秒偷偷扣 1 木材，玩家看不到原因）
        roadTimer -= dt;
        if (roadTimer > 0f) return;
        roadTimer = 2.4f + rng.nextFloat() * 1.4f;
        int bestIdx = -1;
        float bestScore = -1e9f;
        for (int r = 1; r < roadRows - 1; r++) {
            for (int c = 1; c < roadCols - 1; c++) {
                int idx = r * roadCols + c;
                if (road[idx] != 0) continue;
                boolean adj = road[idx - 1] != 0 || road[idx + 1] != 0
                        || road[idx - roadCols] != 0 || road[idx + roadCols] != 0;
                if (!adj) continue;
                byte ter = world.terrainCell(c, r);
                if (ter != World.GRASS && ter != World.FOREST && ter != World.BEACH && ter != World.RIVER) continue;
                float cx = c * World.TILE + World.TILE * 0.5f, cy = r * World.TILE + World.TILE * 0.5f;
                if (world.continentAt(cx, cy) < 0) continue;
                float nearest = 1e9f;
                for (Building b : buildings) {
                    if (!b.alive) continue;
                    float d = dist(cx, cy, b.x, b.y);
                    if (d < nearest) nearest = d;
                }
                float score = rng.nextFloat() * 22f - nearest * 0.04f;
                if (score > bestScore) { bestScore = score; bestIdx = idx; }
            }
        }
        if (bestIdx < 0) return;
        int bc = bestIdx % roadCols, br = bestIdx / roadCols;
        byte ter = world.terrainCell(bc, br);
        if (ter == World.RIVER) world.setTerrainCell(bc, br, World.BRIDGE);
        road[bestIdx] = 1;
        roadCount++;
        roadEvents.add(new int[]{bc, br});
        addDust(bc * World.TILE + 12f, br * World.TILE + 12f, 2);
    }

    // ================== 建筑逻辑 ==================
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
                    Zombie z = nearestZombie(b.x, b.centerY(), 200f, b.continent);
                    NestPart np = z == null ? nearestNestPart(b.x, b.y, 200f, b.continent) : null;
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
                    } else if (np != null) {
                        Projectile p = new Projectile();
                        p.kind = PROJ_ARROW;
                        p.x = b.x; p.y = b.y - B_SPRITE_H[TOWER] * 0.74f;
                        p.speed = 400f; p.dmg = 13f * toolMul();
                        p.targetN = np;
                        p.tx = np.x; p.ty = np.y;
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
                    if (food >= 5f && ownHumans(b, H_SOLDIER) < 2 && countHumans(H_SOLDIER) < 10) {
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
                    if (food >= 5f && ownHumans(b, H_VILLAGER) < 2 && countHumans(H_VILLAGER) < 16) {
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
                        if (!z.alive || z.continent != b.continent) continue;
                        float dx = z.x - bx, dy = z.y - by;
                        if (dx * dx + dy * dy <= 62f * 62f) damageZombie(z, 1.6f * toolMul());
                    }
                    if (rng.nextFloat() < 0.5f) {
                        addParticle(PART_EMBER, bx + rng.nextFloat() * 12f - 6f, b.y - 34f,
                                rng.nextFloat() * 12f - 6f, -18f - rng.nextFloat() * 14f);
                    }
                }
            } else if (b.type == RANCH) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    int own = 0;
                    for (Animal a : animals) if (a.alive && a.home == b) own++;
                    if (own < 3 && animals.size() < 700) {
                        int t = A_COW + rng.nextInt(3);
                        spawnAnimal(t, b.x + rng.nextFloat() * 30f - 15f, b.y + 8f + rng.nextFloat() * 10f, false, b);
                        addDust(b.x, b.y - 6f, 2);
                        b.actionTimer = 12f;
                    } else {
                        b.actionTimer = 2.5f;
                    }
                }
            } else if (b.type == HUNTER_LODGE) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    if (food >= 2f && ownHumans(b, H_HUNTER) < 1 && countHumans(H_HUNTER) < 5) {
                        spawnHuman(H_HUNTER, b, b.x + rng.nextFloat() * 26f - 13f, b.y + 8f + rng.nextFloat() * 8f);
                        addDust(b.x, b.y - 6f, 2);
                        b.actionTimer = 15f;
                    } else {
                        b.actionTimer = 2f;
                    }
                }
            } else if (b.type == ACADEMY) {
                b.actionTimer -= dt;
                if (b.actionTimer <= 0f) {
                    if (ownHumans(b, H_SCHOLAR) < 1) {
                        spawnHuman(H_SCHOLAR, b, b.x + rng.nextFloat() * 26f - 13f, b.y + 8f + rng.nextFloat() * 8f);
                        addDust(b.x, b.y - 6f, 2);
                        b.actionTimer = 20f;
                    } else {
                        b.actionTimer = 2f;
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

    private Zombie nearestZombie(float x, float y, float range, int continent) {
        float best = range * range;
        Zombie bestZ = null;
        for (Zombie z : zombies) {
            if (!z.alive || z.continent != continent) continue;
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
            // 旧存档/被挤进障碍时，先把单位推出山体/水域，避免永久卡住
            if (!canStand(h.x, h.y, h.radius * 0.45f)) unstuckHuman(h);
            if (h.hitFlash > 0f) h.hitFlash -= dt;
            if (h.attackAnim > 0f) h.attackAnim -= dt;
            if (h.cooldown > 0f) h.cooldown -= dt;
            float ox = h.x, oy = h.y;
            if (h.type == H_SOLDIER) updateSoldier(h, dt);
            else if (h.type == H_HUNTER) updateHunter(h, dt);
            else if (h.type == H_SCHOLAR) updateScholar(h, dt);
            else updateVillager(h, dt);
            // 只有真的在走时才播放行走两帧动画；站桩/工作时不会原地抽搐
            if (Math.abs(h.x - ox) > 0.0001f || Math.abs(h.y - oy) > 0.0001f) h.animT += dt;
        }
    }

    /** 村民之间保持身体间距，不再叠在一起同步砍树/采果 */
    private void separateHumans() {
        int n = humans.size();
        for (int i = 0; i < n; i++) {
            Human a = humans.get(i);
            if (!a.alive) continue;
            for (int j = i + 1; j < n; j++) {
                Human b = humans.get(j);
                if (!b.alive || a.continent != b.continent) continue;
                float dx = b.x - a.x, dy = b.y - a.y;
                float min = (a.radius + b.radius) * 0.95f;
                float d2 = dx * dx + dy * dy;
                if (d2 >= min * min) continue;
                float d = (float) Math.sqrt(d2);
                if (d < 0.01f) { dx = 1f; dy = 0f; d = 1f; }
                float push = (min - d) * 0.5f;
                dx /= d; dy /= d;
                float ax = clamp(a.x - dx * push, 6f, worldW - 6f);
                float ay = clamp(a.y - dy * push, 6f, worldH - 6f);
                float bx = clamp(b.x + dx * push, 6f, worldW - 6f);
                float by = clamp(b.y + dy * push, 6f, worldH - 6f);
                if (canStand(ax, ay, a.radius * 0.4f)) { a.x = ax; a.y = ay; }
                if (canStand(bx, by, b.radius * 0.4f)) { b.x = bx; b.y = by; }
            }
        }
    }

    /** 带地形阻挡的移动：全方向走不通时尝试沿 x / y 滑动。返回是否移动。 */
    private boolean moveHuman(Human h, float dx, float dy) {
        float r = h.radius * 0.55f;
        float nx = h.x + dx, ny = h.y + dy;
        nx = clamp(nx, 6f, worldW - 6f);
        ny = clamp(ny, 6f, worldH - 6f);
        if (canStand(nx, ny, r)) { h.x = nx; h.y = ny; return true; }
        if (canStand(nx, h.y, r)) { h.x = nx; return true; }
        if (canStand(h.x, ny, r)) { h.y = ny; return true; }
        return false;
    }

    /** 把卡进山体/水里的角色螺旋搜索推出到最近可站立点 */
    private void unstuckHuman(Human h) {
        for (int ring = 1; ring <= 12; ring++) {
            float rr = ring * 8f;
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8.0 + ring * 0.3;
                float nx = clamp(h.x + (float) Math.cos(a) * rr, 8f, worldW - 8f);
                float ny = clamp(h.y + (float) Math.sin(a) * rr, 8f, worldH - 8f);
                if (canStand(nx, ny, h.radius * 0.45f)) {
                    h.x = nx; h.y = ny;
                    return;
                }
            }
        }
    }

    /** 报警逃跑时用带绕障的移动，避免被山/水挡住而在原地抖动 */
    private boolean steerHuman(Human h, float tx, float ty, float step) {
        float dx = tx - h.x, dy = ty - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < 0.001f || step <= 0f) return false;
        if (dx > 0.5f) h.facing = 1f; else if (dx < -0.5f) h.facing = -1f;
        float base = (float) Math.atan2(dy, dx);
        float[] offs = {0f, 0.5f, -0.5f, 1.0f, -1.0f, 1.5f, -1.5f, 2.0f, -2.0f};
        for (int i = 0; i < offs.length; i++) {
            float a = base + offs[i];
            float nx = clamp(h.x + (float) Math.cos(a) * step, 6f, worldW - 6f);
            float ny = clamp(h.y + (float) Math.sin(a) * step, 6f, worldH - 6f);
            if (canStand(nx, ny, h.radius * 0.55f)) {
                h.x = nx; h.y = ny;
                return true;
            }
        }
        return moveHuman(h, dx / d * step * 0.5f, dy / d * step * 0.5f);
    }

    private boolean clearLine(float x0, float y0, float x1, float y1, float r) {
        float dx = x1 - x0, dy = y1 - y0;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) (d / 7f));
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            if (!canStand(x0 + dx * t, y0 + dy * t, r)) return false;
        }
        return true;
    }

    /** 网格 BFS 寻路：给报警的村民/士兵绕过山体和水域，返回格子中心路径点 */
    private ArrayList<float[]> findPath(float sx, float sy, float gx, float gy, float r) {
        ArrayList<float[]> path = new ArrayList<float[]>();
        int cols = world.cols, rows = world.rows;
        int sc = Math.max(0, Math.min(cols - 1, (int) (sx / World.TILE)));
        int sr = Math.max(0, Math.min(rows - 1, (int) (sy / World.TILE)));
        float[] goal = standPointNear(gx, gy, r);
        int gc = Math.max(0, Math.min(cols - 1, (int) (goal[0] / World.TILE)));
        int gr = Math.max(0, Math.min(rows - 1, (int) (goal[1] / World.TILE)));
        int start = sr * cols + sc, target = gr * cols + gc;
        if (start == target) {
            path.add(new float[]{goal[0], goal[1]});
            return path;
        }
        boolean[] seen = new boolean[cols * rows];
        int[] prev = new int[cols * rows];
        java.util.Arrays.fill(prev, -1);
        ArrayDeque<Integer> q = new ArrayDeque<Integer>();
        q.add(start); seen[start] = true;
        int visited = 0;
        int[] dc = {1, -1, 0, 0}, dr = {0, 0, 1, -1};
        boolean found = false;
        while (!q.isEmpty() && visited++ < 30000) {
            int cur = q.poll();
            if (cur == target) { found = true; break; }
            int cc = cur % cols, cr = cur / cols;
            for (int k = 0; k < 4; k++) {
                int nc = cc + dc[k], nr = cr + dr[k];
                if (nc < 0 || nr < 0 || nc >= cols || nr >= rows) continue;
                int ni = nr * cols + nc;
                if (seen[ni]) continue;
                if (ni != target) {
                    float wx = (nc + 0.5f) * World.TILE, wy = (nr + 0.5f) * World.TILE;
                    if (!canStand(wx, wy, r)) continue;
                }
                seen[ni] = true;
                prev[ni] = cur;
                q.add(ni);
            }
        }
        if (!found) return path;
        ArrayList<int[]> cells = new ArrayList<int[]>();
        int cur = target;
        while (cur >= 0) {
            cells.add(new int[]{cur % cols, cur / cols});
            if (cur == start) break;
            cur = prev[cur];
        }
        // 反转并从起点之后开始
        for (int i = cells.size() - 2; i >= 0; i--) {
            int[] cell = cells.get(i);
            path.add(new float[]{(cell[0] + 0.5f) * World.TILE, (cell[1] + 0.5f) * World.TILE});
        }
        if (!path.isEmpty()) path.set(path.size() - 1, new float[]{goal[0], goal[1]});
        return path;
    }

    /** 直线可走就直接走，被山/水挡住则按 BFS 路径绕行；方向稳定不抽搐 */
    private boolean moveHumanToward(Human h, float tx, float ty, float step, float dt) {
        float dx = tx - h.x, dy = ty - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < 0.001f) return false;
        float r = h.radius * 0.55f;
        if (clearLine(h.x, h.y, tx, ty, r)) {
            if (dx > 0.5f) h.facing = 1f; else if (dx < -0.5f) h.facing = -1f;
            return moveHuman(h, dx / d * Math.min(step, d), dy / d * Math.min(step, d));
        }
        if (h.path == null || h.path.isEmpty() || h.pathTimer <= 0f
                || dist(h.pathGoalX, h.pathGoalY, tx, ty) > 28f) {
            h.path = findPath(h.x, h.y, tx, ty, r);
            h.pathIdx = 0;
            h.pathTimer = 1.4f;
            h.pathGoalX = tx; h.pathGoalY = ty;
        } else {
            h.pathTimer -= dt;
        }
        if (h.path == null || h.path.isEmpty()) {
            return steerHuman(h, tx, ty, step);
        }
        while (h.pathIdx < h.path.size()) {
            float[] wp = h.path.get(h.pathIdx);
            if (dist(h.x, h.y, wp[0], wp[1]) > 11f) break;
            h.pathIdx++;
        }
        if (h.pathIdx >= h.path.size()) {
            h.pathTimer = 0f;
            return steerHuman(h, tx, ty, step);
        }
        float[] wp = h.path.get(h.pathIdx);
        float wx = wp[0] - h.x, wy = wp[1] - h.y;
        float wd = (float) Math.sqrt(wx * wx + wy * wy);
        if (wd < 0.001f) { h.pathIdx++; return true; }
        if (wx > 0.5f) h.facing = 1f; else if (wx < -0.5f) h.facing = -1f;
        float st = Math.min(step, wd);
        if (moveHuman(h, wx / wd * st, wy / wd * st)) return true;
        h.pathTimer = 0f;
        return steerHuman(h, tx, ty, step);
    }

    /** 直线路径上是否没有海水阻挡（村民/士兵没有寻路，用来过滤隔海的无效目标） */
    private boolean walkableLine(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) (d / 8f));
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            if (!world.isWalkable(x0 + dx * t, y0 + dy * t)) return false;
        }
        return true;
    }

    private boolean moveZombie(Zombie z, float dx, float dy) {
        float nx = z.x + dx, ny = z.y + dy;
        nx = clamp(nx, 6f, worldW - 6f);
        ny = clamp(ny, 6f, worldH - 6f);
        if (world.isWalkable(nx, ny)) { z.x = nx; z.y = ny; return true; }
        if (world.isWalkable(nx, z.y)) { z.x = nx; return true; }
        if (world.isWalkable(z.x, ny)) { z.y = ny; return true; }
        return false;
    }

    private void updateSoldier(Human h, float dt) {
        float speedMul = humanSpeedMul(h.x, h.y);
        // 哨位：始终守自己的兵营/市政厅（集结点已取消），只在附近巡逻守备
        float postX = h.homeX, postY = h.homeY + (h.home != null ? 14f : 0f);
        h.retarget -= dt;
        if (h.target != null) {
            Zombie z = h.target;
            if (!z.alive
                    || dist(h.x, h.y, z.x, z.y) > 380f
                    || dist(postX, postY, z.x, z.y) > SOLDIER_SIGHT + 40f
                    || dist(postX, postY, h.x, h.y) > SOLDIER_LEASH + 40f) {
                h.target = null; // 目标离哨位太远：不追，回去守家
            }
        }
        if (h.retarget <= 0f) {
            h.retarget = 0.35f + rng.nextFloat() * 0.15f;
            // 已有有效目标时不频繁清空重选，避免尸潮时左右抽搐
            if (h.target == null) h.targetNest = null;
            if (h.target == null && h.targetNest == null
                    && dist(postX, postY, h.x, h.y) <= SOLDIER_LEASH + 20f) {
                float bestD = Float.MAX_VALUE;
                for (Zombie z : zombies) {
                    if (!z.alive || z.continent != h.continent) continue;
                    if (dist(postX, postY, z.x, z.y) > SOLDIER_SIGHT) continue;
                    float d = dist(h.x, h.y, z.x, z.y);
                    if (d > SOLDIER_SIGHT * 1.3f) continue;
                    if (d < bestD) { bestD = d; h.target = z; }
                }
                if (h.target == null) {
                    NestPart np = nearestNestPart(postX, postY, SOLDIER_SIGHT, h.continent);
                    if (np != null && dist(postX, postY, np.x, np.y) <= SOLDIER_LEASH) h.targetNest = np;
                }
            }
        }
        // 村民报信/警报：士兵在哨位拴绳范围内前往查看并迎战
        if (h.target == null && h.targetNest == null && alarmTime > 0f && alarmContinent == h.continent) {
            float dx = alarmX - postX, dy = alarmY - postY;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 0.001f) {
                float reach = Math.min(d, SOLDIER_LEASH);
                float tx = postX + dx / d * reach;
                float ty = postY + dy / d * reach;
                if (dist(h.x, h.y, tx, ty) > 18f) {
                    if (moveHumanToward(h, tx, ty, h.speed * 0.9f * speedMul * dt, dt)) return;
                    return;
                } else {
                    // 到达查看点后原地戒备，不再巡逻离开/抽搐
                    return;
                }
            }
        }
        if (h.targetNest != null) {
            NestPart np = h.targetNest;
            if (!np.alive || dist(postX, postY, np.x, np.y) > SOLDIER_SIGHT + 40f
                    || dist(postX, postY, h.x, h.y) > SOLDIER_LEASH + 40f) {
                h.targetNest = null;
            } else {
                float dx = np.x - h.x, dy = np.y - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                float reach = 16f + 14f;
                if (d > reach) {
                    float step = Math.min(h.speed * speedMul * dt, d - reach);
                    if (d > 0.001f && dist(h.x + dx / d * step, h.y + dy / d * step, postX, postY) <= SOLDIER_LEASH) {
                        moveHuman(h, dx / d * step, dy / d * step);
                    }
                } else if (h.cooldown <= 0f) {
                    h.cooldown = h.attackInterval;
                    h.attackAnim = 0.2f;
                    damageNestPart(np, h.dmg * toolMul() * techSoldierDamageMul());
                }
                return;
            }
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
                    moveHumanToward(h, z.x, z.y, step, dt);
                }
            } else if (h.cooldown <= 0f) {
                h.cooldown = h.attackInterval;
                h.attackAnim = 0.2f;
                damageZombie(z, h.dmg * toolMul() * techSoldierDamageMul());
            }
        } else {
            updateSoldierPatrol(h, dt, speedMul, postX, postY);
        }
    }

    /** 士兵空闲时在哨位周围慢速巡逻（以前原地站着像木头） */
    private void updateSoldierPatrol(Human h, float dt, float speedMul, float postX, float postY) {
        float dPost = dist(h.x, h.y, postX, postY);
        if (dPost > SOLDIER_LEASH + 30f) {
            // 离哨位太远（比如集结点换了）：先走回哨位
            float dx = postX - h.x, dy = postY - h.y;
            float step = Math.min(h.speed * 0.8f * speedMul * dt, dPost - 10f);
            if (dPost > 0.001f) moveHuman(h, dx / dPost * step, dy / dPost * step);
            h.facing = dx < 0 ? -1f : 1f;
            h.patrolTimer = 0f;
            return;
        }
        h.patrolTimer -= dt;
        float dWay = dist(h.x, h.y, h.patrolX, h.patrolY);
        if (h.patrolTimer <= 0f || dWay < 8f) {
            h.patrolTimer = 2.6f + rng.nextFloat() * 3.2f;
            h.patrolX = h.x; h.patrolY = h.y;
            for (int k = 0; k < 8; k++) {
                float ang = rng.nextFloat() * 6.2832f;
                float rr = 40f + rng.nextFloat() * 75f;
                float wx = postX + (float) Math.cos(ang) * rr;
                float wy = postY + (float) Math.sin(ang) * rr * 0.75f;
                if (world.continentAt(wx, wy) != h.continent) continue;
                if (!world.isWalkable(wx, wy) || world.isOcean(wx, wy)) continue;
                if (!walkableLine(h.x, h.y, wx, wy)) continue;
                h.patrolX = wx; h.patrolY = wy;
                break;
            }
        }
        float dx = h.patrolX - h.x, dy = h.patrolY - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 4f) {
            float step = Math.min(h.speed * 0.42f * speedMul * dt, d);
            if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
            if (Math.abs(dx) > 1f) h.facing = dx < 0 ? -1f : 1f;
        } else if (h.patrolTimer > 0.6f) {
            h.patrolTimer = 0.6f;
        }
    }

    private void moveIdleHuman(Human h, float dt, float speedMul) {
        float tx = h.homeX, ty = h.homeY + (h.home != null ? 14f : 0f);
        float dx = tx - h.x, dy = ty - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 14f) {
            float step = Math.min(h.speed * 0.8f * speedMul * dt, d - 10f);
            moveHuman(h, dx / d * step, dy / d * step);
            h.facing = dx < 0 ? -1f : 1f;
        }
    }

    private void updateHunter(Human h, float dt) {
        float speedMul = humanSpeedMul(h.x, h.y);
        h.retarget -= dt;
        // 优先自卫：近处有僵尸
        Zombie near = nearestZombie(h.x, h.y, 100f, h.continent);
        if (near != null) {
            h.target = near;
            h.targetAnimal = null;
            float dx = near.x - h.x, dy = near.y - h.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            h.facing = dx < 0 ? -1f : 1f;
            float reach = 15f + near.radius;
            if (d > reach) {
                float step = Math.min(h.speed * speedMul * dt, d - reach);
                if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
            } else if (h.cooldown <= 0f) {
                h.cooldown = h.attackInterval;
                h.attackAnim = 0.2f;
                damageZombie(near, h.dmg * 0.7f * toolMul());
            }
            return;
        }
        h.target = null;
        if (h.targetAnimal != null && (!h.targetAnimal.alive || !h.targetAnimal.wild
                || dist(h.x, h.y, h.targetAnimal.x, h.targetAnimal.y) > 420f
                || h.targetAnimal.continent != h.continent)) {
            h.targetAnimal = null;
        }
        if (h.targetAnimal == null || h.retarget <= 0f) {
            h.retarget = 0.5f;
            Animal best = null;
            float bestD = 360f * 360f;
            for (Animal a : animals) {
                if (!a.alive || !a.wild || a.continent != h.continent) continue;
                float dx = a.x - h.x, dy = a.y - h.y;
                float d2 = dx * dx + dy * dy;
                if (d2 < bestD) { bestD = d2; best = a; }
            }
            h.targetAnimal = best;
        }
        if (h.targetAnimal != null) {
            Animal a = h.targetAnimal;
            float dx = a.x - h.x, dy = a.y - h.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            h.facing = dx < 0 ? -1f : 1f;
            float reach = 16f + a.radius;
            if (d > reach) {
                float step = Math.min(h.speed * speedMul * dt, d - reach);
                if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
            } else if (h.cooldown <= 0f) {
                h.cooldown = h.attackInterval;
                h.attackAnim = 0.2f;
                damageAnimal(a, h.dmg * toolMul());
            }
        } else {
            moveIdleHuman(h, dt, speedMul);
        }
    }

    /** 各时代的科研人员（长老/巫祝/史官/学者）：在学宫附近慢慢走动，活着就贡献研究点 */
    private void updateScholar(Human h, float dt) {
        float speedMul = humanSpeedMul(h.x, h.y);
        float cx = h.home != null ? h.home.x : h.homeX;
        float cy = h.home != null ? h.home.y : h.homeY;
        h.wanderTimer -= dt;
        if (h.wanderTimer <= 0f) {
            h.wanderTimer = 2.6f + rng.nextFloat() * 3.2f;
            for (int k = 0; k < 6; k++) {
                float ang = rng.nextFloat() * 6.2832f;
                float rr = 16f + rng.nextFloat() * 46f;
                float wx = cx + (float) Math.cos(ang) * rr;
                float wy = cy + (float) Math.sin(ang) * rr * 0.8f;
                if (world.continentAt(wx, wy) != h.continent) continue;
                if (!world.isWalkable(wx, wy) || world.isOcean(wx, wy)) continue;
                if (!walkableLine(h.x, h.y, wx, wy)) continue;
                h.wanderX = wx; h.wanderY = wy;
                break;
            }
        }
        float dx = h.wanderX - h.x, dy = h.wanderY - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 4f) {
            float step = Math.min(h.speed * speedMul * dt, d);
            if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
            if (Math.abs(dx) > 0.5f) h.facing = dx < 0 ? -1f : 1f;
        }
    }

    private void updateVillager(Human h, float dt) {
        float speedMul = humanSpeedMul(h.x, h.y);
        // 遇到僵尸：不再原地左右抽搐逃跑，而是固定跑去最近的士兵/兵营/市政厅报信
        Zombie threat = nearestZombie(h.x, h.y, 120f, h.continent);
        if (threat != null) {
            h.dangerX = threat.x;
            h.dangerY = threat.y;
            if (!h.reporting) {
                h.reporting = true;
                h.reported = false;
                h.alertTimer = 6f;
                h.guardTimer = 0f;
                h.path = null;
                h.pathTimer = 0f;
                h.jobState = 0;
                h.targetTree = null;
                h.targetSeed = null;
                h.targetBerry = null;
                h.workB = null;
            }
            h.alertTimer = Math.max(h.alertTimer, 4f);
        } else if (h.reporting) {
            h.alertTimer -= dt;
            if (h.alertTimer <= 0f) {
                h.reporting = false;
                h.reported = false;
                h.jobState = 0;
                h.path = null;
                h.pathTimer = 0f;
            }
        }
        if (h.reporting) {
            if (!h.reported) {
                h.guardTimer -= dt;
                if (h.guardTimer <= 0f) {
                    h.guardTimer = 1.2f;
                    pickGuardPoint(h);
                }
                float dg = dist(h.x, h.y, h.guardX, h.guardY);
                if (dg > 26f) {
                    // 直线被山/水挡住时用 BFS 绕行，不再卡在山脚抖
                    moveHumanToward(h, h.guardX, h.guardY, h.speed * 1.05f * speedMul * dt, dt);
                } else {
                    // 只有真正跑到士兵/兵营面前才发出警报，士兵不会提前离开哨位
                    h.reported = true;
                    raiseAlarm(h.dangerX, h.dangerY, h.continent);
                }
            } else {
                float dg = dist(h.x, h.y, h.guardX, h.guardY);
                if (dg > 34f) moveHumanToward(h, h.guardX, h.guardY, h.speed * 0.9f * speedMul * dt, dt);
                else if (threat != null) h.facing = threat.x < h.x ? -1f : 1f;
            }
            return;
        }
        // 村民没有寻路，可能卡在水边/岩石旁一直走不到目标：1.4 秒几乎没位移就放弃目标并记入黑名单
        int js = h.jobState;
        if (js == 1 || js == 3 || js == 4 || js == 5 || js == 7) {
            if (h.stuckTime <= 0f) { h.stuckX = h.x; h.stuckY = h.y; }
            h.stuckTime += dt;
            if (h.stuckTime >= 1.4f) {
                boolean stuck = dist(h.x, h.y, h.stuckX, h.stuckY) < 5f;
                h.stuckTime = 0.0001f;
                h.stuckX = h.x; h.stuckY = h.y;
                if (stuck) { abandonVillagerJob(h); return; }
            }
        } else {
            h.stuckTime = 0f;
        }
        switch (h.jobState) {
            case 0:
                chooseVillagerJob(h);
                break;
            case 1: { // 走向树
                Tree t = h.targetTree;
                if (t == null || !t.alive || t.falling || t.grow < TREE_GROW_TIME || t.avoidUntil > gameTime) { h.jobState = 0; break; }
                float dx = t.x - h.x, dy = t.y - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                float reach = 16f + (t.big ? 10f : 4f);
                if (d > reach) {
                    float step = Math.min(h.speed * speedMul * dt, d - reach);
                    if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
                } else {
                    h.jobState = 2;
                    h.workTimer = 0.2f;
                    h.attackAnim = 0.2f;
                }
                break;
            }
            case 2: { // 砍树
                Tree t = h.targetTree;
                if (t == null || !t.alive || t.falling) { h.jobState = 0; break; }
                h.workTimer -= dt;
                if (h.workTimer <= 0f) {
                    t.chops++;
                    t.shake = Math.max(t.shake, 0.12f);
                    t.hurtFlash = 0.16f; // 每砍一下，树身发一下白光
                    h.attackAnim = 0.2f;
                    addParticle(PART_DUST, t.x + rng.nextFloat() * 12f - 6f, t.y - 20f,
                            rng.nextFloat() * 16f - 8f, -8f - rng.nextFloat() * 8f);
                    if (t.chops >= 3) {
                        // 砍够 3 下：先播放倒下过场动画，结束后再结算木材/种子
                        t.falling = true;
                        t.fallT = 0f;
                        h.targetTree = null;
                        h.jobState = 0;
                    } else {
                        h.workTimer = 0.55f;
                    }
                }
                break;
            }
            case 3: { // 走向种子
                Seed sd = h.targetSeed;
                if (sd == null || !sd.alive || sd.avoidUntil > gameTime) { h.jobState = 0; break; }
                float dx = sd.x - h.x, dy = sd.y - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                if (d > 14f) {
                    float step = Math.min(h.speed * speedMul * dt, d - 12f);
                    if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
                } else {
                    sd.alive = false;
                    h.targetSeed = null;
                    float px = -1, py = -1;
                    // 优先找离村民最近、并且直线走得到的种植点（原来随机找 26~136 外的点，常被水挡住而卡死）
                    float bestPD = Float.MAX_VALUE;
                    for (int ring = 0; ring < 11 && px < 0f; ring++) {
                        float rr = 12f + ring * 8f;
                        for (int k = 0; k < 12; k++) {
                            float a = (float) (k * Math.PI * 2.0 / 12.0) + ring * 0.37f;
                            float xx = sd.x + (float) Math.cos(a) * rr;
                            float yy = sd.y + (float) Math.sin(a) * rr;
                            if (!canPlantTree(xx, yy)) continue;
                            if (!walkableLine(h.x, h.y, xx, yy)) continue;
                            float dd = dist(h.x, h.y, xx, yy);
                            if (dd < bestPD) { bestPD = dd; px = xx; py = yy; }
                        }
                    }
                    if (px < 0f && canPlantTree(sd.x, sd.y) && walkableLine(h.x, h.y, sd.x, sd.y)) { px = sd.x; py = sd.y; }
                    if (px >= 0f) {
                        h.plantX = px; h.plantY = py;
                        h.jobState = 4;
                    } else {
                        h.jobState = 0;
                    }
                }
                break;
            }
            case 4: { // 走向种植点
                float dx = h.plantX - h.x, dy = h.plantY - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                if (d > 12f) {
                    float step = Math.min(h.speed * speedMul * dt, d - 10f);
                    if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
                } else {
                    addTree(h.plantX, h.plantY, rng.nextInt(100) < 35, 0f);
                    addDust(h.plantX, h.plantY, 2);
                    h.jobState = 0;
                }
                break;
            }
            case 5: { // 走向农田/牧场
                Building b = h.workB;
                if (b == null || !b.alive || b.avoidUntil > gameTime) { h.jobState = 0; break; }
                float dx = b.x - h.x, dy = b.y - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                float reach = 18f + B_RADIUS[b.type] * 0.5f;
                if (d > reach) {
                    float step = Math.min(h.speed * speedMul * dt, d - reach);
                    if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
                } else {
                    h.jobState = 6;
                    h.workTimer = 0.9f;
                    h.attackAnim = 0.2f;
                }
                break;
            }
            case 6: { // 收获食物
                Building b = h.workB;
                if (b == null || !b.alive) { h.jobState = 0; break; }
                h.workTimer -= dt;
                if (h.workTimer <= 0f) {
                    float gain = ((b.type == RANCH ? 3f : 4f) * toolMul()
                            + (hasTech(TECH_FARMING) ? 1f : 0f)) * crisisHarvestMul();
                    food += gain;
                    if (food > 99999f) food = 99999f;
                    FloatText ft = new FloatText();
                    ft.x = b.x; ft.y = b.y - 26f; ft.life = 1.0f;
                    ft.text = "+" + (int) Math.max(1, Math.round(gain)) + " 食物"; ft.style = 2;
                    texts.add(ft);
                    addDust(b.x, b.y - 6f, 2);
                    h.workB = null;
                    h.jobState = 0;
                }
                break;
            }
            case 7: { // 走向野果丛
                Berry b = h.targetBerry;
                if (b == null || !b.alive || b.regen > 0f || b.avoidUntil > gameTime) { h.jobState = 0; break; }
                float dx = b.x - h.x, dy = b.y - h.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                h.facing = dx < 0 ? -1f : 1f;
                if (d > 14f) {
                    float step = Math.min(h.speed * speedMul * dt, d - 12f);
                    if (d > 0.001f) moveHuman(h, dx / d * step, dy / d * step);
                } else {
                    h.jobState = 8;
                    h.workTimer = 0.8f;
                    h.attackAnim = 0.2f;
                }
                break;
            }
            case 8: { // 采浆果
                Berry b = h.targetBerry;
                if (b == null || !b.alive) { h.jobState = 0; break; }
                h.workTimer -= dt;
                if (h.workTimer <= 0f) {
                    float gain = 2f * toolMul() * crisisHarvestMul();
                    food += gain;
                    if (food > 99999f) food = 99999f;
                    b.regen = 26f;
                    FloatText ft = new FloatText();
                    ft.x = b.x; ft.y = b.y - 18f; ft.life = 1.0f;
                    ft.text = "+" + (int) Math.max(1, Math.round(gain)) + " 食物"; ft.style = 2;
                    texts.add(ft);
                    addDust(b.x, b.y - 4f, 2);
                    h.targetBerry = null;
                    h.jobState = 0;
                }
                break;
            }
            default:
                h.jobState = 0;
        }
    }

    /** 村民报警的目的地：最近的士兵哨位，其次兵营/市政厅附近的安全点 */
    private void pickGuardPoint(Human h) {
        float best = Float.MAX_VALUE;
        float gx = h.homeX, gy = h.homeY + 14f;
        boolean found = false;
        for (Human o : humans) {
            if (o == h || !o.alive || o.type != H_SOLDIER || o.continent != h.continent) continue;
            float px = o.homeX, py = o.homeY + (o.home != null ? 14f : 0f);
            float d = dist(h.x, h.y, px, py);
            if (d < best && canStand(px, py, 5f)) {
                best = d; gx = px; gy = py; found = true;
            }
        }
        if (!found) {
            for (Building b : buildings) {
                if (!b.alive || b.continent != h.continent) continue;
                if (b.type != BARRACKS && b.type != TOWN_HALL) continue;
                float px = b.x, py = b.y + B_RADIUS[b.type] + 10f;
                float d = dist(h.x, h.y, px, py);
                if (d < best && canStand(px, py, 5f)) {
                    best = d; gx = px; gy = py; found = true;
                }
            }
        }
        if (!found) {
            float[] sp = standPointNear(h.homeX, h.homeY + 14f, 5f);
            gx = sp[0]; gy = sp[1];
        }
        h.guardX = gx;
        h.guardY = gy;
    }

    private float[] standPointNear(float x, float y, float r) {
        if (canStand(x, y, r)) return new float[]{x, y};
        for (int ring = 1; ring <= 12; ring++) {
            float rr = ring * 8f;
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8.0 + ring * 0.3;
                float nx = clamp(x + (float) Math.cos(a) * rr, 8f, worldW - 8f);
                float ny = clamp(y + (float) Math.sin(a) * rr, 8f, worldH - 8f);
                if (canStand(nx, ny, r)) return new float[]{nx, ny};
            }
        }
        return new float[]{x, y};
    }

    /** 放弃当前走不到的目标，并让该目标在一段时间内不再被选中 */
    private void abandonVillagerJob(Human h) {
        switch (h.jobState) {
            case 1: if (h.targetTree != null) h.targetTree.avoidUntil = gameTime + 25f; break;
            case 3: if (h.targetSeed != null) h.targetSeed.avoidUntil = gameTime + 25f; break;
            case 5: if (h.workB != null) h.workB.avoidUntil = gameTime + 25f; break;
            case 7: if (h.targetBerry != null) h.targetBerry.avoidUntil = gameTime + 25f; break;
            default: break;
        }
        h.jobState = 0;
        h.targetTree = null;
        h.targetSeed = null;
        h.targetBerry = null;
        h.workB = null;
        h.stuckTime = 0f;
    }

    /** 同一个树/种子/果丛/建筑只派一个村民，避免两人叠在一起同步劳动 */
    private boolean isReserved(Human h, Object target) {
        if (target == null) return false;
        for (Human o : humans) {
            if (o == h || !o.alive) continue;
            if (o.targetTree == target || o.targetSeed == target || o.targetBerry == target || o.workB == target) return true;
        }
        return false;
    }

    private Berry nearestBerry(Human h) {
        Berry best = null;
        float bestD = 540f * 540f;
        for (Berry b : berries) {
            if (!b.alive || b.regen > 0f || b.avoidUntil > gameTime || world.continentAt(b.x, b.y) != h.continent
                    || isReserved(h, b)) continue;
            if (!walkableLine(h.x, h.y, b.x, b.y)) continue;
            float dx = b.x - h.x, dy = b.y - h.y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD) { bestD = d2; best = b; }
        }
        return best;
    }

    private void chooseVillagerJob(Human h) {
        boolean hungry = food < 28f;
        if (hungry) {
            Building src = nearestFoodSource(h);
            Berry rb = nearestBerry(h);
            float ds = src != null ? dist(h.x, h.y, src.x, src.y) : 1e9f;
            float db = rb != null ? dist(h.x, h.y, rb.x, rb.y) : 1e9f;
            if (rb != null && db <= ds) { h.targetBerry = rb; h.jobState = 7; return; }
            if (src != null) { h.workB = src; h.jobState = 5; return; }
        }
        // 1) 先砍最近的成材树（砍树永远优先于捡种子，否则种子越掉越多、村民会一直种树不砍树）
        Tree bestTree = null;
        float bestD = 460f * 460f;
        for (Tree t : trees) {
            if (!t.alive || t.falling || t.grow < TREE_GROW_TIME || t.avoidUntil > gameTime
                    || isReserved(h, t)
                    || !walkableLine(h.x, h.y, t.x, t.y)
                    || world.continentAt(t.x, t.y) != h.continent) continue;
            float dx = t.x - h.x, dy = t.y - h.y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD) { bestD = d2; bestTree = t; }
        }
        if (bestTree != null) { h.targetTree = bestTree; h.jobState = 1; return; }
        // 2) 附近没有成材树了，才去捡近处种子种树
        Seed bestSeed = null;
        bestD = 190f * 190f;
        for (Seed sd : seeds) {
            if (!sd.alive || sd.avoidUntil > gameTime || isReserved(h, sd)
                    || !walkableLine(h.x, h.y, sd.x, sd.y)
                    || world.continentAt(sd.x, sd.y) != h.continent) continue;
            float dx = sd.x - h.x, dy = sd.y - h.y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD) { bestD = d2; bestSeed = sd; }
        }
        if (bestSeed != null) { h.targetSeed = bestSeed; h.jobState = 3; return; }
        // 3) 没树也没种子 → 去农田/牧场收获或采浆果
        Building src = nearestFoodSource(h);
        Berry rb = nearestBerry(h);
        float ds = src != null ? dist(h.x, h.y, src.x, src.y) : 1e9f;
        float db = rb != null ? dist(h.x, h.y, rb.x, rb.y) : 1e9f;
        if (rb != null && db <= ds) { h.targetBerry = rb; h.jobState = 7; return; }
        if (src != null) { h.workB = src; h.jobState = 5; return; }
        // 4) 远处种子
        for (Seed sd : seeds) {
            if (!sd.alive || sd.avoidUntil > gameTime || isReserved(h, sd)
                    || !walkableLine(h.x, h.y, sd.x, sd.y)
                    || world.continentAt(sd.x, sd.y) != h.continent) continue;
            float dx = sd.x - h.x, dy = sd.y - h.y;
            if (dx * dx + dy * dy < 620f * 620f) { h.targetSeed = sd; h.jobState = 3; return; }
        }
        // 5) 闲逛
        h.wanderTimer -= 0.05f;
        if (h.wanderTimer <= 0f) {
            h.wanderTimer = 2f + rng.nextFloat() * 3f;
            h.wanderX = clamp(h.homeX + rng.nextFloat() * 60f - 30f, 8f, worldW - 8f);
            h.wanderY = clamp(h.homeY + rng.nextFloat() * 44f - 10f, 8f, worldH - 8f);
        }
        float dx = h.wanderX - h.x, dy = h.wanderY - h.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 6f) {
            float step = Math.min(20f * humanSpeedMul(h.x, h.y) * 0.05f, d);
            moveHuman(h, dx / d * step, dy / d * step);
            h.facing = dx < 0 ? -1f : 1f;
        }
    }

    private Building nearestFoodSource(Human h) {
        Building best = null;
        float bestD = 650f * 650f;
        for (Building b : buildings) {
            if (!b.alive || b.continent != h.continent) continue;
            if (b.avoidUntil > gameTime) continue;
            if (b.type != FARM && b.type != RANCH) continue;
            if (isReserved(h, b)) continue;
            if (!walkableLine(h.x, h.y, b.x, b.y)) continue;
            float dx = b.x - h.x, dy = b.y - h.y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD) { bestD = d2; best = b; }
        }
        return best;
    }

    // ================== 动物 ==================
    private boolean nearestThreatForAnimal(Animal a, float range) {
        return false;
    }

    private void updateAnimals(float dt) {
        for (int i = 0; i < animals.size(); i++) {
            Animal a = animals.get(i);
            if (!a.alive) continue;
            a.animT += dt;
            if (a.hitFlash > 0f) a.hitFlash -= dt;
            if (a.faceHold > 0f) a.faceHold -= dt;
            if (a.wild) {
                // 用滞回（hysteresis）避免在临界距离反复切换状态，导致左右鬼畜抖动
                float best = 1e12f, fx = 0f, fy = 0f;
                if (a.fleeing || true) {
                    for (int k = 0; k < humans.size(); k++) {
                        Human h = humans.get(k);
                        if (!h.alive || h.continent != a.continent) continue;
                        float dx = a.x - h.x, dy = a.y - h.y;
                        float d2 = dx * dx + dy * dy;
                        if (d2 < best) { best = d2; fx = dx; fy = dy; }
                    }
                    for (int k = 0; k < zombies.size(); k++) {
                        Zombie z = zombies.get(k);
                        if (!z.alive || z.continent != a.continent) continue;
                        float dx = a.x - z.x, dy = a.y - z.y;
                        float d2 = dx * dx + dy * dy;
                        if (d2 < best) { best = d2; fx = dx; fy = dy; }
                    }
                }
                if (best > 200f * 200f) { a.fleeing = false; }
                if (!a.fleeing) {
                    if (best < 68f * 68f) a.fleeing = true;
                } else if (best > 118f * 118f) {
                    a.fleeing = false;
                }
                if (a.fleeing && best < 1e11f) {
                    float d = (float) Math.sqrt(best);
                    if (d < 0.01f) { fx = 1f; fy = 0f; d = 1f; }
                    float dirX = fx / d, dirY = fy / d;
                    float step = a.speed * 1.1f * world.landSpeedFactor(a.x, a.y) * dt;
                    float nx = clamp(a.x + dirX * step, 8f, worldW - 8f);
                    float ny = clamp(a.y + dirY * step, 8f, worldH - 8f);
                    boolean moved = false;
                    if (world.isWalkable(nx, ny) && !world.isOcean(nx, ny)) {
                        a.x = nx; a.y = ny; moved = true;
                    } else {
                        // 被水/障碍挡住：侧向绕一下，而不是原地疯狂左右翻转
                        float ndx = -dirY, ndy = dirX;
                        float sx2 = a.x + ndx * step, sy2 = a.y + ndy * step;
                        if (world.isWalkable(sx2, sy2) && !world.isOcean(sx2, sy2)) {
                            a.x = sx2; a.y = sy2; dirX = ndx; dirY = ndy; moved = true;
                        } else {
                            ndx = dirY; ndy = -dirX;
                            sx2 = a.x + ndx * step; sy2 = a.y + ndy * step;
                            if (world.isWalkable(sx2, sy2) && !world.isOcean(sx2, sy2)) {
                                a.x = sx2; a.y = sy2; dirX = ndx; dirY = ndy; moved = true;
                            }
                        }
                    }
                    if (moved) {
                        a.vx = dirX; a.vy = dirY;
                        faceAnimal(a, dirX);
                    } else {
                        a.vx = 0f; a.vy = 0f;
                    }
                    a.wanderTimer = Math.max(a.wanderTimer, 0.6f);
                    continue;
                }
                a.fleeing = false;
            }
            // 闲逛：家畜围着牧场，野生动物围着出生区域
            a.vx = 0f; a.vy = 0f;
            a.wanderTimer -= dt;
            if (a.wanderTimer <= 0f) {
                a.wanderTimer = 3.0f + rng.nextFloat() * 4.5f;
                float rr = a.wild ? 95f : 60f;
                float wx2, wy2;
                int guard = 0;
                do {
                    wx2 = clamp(a.homeX + rng.nextFloat() * rr * 2f - rr, 8f, worldW - 8f);
                    wy2 = clamp(a.homeY + rng.nextFloat() * rr * 1.4f - rr * 0.7f, 8f, worldH - 8f);
                    guard++;
                } while (guard < 8 && (!world.isWalkable(wx2, wy2) || world.isOcean(wx2, wy2)
                        || (wx2 - a.x) * (wx2 - a.x) + (wy2 - a.y) * (wy2 - a.y) < 24f * 24f));
                a.wanderX = wx2; a.wanderY = wy2;
            }
            float dx = a.wanderX - a.x, dy = a.wanderY - a.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 6f) {
                float step = Math.min(a.speed * 0.6f * world.landSpeedFactor(a.x, a.y) * dt, d);
                float nx = clamp(a.x + dx / d * step, 8f, worldW - 8f);
                float ny = clamp(a.y + dy / d * step, 8f, worldH - 8f);
                if (world.isWalkable(nx, ny) && !world.isOcean(nx, ny)) {
                    a.x = nx; a.y = ny;
                    a.vx = dx / d; a.vy = dy / d;
                    if (dx < -2f || dx > 2f) faceAnimal(a, dx);
                } else {
                    a.wanderTimer = Math.min(a.wanderTimer, 0.35f);
                }
            }
        }
    }

    private static float range2(float r) { return r * r; }

    /** 给动物设置朝向，带 0.3 秒保持时间，彻底避免左右鬼畜抖动 */
    private static void faceAnimal(Animal a, float dirX) {
        if (a.faceHold > 0f) return;
        if (dirX < -0.35f && a.facing > 0f) { a.facing = -1f; a.faceHold = 0.3f; }
        else if (dirX > 0.35f && a.facing < 0f) { a.facing = 1f; a.faceHold = 0.3f; }
    }

    public void damageAnimal(Animal a, float dmg) {
        if (!a.alive) return;
        a.hp -= dmg;
        a.hitFlash = 0.14f;
        if (a.hp <= 0f) {
            a.alive = false;
            a.hp = 0f;
            Decal blood = new Decal();
            blood.kind = DECAL_BLOOD_RED;
            blood.x = a.x; blood.y = a.y;
            blood.life = 22f; blood.maxLife = 22f;
            blood.rotation = rng.nextFloat() * 6.28f;
            addDecal(blood);
            if (a.wild) {
                float gain = A_FOOD_YIELD[a.type] * toolMul();
                food += gain;
                FloatText ft = new FloatText();
                ft.x = a.x; ft.y = a.y - 16f; ft.life = 1.1f;
                ft.text = "+" + (int) gain + " 食物"; ft.style = 2;
                texts.add(ft);
            }
            for (int i = 0; i < 3; i++) addParticle(PART_ICHOR, a.x + rng.nextFloat() * 10f - 5f,
                    a.y - 8f, rng.nextFloat() * 24f - 12f, -10f - rng.nextFloat() * 16f);
        }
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
            z.vx = 0f; z.vy = 0f;
            float speedMul = world.landSpeedFactor(z.x, z.y);
            int lvl = z.level;
            float sight = zombieSight(z);
            float leash = zombieLeash(z);
            boolean hasNest = z.nest >= 0 && z.nest < portalCount;
            float homeD = dist(z.x, z.y, z.homeX, z.homeY);

            // Lv5-6 重伤撤退（撤回聚落休整）
            if (lvl >= 5 && !z.retreating && z.hp < z.maxHp * 0.32f) {
                z.retreating = true;
                z.raiding = false; z.raidTime = 0f;
                z.targetB = null; z.targetH = null;
            }
            if (z.retreating) {
                if (homeD < 46f) {
                    z.retreating = false;
                    z.hp = Math.min(z.maxHp, z.hp + z.maxHp * 0.2f);
                    z.retarget = 0f;
                } else {
                    steerToward(z, z.homeX, z.homeY, z.speed * 0.9f * speedMul * dt, lvl);
                    continue;
                }
            }
            // 夜袭时间到了：撤回聚落
            if (z.raidTime > 0f) {
                z.raidTime -= dt;
                if (z.raidTime <= 0f) {
                    z.raiding = false; z.retreating = true;
                    z.targetB = null; z.targetH = null;
                    continue;
                }
            }
            // Lv3-4 发现敌人后先回巢报信
            if (z.reporting) {
                z.reportTimer -= dt;
                if (hasNest && homeD < 70f) {
                    alertNest(z.nest, 9f);
                    z.reporting = false;
                    z.retarget = 0f;
                } else if (z.reportTimer > 0f) {
                    steerToward(z, z.homeX, z.homeY, z.speed * 1.05f * speedMul * dt, lvl);
                    continue;
                } else {
                    z.reporting = false;
                }
            }
            // 聚落被攻击：正在远处追人的中高阶僵尸回防
            if (!z.raiding && hasNest && nestAlert[z.nest] > 0f) {
                if (z.targetB != null && dist(portalX[z.nest], portalY[z.nest], z.targetB.x, z.targetB.y) > 260f) {
                    z.targetB = null; z.targetH = null;
                } else if (z.targetH != null && dist(portalX[z.nest], portalY[z.nest], z.targetH.x, z.targetH.y) > 260f) {
                    z.targetB = null; z.targetH = null;
                }
            }
            boolean valid = false;
            if (z.targetB != null) valid = z.targetB.alive;
            else if (z.targetH != null) valid = z.targetH.alive;
            if (valid) {
                // 目标跑出索敌/聚落范围就放弃，防止全图追人
                float tx = z.targetB != null ? z.targetB.x : z.targetH.x;
                float ty = z.targetB != null ? z.targetB.attackY() : z.targetH.y;
                if (dist(z.x, z.y, tx, ty) > sight * 1.7f
                        || dist(z.homeX, z.homeY, tx, ty) > leash) valid = false;
            }
            if (!valid || z.retarget <= 0f) {
                z.targetB = null; z.targetH = null;
                acquireTarget(z);
                // Lv3-4 看到远处的敌人：先回巢报信，不盲目远追
                if (lvl >= 3 && lvl <= 4 && !z.raiding && hasNest && nestAlert[z.nest] <= 0f && !z.reporting
                        && (z.targetB != null || z.targetH != null)) {
                    float tx = z.targetB != null ? z.targetB.x : z.targetH.x;
                    float ty = z.targetB != null ? z.targetB.y : z.targetH.y;
                    if (dist(portalX[z.nest], portalY[z.nest], tx, ty) > 110f) {
                        z.reporting = true;
                        z.reportTimer = 5f;
                        z.targetB = null; z.targetH = null;
                    }
                }
                z.retarget = (lvl >= 5 ? 0.4f : 0.6f) + rng.nextFloat() * 0.35f;
            }
            if (z.targetB != null && z.targetB.alive) {
                Building b = z.targetB;
                moveOrAttackBuilding(z, b.x, b.attackY(), B_RADIUS[b.type], dt, speedMul);
            } else if (z.targetH != null && z.targetH.alive) {
                moveOrAttackHuman(z, z.targetH, dt, speedMul);
            } else {
                if (z.raiding) {
                    // 夜袭：没有目标时继续扑向殖民地
                    steerToward(z, townHallX, townHallY, z.speed * speedMul * dt, lvl);
                } else if (hasNest && nestAlert[z.nest] > 0f && homeD > 60f) {
                    // 回防
                    steerToward(z, z.homeX, z.homeY, z.speed * 0.8f * speedMul * dt, lvl);
                } else if (homeD > leash - 40f) {
                    steerToward(z, z.homeX, z.homeY, z.speed * 0.55f * speedMul * dt, lvl);
                    z.wanderTimer = Math.min(z.wanderTimer, 0.6f);
                } else {
                    // 聚落附近巡逻/游荡：按等级与固定槽位分散站位，不扎堆
                    z.wanderTimer -= dt;
                    if (z.wanderTimer <= 0f) {
                        z.wanderTimer = (lvl >= 3 ? 3.2f : 2.4f) + rng.nextFloat() * 3.4f;
                        for (int k = 0; k < 10; k++) {
                            float ang = z.slot * 2.39996f + (k + 1) * 1.7f + rng.nextFloat() * 0.9f;
                            float rr = lvl >= 3 ? (48f + rng.nextFloat() * 80f) : (20f + rng.nextFloat() * 68f);
                            float wx = z.homeX + (float) Math.cos(ang) * rr;
                            float wy = z.homeY + (float) Math.sin(ang) * rr * 0.8f;
                            if (world.continentAt(wx, wy) != z.continent) continue;
                            if (!world.isWalkable(wx, wy) || world.isOcean(wx, wy)) continue;
                            if (!walkableLine(z.x, z.y, wx, wy)) continue;
                            z.wanderX = wx; z.wanderY = wy;
                            break;
                        }
                    }
                    float d = dist(z.x, z.y, z.wanderX, z.wanderY);
                    float spd = (lvl >= 3 ? 0.5f : 0.34f) * z.speed * speedMul;
                    if (d > 6f) {
                        steerToward(z, z.wanderX, z.wanderY, Math.min(spd * dt, d), lvl);
                    } else if (z.wanderTimer > 0.8f) {
                        z.wanderTimer = 0.8f;
                    }
                }
            }
            // 拴绳：被引太远就拉回聚落范围内（夜袭和回防除外）
            float hd = dist(z.x, z.y, z.homeX, z.homeY);
            if (!z.raiding && hd > leash) {
                float bx = (z.homeX - z.x) / hd, by = (z.homeY - z.y) / hd;
                moveZombie(z, bx * (hd - ZOMBIE_LEASH), by * (hd - ZOMBIE_LEASH));
            }
        }
    }

    /** 带简单绕障的移动：前方被山/水挡住时依次尝试左右偏转 */
    private boolean steerToward(Zombie z, float tx, float ty, float step, int level) {
        float dx = tx - z.x, dy = ty - z.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < 0.001f || step <= 0f) return false;
        if (dx > 0.5f) z.facing = 1f; else if (dx < -0.5f) z.facing = -1f;
        float base = (float) Math.atan2(dy, dx);
        float[] offs = (level >= 3)
                ? new float[]{0f, 0.45f, -0.45f, 0.9f, -0.9f, 1.4f, -1.4f, 1.9f, -1.9f, 2.4f, -2.4f}
                : new float[]{0f, 0.55f, -0.55f, 1.1f, -1.1f, 1.6f, -1.6f};
        for (int i = 0; i < offs.length; i++) {
            float a = base + offs[i];
            float nx = z.x + (float) Math.cos(a) * step;
            float ny = z.y + (float) Math.sin(a) * step;
            nx = clamp(nx, 6f, worldW - 6f);
            ny = clamp(ny, 6f, worldH - 6f);
            if (world.isWalkable(nx, ny) && !world.isOcean(nx, ny)) {
                z.x = nx; z.y = ny;
                z.vx = (float) Math.cos(a); z.vy = (float) Math.sin(a);
                return true;
            }
        }
        return moveZombie(z, dx / d * step * 0.5f, dy / d * step * 0.5f);
    }

    private void moveOrAttackBuilding(Zombie z, float tx, float ty, float targetRadius, float dt, float speedMul) {
        float dx = tx - z.x, dy = ty - z.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 0.001f) z.facing = dx < 0 ? -1f : 1f;
        if (z.type == Z_SPITTER) {
            float r = z.attackRange + targetRadius * 0.4f;
            if (d > r) {
                float step = z.speed * speedMul * dt;
                if (d > 0.001f) steerToward(z, tx, ty, step, z.level);
            } else if (z.cooldown <= 0f) {
                z.cooldown = z.attackInterval;
                z.attackAnim = 0.25f;
                fireAcid(z, null);
            }
            return;
        }
        float reach = 13f + targetRadius;
        if (d > reach) {
            float step = z.speed * speedMul * dt;
            if (d > 0.001f) steerToward(z, tx, ty, step, z.level);
        } else if (z.cooldown <= 0f) {
            z.cooldown = z.attackInterval;
            z.attackAnim = 0.2f;
            if (z.targetB != null) damageBuilding(z.targetB, z.dmg, z);
        }
    }

    private void moveOrAttackHuman(Zombie z, Human h, float dt, float speedMul) {
        float dx = h.x - z.x, dy = h.y - z.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d > 0.001f) z.facing = dx < 0 ? -1f : 1f;
        if (z.type == Z_SPITTER) {
            float r = z.attackRange + h.radius;
            if (d > r) {
                float step = z.speed * speedMul * dt;
                if (d > 0.001f) steerToward(z, h.x, h.y, step, z.level);
            } else if (z.cooldown <= 0f) {
                z.cooldown = z.attackInterval;
                z.attackAnim = 0.25f;
                fireAcid(z, h);
            }
            return;
        }
        float reach = 12f + h.radius;
        if (d > reach) {
            float step = z.speed * speedMul * dt;
            if (d > 0.001f) steerToward(z, h.x, h.y, step, z.level);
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
        NestPart bestN = null;
        boolean brute = z.type == Z_BRUTE;
        boolean spitter = z.type == Z_SPITTER;
        float sight = zombieSight(z);
        float leash = zombieLeash(z);
        float sight2 = sight * sight;
        boolean raider = z.raiding;
        int lvl = z.level;
        for (Building b : buildings) {
            if (!b.alive || b.continent != z.continent) continue;
            if (!raider && dist(b.x, b.y, z.homeX, z.homeY) > leash) continue;
            float dx = b.x - z.x, dy = b.attackY() - z.y;
            float d2 = dx * dx + dy * dy;
            if (d2 > sight2) continue;
            float d = (float) Math.sqrt(d2);
            float w = brute ? 0.68f : 1f;
            if (lvl >= 5) {
                // 高阶僵尸优先拆箭塔/兵营等威胁，其次市政厅
                if (b.type == TOWER) w *= 0.5f;
                else if (b.type == BARRACKS) w *= 0.6f;
                else if (b.type == TOWN_HALL) w *= 0.8f;
            } else if (b.type == TOWN_HALL) {
                w *= 0.95f;
            }
            float v = d * w;
            if (v < best) { best = v; bestB = b; bestH = null; }
        }
        for (Human h : humans) {
            if (!h.alive || h.continent != z.continent) continue;
            if (!raider && dist(h.x, h.y, z.homeX, z.homeY) > leash) continue;
            float dx = h.x - z.x, dy = h.y - z.y;
            float d2 = dx * dx + dy * dy;
            if (d2 > sight2) continue;
            float d = (float) Math.sqrt(d2);
            float w = spitter ? 0.9f : 1f;
            if (h.type == H_SOLDIER) w *= 0.95f;
            if (brute) w *= 1.05f;
            if (lvl >= 5) {
                // 高阶僵尸优先猎杀村民，削弱殖民地劳力
                if (h.type == H_VILLAGER) w *= 0.8f;
            }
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
                if (!b.alive || a.continent != b.continent) continue;
                float dx = b.x - a.x, dy = b.y - a.y;
                float min = (a.radius + b.radius) * 0.85f;
                float d2 = dx * dx + dy * dy;
                if (d2 >= min * min) continue;
                float d = (float) Math.sqrt(d2);
                if (d < 0.01f) { dx = 1; dy = 0; d = 1; }
                float push = (min - d) * 0.5f;
                dx /= d; dy /= d;
                if (world.isWalkable(a.x - dx * push, a.y - dy * push)) { a.x -= dx * push; a.y -= dy * push; }
                if (world.isWalkable(b.x + dx * push, b.y + dy * push)) { b.x += dx * push; b.y += dy * push; }
            }
        }
        for (int i = 0; i < n; i++) {
            Zombie z = zombies.get(i);
            if (!z.alive) continue;
            z.x = clamp(z.x, 6f, worldW - 6f);
            z.y = clamp(z.y, 6f, worldH - 6f);
        }
    }

    // ================== 伤害与死亡 ==================
    public void damageBuilding(Building b, float dmg, Zombie source) {
        if (!b.alive) return;
        b.hp -= dmg;
        b.hitFlash = 0.14f;
        if (b.hp <= 0f) { b.hp = 0f; destroyBuilding(b); }
    }

    private void destroyBuilding(Building b) {
        if (!b.alive) return;
        b.alive = false;
        buildingsLostTotal++;
        Decal d = new Decal();
        d.kind = DECAL_RUIN; d.ruinType = b.type;
        d.x = b.x; d.y = b.y;
        d.maxLife = b.type == TOWN_HALL ? -1f : 16f;
        d.life = d.maxLife;
        addDecal(d);
        addDust(b.x, b.y - B_SPRITE_H[b.type] * 0.35f, 8);
        for (int i = 0; i < 6; i++) {
            addParticle(PART_EMBER, b.x + rng.nextFloat() * 40f - 20f,
                    b.y - B_SPRITE_H[b.type] * 0.4f + rng.nextFloat() * 20f,
                    rng.nextFloat() * 22f - 11f, -12f - rng.nextFloat() * 18f);
        }
        if (b.type == TOWN_HALL) {
            for (Colony c : colonies) {
                if (c.townHall == b) {
                    c.townHall = null;
                    if (c.continent == 0) townHallDestroyed = true;
                    say(continentName(c.continent) + "市政厅陷落！别灰心，攒 "
                            + (int) TOWN_HALL_REBUILD_COST + " 金币可以重建");
                    messageTime = 3.2f;
                    break;
                }
            }
        } else {
            say(B_NAMES[b.type] + "被摧毁了！");
        }
    }

    public void damageZombie(Zombie z, float dmg) {
        if (!z.alive) return;
        z.hp -= dmg;
        z.hitFlash = 0.12f;
        if (z.nest >= 0 && z.nest < portalCount
                && dist(z.x, z.y, portalX[z.nest], portalY[z.nest]) < 260f) {
            alertNest(z.nest, 7f);
        }
        if (z.hp <= 0f) killZombie(z);
    }

    private void killZombie(Zombie z) {
        if (!z.alive) return;
        z.alive = false;
        z.hp = 0f;
        kills++;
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
        float infectChance = (crisisKind == CRISIS_HORDE) ? 0.6f : 0.35f;
        if ((h.type == H_VILLAGER || h.type == H_HUNTER) && rng.nextFloat() < infectChance) {
            PendingInfect pi = new PendingInfect();
            pi.x = h.x; pi.y = h.y; pi.delay = 1.6f;
            pendingInfects.add(pi);
        } else if (h.type == H_SOLDIER) {
            say("一名士兵倒下了");
        } else if (h.type == H_HUNTER) {
            say("一名猎人倒下了");
        }
    }

    private void updateInfections(float dt) {
        for (int i = pendingInfects.size() - 1; i >= 0; i--) {
            PendingInfect pi = pendingInfects.get(i);
            pi.delay -= dt;
            if (pi.delay <= 0f) {
                if (aliveZombies() < MAX_ZOMBIES) {
                    spawnZombieAt(Z_WALKER, pi.x, pi.y, 1, world.continentAt(pi.x, pi.y), 1);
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
                    projectiles.remove(i); continue;
                } else if (p.targetN != null && p.targetN.alive) {
                    p.tx = p.targetN.x; p.ty = p.targetN.y - 10f;
                } else if (p.targetN != null) {
                    projectiles.remove(i); continue;
                }
            } else {
                if (p.targetH != null && p.targetH.alive) {
                    p.tx = p.targetH.x; p.ty = p.targetH.y - 8f;
                } else if (p.targetH != null) {
                    projectiles.remove(i); continue;
                }
            }
            float dx = p.tx - p.x, dy = p.ty - p.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            p.angle = (float) Math.atan2(dy, dx);
            float step = p.speed * dt;
            if (d <= step + 5f) {
                if (p.kind == PROJ_ARROW) {
                    if (p.targetZ != null && p.targetZ.alive) damageZombie(p.targetZ, p.dmg);
                    else if (p.targetN != null && p.targetN.alive) damageNestPart(p.targetN, p.dmg);
                } else {
                    if (p.targetH != null && p.targetH.alive) {
                        damageHuman(p.targetH, p.dmg);
                        addParticle(PART_ICHOR, p.tx, p.ty, rng.nextFloat() * 16f - 8f, -12f);
                    } else if (p.targetH == null) {
                        Building tb = nearestBuilding(p.tx, p.ty, 70f);
                        if (tb != null) damageBuilding(tb, p.dmg * 0.9f, null);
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

    // ================== 清理/特效 ==================
    private void removeDead() {
        for (int i = zombies.size() - 1; i >= 0; i--) if (!zombies.get(i).alive) zombies.remove(i);
        for (int i = humans.size() - 1; i >= 0; i--) if (!humans.get(i).alive) humans.remove(i);
        for (int i = buildings.size() - 1; i >= 0; i--) if (!buildings.get(i).alive) buildings.remove(i);
        for (int i = animals.size() - 1; i >= 0; i--) if (!animals.get(i).alive) animals.remove(i);
        for (int i = trees.size() - 1; i >= 0; i--) if (!trees.get(i).alive) trees.remove(i);
        for (int i = seeds.size() - 1; i >= 0; i--) if (!seeds.get(i).alive) seeds.remove(i);
        for (int i = berries.size() - 1; i >= 0; i--) if (!berries.get(i).alive) berries.remove(i);
    }

    private void updateEffects(float dt) {
        for (int i = decals.size() - 1; i >= 0; i--) {
            Decal d = decals.get(i);
            if (d.life < 0f) continue;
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
