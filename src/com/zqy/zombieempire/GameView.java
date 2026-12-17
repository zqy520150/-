package com.zqy.zombieempire;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** v0.3 横屏极简渲染层：全屏地图 + 轻量悬浮 HUD + 六边形建造范围 + 轮盘 + 设置/关于。 */
public class GameView extends View {

    public static final int UPD_NONE = 0, UPD_AVAILABLE = 1, UPD_DOWNLOADING = 2,
            UPD_READY = 3, UPD_ERROR = 4;

    public interface Host {
        void checkUpdate(boolean manual);
        void downloadUpdate(UpdateInfo info);
        void installUpdate();
    }

    private Host host;
    private World world;
    private Game game;

    private int viewW, viewH;
    private int insetTop, insetBottom, insetLeft, insetRight;
    private float baseScale = 1f;
    private float zoom = 0.95f;
    private float ppu = 1f;
    private float camX = 0f, camY = 0f;
    private float scale = 1f;
    private static final float DEFAULT_MIN_ZOOM = 0.35f, MAX_ZOOM = 2.6f;
    private static final int BG_TILE_PX = 32;
    private static final int CHUNK_TILES = 8;
    private static final int OVERVIEW_PX = 8;
    private float worldW = 1000f, worldH = 1000f;
    private float minZoom = DEFAULT_MIN_ZOOM;

    private final LinkedHashMap<Long, Bitmap> chunkCache = new LinkedHashMap<Long, Bitmap>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Long, Bitmap> eldest) {
            return size() > 96;
        }
    };
    private Bitmap minimapBmp;
    private Bitmap overviewBmp;
    // 开始界面 / 存档
    private boolean startScreen = true;
    private boolean saveAvailable = false;
    private final RectF startContinueRect = new RectF();
    private final RectF startNewRect = new RectF();
    private float saveTimer = 0f;
    private String versionName = "0.3.0";

    private final HashMap<String, Bitmap> sprites = new HashMap<String, Bitmap>();
    private Bitmap shadowBmp;

    private final Paint pix = new Paint();
    private final Paint flashPix = new Paint();
    private final Paint iconPaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();
    private final Paint hedgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hedgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteTreePix = new Paint();
    private final Typeface boldFace = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD);
    private final RectF dstRect = new RectF();
    private final Path hexPath = new Path();

    private boolean active = false, frameScheduled = false;
    private long lastFrameNs = 0;
    private float timeSec = 0f;

    // 触控区域
    private final RectF settingsBtnRect = new RectF();
    private final RectF rebuildRect = new RectF();
    private boolean rebuildVisible = false;
    private final RectF modeRect = new RectF();
    private final RectF observeRect = new RectF();
    private final Path eyePath = new Path();
    private boolean observeMode = false;
    private float observeHintTime = 0f;
    private Game.Building obsBuilding;
    private Game.Human obsHuman;
    private Game.Zombie obsZombie;
    private final RectF observePanelRect = new RectF();
    private final RectF techInfoRect = new RectF();
    private boolean techOpen = false;
    private final RectF techPanelRect = new RectF();
    private final RectF techCloseRect = new RectF();
    private final RectF expeditionRect = new RectF();
    private boolean expeditionVisible = false;
    private final RectF minimapRect = new RectF();
    private final RectF zoomInRect = new RectF();
    private final RectF zoomOutRect = new RectF();
    private final RectF homeRect = new RectF();
    private final RectF fullMapRect = new RectF();
    private final RectF primaryRect = new RectF();
    private final RectF secondaryRect = new RectF();
    private boolean primaryVisible = false, secondaryVisible = false;
    // 设置/关于
    private boolean settingsOpen = false, aboutOpen = false;
    private boolean announceOpen = false;
    private final RectF setCheckRect = new RectF(), setAboutRect = new RectF(), setCloseRect = new RectF();
    private final RectF setAnnounceRect = new RectF(), announceCloseRect = new RectF();
    private final RectF aboutCloseRect = new RectF();

    // 手势
    private boolean mapDown = false, panning = false, pressing = false, gestureMoved = false, pinchActive = false;
    private float gestureDownX, gestureDownY, lastX, lastY;
    private long pressStartNs = 0;
    private float pinchStartDist = 1f, pinchStartZoom = 1f, pinchAnchorWX, pinchAnchorWY;

    // 创造模式（六边形）
    private boolean creativeMode = false;
    private boolean radialOpen = false;
    private float radialCellWX, radialCellWY;
    private float radialCx, radialCy;
    private float radialItemPx;
    private int radialSelected = -1;

    // 更新
    private UpdateInfo updateInfo;
    private int updateState = UPD_NONE;
    private boolean panelHidden = false;
    private int updateProgress = 0;
    private String updateNote = "";
    private String updateError = "";
    private String systemToast = null;
    private long systemToastUntil = 0L;

    // 排序绘制
    private static class SortItem implements Comparable<SortItem> {
        int kind; // 0 装饰,1 僵尸聚落,2 建筑,3 人类,4 僵尸,5 动物,6 树,7 种子,8 浆果丛
        int type;
        Object ref;
        float y;
        public int compareTo(SortItem o) { return y < o.y ? -1 : (y > o.y ? 1 : 0); }
    }
    private final ArrayList<SortItem> sortList = new ArrayList<SortItem>();
    private int sortCount = 0;

    private static final String[] BUILDING_SPRITES = {
            "townhall", "tower", "barracks", "house", "farm",
            "lumber_camp", "quarry", "barricade", "brazier",
            "ranch", "hunter_lodge", "dock", "academy"};
    private static final String[] RUIN_SPRITES = {
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier",
            "ruin_ranch", "ruin_hunter_lodge", "ruin_dock", "ruin_academy"};
    private static final String[] DECOR_SPRITES = {"tree_big", "tree_small", "bush", "rock", "stump", "bones"};

    private static final String[] ALL_SPRITES = {
            "zombie_walker_v0_a", "zombie_walker_v0_b", "zombie_walker_v1_a", "zombie_walker_v1_b",
            "zombie_walker_v2_a", "zombie_walker_v2_b",
            "zombie_runner_v0_a", "zombie_runner_v0_b", "zombie_runner_v1_a", "zombie_runner_v1_b",
            "zombie_runner_v2_a", "zombie_runner_v2_b",
            "zombie_brute_v0", "zombie_brute_v1", "zombie_brute_v2",
            "zombie_spitter_v0", "zombie_spitter_v1", "zombie_spitter_v2",
            "corpse_human", "corpse_zombie",
            "townhall", "tower", "barracks", "house", "farm", "graveyard", "academy",
            "lumber_camp", "quarry", "barricade", "brazier", "hammer", "wood", "coin",
            "ranch", "hunter_lodge", "dock", "ship", "food", "seed", "berry_bush", "zombie_totem",
            "hunter_0_a", "hunter_0_b",
            "animal_deer", "animal_boar", "animal_rabbit", "animal_cow", "animal_sheep", "animal_chicken",
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier",
            "ruin_ranch", "ruin_hunter_lodge", "ruin_dock", "ruin_academy",
            "tree_big", "tree_small", "bush", "rock", "stump", "bones",
            "arrow", "acid_a", "acid_b", "flag", "blood_red", "blood_green", "smoke", "spark",
            "tile_grass_0", "tile_grass_1", "tile_grass_2", "tile_grass_3", "tile_grass_4",
            "tile_dirt_0", "tile_dirt_1", "tile_grave_0", "tile_grave_1",
            "tile_deep_0", "tile_deep_1", "tile_ocean_0", "tile_ocean_1",
            "tile_shallow_0", "tile_shallow_1", "tile_river_0", "tile_river_1",
            "tile_beach_0", "tile_beach_1", "tile_forest_0", "tile_forest_1",
            "tile_rock_0", "tile_rock_1", "tile_rock_2", "tile_rock_3", "tile_bridge_0", "tile_bridge_1"};

    private static final String[] HUMAN_SPRITES = buildHumanSpriteNames();
    private static String[] buildHumanSpriteNames() {
        ArrayList<String> out = new ArrayList<String>();
        for (int v = 0; v < 4; v++) {
            out.add("villager_" + v + "_a");
            out.add("villager_" + v + "_b");
        }
        // 士兵按时代换装备：旧石器木棒兽皮 → 新石器石矛麻布 → 青铜剑甲 → 铁剑甲
        for (int e = 0; e < 4; e++) {
            for (int v = 0; v < 4; v++) {
                out.add("soldier_e" + e + "_v" + v + "_a");
                out.add("soldier_e" + e + "_v" + v + "_b");
            }
        }
        // 旧石器最初只有尖锐石块（未领悟木柄长矛前的士兵造型）
        for (int v = 0; v < 4; v++) {
            out.add("soldier_e0_stone_v" + v + "_a");
            out.add("soldier_e0_stone_v" + v + "_b");
        }
        // 各时代的科研人员（长老/巫祝/史官/学者）
        for (int e = 0; e < 4; e++) {
            out.add("scholar_e" + e + "_a");
            out.add("scholar_e" + e + "_b");
        }
        return out.toArray(new String[0]);
    }

    private static final int C_TEXT = 0xFFF2F6FA;
    private static final int C_MUTED = 0xC0B7C5D3;
    private static final int C_GOLD = 0xFFFFD76A;
    private static final int C_BAD = 0xFFFF8A7E;
    private static final int C_WOOD = 0xFFE8D3A8;
    private static final int C_FOOD = 0xFFF2B57A;
    private static final String ANNOUNCEMENT =
            "v0.8.0 更新：\n"
            + "1. 取消集结点：士兵只在兵营/市政厅附近巡逻守备，点地面不再集结。\n"
            + "2. 僵尸重做：认得自己的聚落；Lv1-2 游荡/追击，Lv3-4 巡逻/绕障/回巢报信，Lv5-6 组队夜袭、优先拆箭塔兵营、重伤撤退、聚落遇袭回防。聚落分墓地(出怪)/骨塔(守卫)/图腾(升级)，可被侦察、攻打、清理。\n"
            + "3. 观察者模式修复：点空白立即清除选中并收起面板；教程只在进入时短暂提示。\n"
            + "4. 群山重画：崎岖不规则山脊、前坡亮脊与阴影，不再是方格灰墙。\n"
            + "5. 种子减量并会过期，地面不再铺满种子；树木成长放慢到约 60 秒；砍树基础 4 木材、每座伐木场 +1（最多 2 座）。\n"
            + "6. 难度只加三项：定时尸潮夜袭（提前倒计时预警）、资源维护费（士兵/猎人/学者多吃粮、建筑维护与受损木材维修）；危机动真格并有专属特效：寒潮飘雪结霜、洪水暴雨涨水、旱灾热浪龟裂、尸潮红色警报。没防住会被拆建筑、感染村民，但都可以重建。\n"
            + "7. 重做开始界面并整体打磨 HUD/按钮；版本与说明收进设置/关于。";

    public GameView(Context context) {
        super(context);
        setFocusable(true);
        try {
            versionName = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {}
        pix.setFilterBitmap(false); pix.setAntiAlias(false);
        flashPix.setFilterBitmap(false); flashPix.setAntiAlias(false);
        flashPix.setColorFilter(new PorterDuffColorFilter(0x88FFFFFF, PorterDuff.Mode.SRC_ATOP));
        iconPaint.setFilterBitmap(false); iconPaint.setAntiAlias(false);
        whiteTreePix.setFilterBitmap(false); whiteTreePix.setAntiAlias(false);
        whiteTreePix.setColorFilter(new PorterDuffColorFilter(0xD8FFFFFF, PorterDuff.Mode.SRC_ATOP));
        fillPaint.setAntiAlias(false); fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setAntiAlias(false); strokePaint.setStyle(Paint.Style.STROKE);
        hedgePaint.setStyle(Paint.Style.FILL);
        hedgeStroke.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(boldFace);
        shadowBmp = makeShadow();
        loadSprites();
    }

    private Bitmap makeShadow() {
        Bitmap b = Bitmap.createBitmap(16, 6, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(0x66000000); p.setAntiAlias(false);
        c.drawOval(new RectF(0, 0, 16, 6), p);
        return b;
    }

    private void loadSprites() {
        ArrayList<String> names = new ArrayList<String>();
        for (String n : ALL_SPRITES) names.add(n);
        for (String n : HUMAN_SPRITES) names.add(n);
        for (String n : names) {
            try {
                InputStream in = getContext().getAssets().open("sprites/" + n + ".png");
                Bitmap b = BitmapFactory.decodeStream(in);
                in.close();
                if (b != null) sprites.put(n, b);
            } catch (Throwable ignored) {}
        }
    }

    public void setHost(Host h) { this.host = h; }
    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }
    private float safeL() { return dp(10f) + insetLeft; }
    private float safeR() { return viewW - dp(10f) - insetRight; }
    private float safeT() { return dp(8f) + insetTop; }
    private float safeB() { return viewH - dp(8f) - insetBottom; }

    private float sx(float wx) { return viewW * 0.5f + (wx - camX) * ppu; }
    private float sy(float wy) { return viewH * 0.5f + (wy - camY) * ppu; }
    private float wxAt(float screenX) { return camX + (screenX - viewW * 0.5f) / ppu; }
    private float wyAt(float screenY) { return camY + (screenY - viewH * 0.5f) / ppu; }

    // ================== 布局/生命周期 ==================
    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int t = insets.getSystemWindowInsetTop(), b = insets.getSystemWindowInsetBottom();
        int l = insets.getSystemWindowInsetLeft(), r = insets.getSystemWindowInsetRight();
        if (t != insetTop || b != insetBottom || l != insetLeft || r != insetRight) {
            insetTop = t; insetBottom = b; insetLeft = l; insetRight = r;
            // 只更新安全边距，不能重建世界/重置游戏（系统栏、刘海 insets 随时可能变化）
            invalidate();
        }
        return insets;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w; viewH = h;
        layoutWorld();
    }

    private void layoutWorld() {
        if (viewW <= 0 || viewH <= 0 || viewW < 200 || viewH < 200) return;
        baseScale = viewW / 1000f;
        if (world == null || game == null) {
            // 先停在开始界面，等玩家点“继续游戏/新的世界”再创建或读取世界
            ppu = baseScale * zoom;
            startScreen = true;
            saveAvailable = hasSaveFile();
            lastFrameNs = System.nanoTime();
            invalidate();
            return;
        }
        computeMinZoom();
        zoom = clamp(zoom, minZoom, MAX_ZOOM);
        ppu = baseScale * zoom;
        clampCamera();
        lastFrameNs = System.nanoTime();
        invalidate();
    }

    private void computeMinZoom() {
        if (world == null || baseScale <= 0f) { minZoom = DEFAULT_MIN_ZOOM; return; }
        float fitW = (viewW / worldW) / baseScale;
        float fitH = (viewH / worldH) / baseScale;
        minZoom = Math.max(0.02f, Math.min(DEFAULT_MIN_ZOOM, Math.min(fitW, fitH) * 0.97f));
    }

    private File saveFile() { return new File(getContext().getFilesDir(), "savegame.bin"); }
    private boolean hasSaveFile() {
        try { File f = saveFile(); return f.exists() && f.length() > 0; } catch (Throwable t) { return false; }
    }

    private void resetUiState() {
        creativeMode = false; radialOpen = false; pressing = false;
        panning = false; mapDown = false; pinchActive = false;
        settingsOpen = false; aboutOpen = false; announceOpen = false; techOpen = false;
        observeMode = false; obsBuilding = null; obsHuman = null; obsZombie = null;
        updateState = UPD_NONE; panelHidden = false; saveTimer = 0f;
    }

    private void setupGame() {
        worldW = world.width; worldH = world.height;
        resetUiState();
        computeMinZoom();
        zoom = 0.95f;
        ppu = baseScale * zoom;
        buildWorldCaches();
        camX = game.townHallX; camY = game.townHallY;
        clampCamera();
        startScreen = false;
        saveAvailable = true;
        lastFrameNs = System.nanoTime();
        invalidate();
    }

    private void startNewWorld() {
        if (viewW < 200 || viewH < 200) return;
        long seed = System.nanoTime() ^ ((long) (Math.random() * 1e9) << 20);
        World w = new World(seed);
        world = w;
        game = new Game(w, seed ^ 0x9E3779B97F4A7C15L);
        setupGame();
        saveGame();
    }

    private void continueGame() {
        try {
            ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(saveFile()))));
            Object obj = in.readObject();
            in.close();
            if (!(obj instanceof Game)) throw new RuntimeException("存档格式不正确");
            game = (Game) obj;
            world = game.world;
            if (world == null) throw new RuntimeException("存档缺少世界");
            setupGame();
            game.say("欢迎回来！继续你的文明。");
            game.messageTime = 2.6f;
        } catch (Throwable t) {
            saveAvailable = false;
            showToast("存档读取失败，已开始新世界");
            startNewWorld();
        }
    }

    private void saveGame() {
        if (game == null || world == null) return;
        try {
            File f = saveFile();
            File tmp = new File(f.getParentFile(), "savegame.tmp");
            ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(
                    new GZIPOutputStream(new FileOutputStream(tmp))));
            out.writeObject(game);
            out.close();
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
            saveAvailable = true;
        } catch (Throwable ignored) {}
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); active = true; lastFrameNs = System.nanoTime(); scheduleFrame();
    }
    @Override protected void onDetachedFromWindow() { saveGame(); active = false; super.onDetachedFromWindow(); }
    public void onAppPause() { saveGame(); active = false; }
    public void onAppResume() { active = true; lastFrameNs = System.nanoTime(); scheduleFrame(); }
    private void scheduleFrame() { if (!frameScheduled && active) { frameScheduled = true; postOnAnimation(frame); } }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            frameScheduled = false;
            if (!active) return;
            step();
            invalidate();
            scheduleFrame();
        }
    };

    private void step() {
        long now = System.nanoTime();
        float dt = (now - lastFrameNs) / 1000000000f;
        lastFrameNs = now;
        if (dt < 0f) dt = 0f;
        if (dt > 0.05f) dt = 0.05f;
        if (startScreen || game == null) {
            timeSec += dt; // 开始界面动画
            return;
        }
        drainRoadEvents();
        if (!isGamePaused()) {
            game.update(dt);
            timeSec += dt;
            if (observeHintTime > 0f) observeHintTime = Math.max(0f, observeHintTime - dt);
            if (game.focusPending) {
                camX = game.focusX; camY = game.focusY;
                game.focusPending = false;
                clampCamera();
            }
        }
        saveTimer += dt;
        if (saveTimer >= 10f) { saveTimer = 0f; saveGame(); }
        // 建造模式：按住六边形 330ms 后弹出轮盘
        if (pressing && !radialOpen && !pinchActive && System.nanoTime() - pressStartNs > 330000000L) {
            pressing = false;
            openRadialAt(gestureDownX, gestureDownY);
        }
    }

    private boolean isGamePaused() {
        if (game == null) return true;
        if (updateState != UPD_NONE && !panelHidden) return true;
        if (radialOpen || settingsOpen || aboutOpen || techOpen) return true;
        return false;
    }

    // ================== 世界底图 ==================
    private Bitmap tileBitmap(byte t, int variant) {
        String name;
        switch (t) {
            case World.DEEP: name = "tile_deep_" + (variant & 1); break;
            case World.OCEAN: name = "tile_ocean_" + (variant & 1); break;
            case World.SHALLOW: name = "tile_shallow_" + (variant & 1); break;
            case World.RIVER: name = "tile_river_" + (variant & 1); break;
            case World.BEACH: name = "tile_beach_" + (variant & 1); break;
            case World.FOREST: name = "tile_forest_" + (variant & 1); break;
            case World.ROCK: name = "tile_rock_" + (Math.abs(variant) & 3); break;
            case World.BRIDGE: name = "tile_bridge_" + (variant & 1); break;
            default: name = "tile_grass_" + (Math.abs(variant) % 5); break;
        }
        Bitmap b = sprites.get(name);
        return b != null ? b : sprites.get("tile_grass_0");
    }

    private void buildWorldCaches() {
        if (world == null) return;
        chunkCache.clear();
        minimapBmp = Bitmap.createBitmap(world.cols, world.rows, Bitmap.Config.ARGB_8888);
        // 8px/格的全图概览：缩到全图视野时用它代替大量分块
        overviewBmp = Bitmap.createBitmap(world.cols * OVERVIEW_PX, world.rows * OVERVIEW_PX, Bitmap.Config.RGB_565);
        Canvas oc = new Canvas(overviewBmp);
        for (int r = 0; r < world.rows; r++) {
            for (int c = 0; c < world.cols; c++) {
                byte t = world.terrainCell(c, r);
                minimapBmp.setPixel(c, r, World.terrainColor(t));
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
                Bitmap b = tileBitmap(t, v);
                if (t == World.ROCK) {
                    // 山体用不规则山脊贴图叠在草地/林地底上，不再是方格灰墙
                    String baseName = hash01(c * 11 + 1, r * 5 + 3) < 0.35f
                            ? ("tile_forest_" + ((c + r) & 1)) : ("tile_grass_" + (Math.abs(c * 3 + r) % 5));
                    Bitmap base = sprites.get(baseName);
                    if (base != null) {
                        dstRect.set(c * OVERVIEW_PX, r * OVERVIEW_PX, (c + 1) * OVERVIEW_PX, (r + 1) * OVERVIEW_PX);
                        oc.drawBitmap(base, null, dstRect, pix);
                    }
                }
                if (b != null) {
                    dstRect.set(c * OVERVIEW_PX, r * OVERVIEW_PX, (c + 1) * OVERVIEW_PX, (r + 1) * OVERVIEW_PX);
                    oc.drawBitmap(b, null, dstRect, pix);
                }
            }
        }
    }

    private static long chunkKey(int cx, int cy) { return (((long) cx) << 32) ^ (cy & 0xFFFFFFFFL); }

    /** 按 8×8 格一块懒生成底图（大地图 448×264 格不能整张烘焙进内存） */
    private Bitmap chunkBitmap(int cx, int cy) {
        long key = chunkKey(cx, cy);
        Bitmap bmp = chunkCache.get(key);
        if (bmp != null) return bmp;
        int px = CHUNK_TILES * BG_TILE_PX;
        bmp = Bitmap.createBitmap(px, px, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(bmp);
        int c0 = cx * CHUNK_TILES, r0 = cy * CHUNK_TILES;
        for (int dr = 0; dr < CHUNK_TILES; dr++) {
            for (int dc = 0; dc < CHUNK_TILES; dc++) {
                int c = c0 + dc, r = r0 + dr;
                if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) continue;
                byte t = world.terrainCell(c, r);
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
                Bitmap b;
                if (game != null && game.onRoadCell((c + 0.5f) * World.TILE, (r + 0.5f) * World.TILE)) {
                    String nm = t == World.BRIDGE ? ("tile_bridge_" + ((c + r) & 1)) : ("tile_dirt_" + ((c + r) & 1));
                    b = sprites.get(nm);
                    if (b == null) b = tileBitmap(t, v);
                } else {
                    b = tileBitmap(t, v);
                }
                if (b == null) continue;
                if (t == World.ROCK && !(game != null && game.onRoadCell((c + 0.5f) * World.TILE, (r + 0.5f) * World.TILE))) {
                    String baseName = hash01(c * 11 + 1, r * 5 + 3) < 0.35f
                            ? ("tile_forest_" + ((c + r) & 1)) : ("tile_grass_" + (Math.abs(c * 3 + r) % 5));
                    Bitmap base = sprites.get(baseName);
                    if (base != null) {
                        dstRect.set(dc * BG_TILE_PX, dr * BG_TILE_PX, (dc + 1) * BG_TILE_PX, (dr + 1) * BG_TILE_PX);
                        canvas.drawBitmap(base, null, dstRect, pix);
                    }
                    // 近景山体由 drawMountains() 用跨格的不规则山脊实时绘制
                    continue;
                }
                dstRect.set(dc * BG_TILE_PX, dr * BG_TILE_PX, (dc + 1) * BG_TILE_PX, (dr + 1) * BG_TILE_PX);
                canvas.drawBitmap(b, null, dstRect, pix);
            }
        }
        chunkCache.put(key, bmp);
        return bmp;
    }

    private void paintRoadTile(int c, int r) {
        if (world == null) return;
        byte ter = world.terrainCell(c, r);
        boolean hasRoad = game != null && game.onRoadCell((c + 0.5f) * World.TILE, (r + 0.5f) * World.TILE);
        String name;
        if (!hasRoad) {
            name = "tile_grass_" + (Math.abs(c * 3 + r) % 5);
        } else {
            name = ter == World.BRIDGE ? ("tile_bridge_" + ((c + r) & 1)) : ("tile_dirt_" + ((c + r) & 1));
        }
        Bitmap b = sprites.get(name);
        if (b == null) return;
        int cc = c / CHUNK_TILES, cr = r / CHUNK_TILES;
        Bitmap chunk = chunkBitmap(cc, cr);
        if (chunk == null) return;
        Canvas canvas = new Canvas(chunk);
        int lc = c - cc * CHUNK_TILES;
        int lr = r - cr * CHUNK_TILES;
        if (!hasRoad) {
            Bitmap base = sprites.get("tile_grass_" + (Math.abs(c * 3 + r) % 5));
            if (base != null) {
                dstRect.set(lc * BG_TILE_PX, lr * BG_TILE_PX, (lc + 1) * BG_TILE_PX, (lr + 1) * BG_TILE_PX);
                canvas.drawBitmap(base, null, dstRect, pix);
            }
        }
        dstRect.set(lc * BG_TILE_PX, lr * BG_TILE_PX, (lc + 1) * BG_TILE_PX, (lr + 1) * BG_TILE_PX);
        canvas.drawBitmap(b, null, dstRect, pix);
    }

    private void drainRoadEvents() {
        if (game == null) return;
        while (!game.roadEvents.isEmpty()) {
            int[] rc = game.roadEvents.remove(0);
            paintRoadTile(rc[0], rc[1]);
        }
    }

    private static float hash01(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        n = (n ^ (n >>> 16));
        return (n & 0xFFFF) / 65535f;
    }

    // ================== 镜头/六边形 ==================
    private void clampCamera() {
        if (world == null) return;
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        if (halfW * 2f >= worldW) camX = worldW * 0.5f;
        else camX = clamp(camX, halfW, worldW - halfW);
        if (halfH * 2f >= worldH) camY = worldH * 0.5f;
        else camY = clamp(camY, halfH, worldH - halfH);
    }

    private void setZoom(float z) {
        zoom = clamp(z, minZoom, MAX_ZOOM);
        ppu = baseScale * zoom;
        clampCamera();
    }

    private void jumpFromMinimap(float x, float y) {
        if (minimapRect.width() <= 0) return;
        float innerL = minimapRect.left + dp(2), innerT = minimapRect.top + dp(2);
        float innerW = minimapRect.width() - dp(4), innerH = minimapRect.height() - dp(4);
        camX = clamp((x - innerL) / innerW, 0f, 1f) * worldW;
        camY = clamp((y - innerT) / innerH, 0f, 1f) * worldH;
        clampCamera();
    }

    // 尖顶六边形（axial 坐标）
    private static float hexW() { return (float) (Math.sqrt(3.0) * Game.HEX_R); }
    private float hexCenterX(int q, int r) { return (float) (Math.sqrt(3.0) * Game.HEX_R * (q + r * 0.5f)); }
    private float hexCenterY(int r) { return 1.5f * Game.HEX_R * r; }

    private int[] worldToHex(float x, float y) {
        float q = (float) ((Math.sqrt(3.0) / 3.0 * x - y / 3.0) / Game.HEX_R);
        float r = (2f / 3f * y) / Game.HEX_R;
        float cx = q, cz = r, cy = -cx - cz;
        int rx = Math.round(cx), ry = Math.round(cy), rz = Math.round(cz);
        float dx = Math.abs(rx - cx), dy = Math.abs(ry - cy), dz = Math.abs(rz - cz);
        if (dx > dy && dx > dz) rx = -ry - rz;
        else if (dy > dz) ry = -rx - rz;
        else rz = -rx - ry;
        return new int[]{rx, rz};
    }

    private void buildHexPath(Canvas c, float px, float py, float radiusPx) {
        hexPath.reset();
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(-90 + i * 60);
            float vx = px + (float) Math.cos(a) * radiusPx;
            float vy = py + (float) Math.sin(a) * radiusPx;
            if (i == 0) hexPath.moveTo(vx, vy); else hexPath.lineTo(vx, vy);
        }
        hexPath.close();
    }

    // ================== 绘制入口 ==================
    @Override
    protected void onDraw(Canvas c) {
        if (startScreen || game == null || world == null) {
            drawStartScreen(c);
            if (updateState != UPD_NONE && !panelHidden) drawUpdateOverlay(c);
            drawSystemToast(c);
            return;
        }
        c.drawColor(0xFF0A1016);
        drainRoadEvents();
        scale = ppu;
        drawMap(c);
        drawTimeWeather(c);
        drawHud(c);
        if (observeMode) drawObserver(c);
        if (techOpen) drawTechTree(c);
        if (settingsOpen || aboutOpen) drawSettings(c);
        if (radialOpen) drawRadial(c);
        if (updateState != UPD_NONE && !panelHidden) drawUpdateOverlay(c);
        drawSystemToast(c);
    }

    // ================== 开始界面 ==================
    private void drawStartScreen(Canvas c) {
        // 夜空渐变
        fillPaint.setShader(new LinearGradient(0f, 0f, 0f, viewH,
                0xFF050D18, 0xFF0C2338, Shader.TileMode.CLAMP));
        fillPaint.setColor(0xFFFFFFFF);
        c.drawRect(0f, 0f, viewW, viewH, fillPaint);
        fillPaint.setShader(null);
        // 极光般的淡绿/淡紫横带，增加纵深
        for (int k = 0; k < 3; k++) {
            float y = viewH * (0.18f + k * 0.07f) + (float) Math.sin(timeSec * 0.18f + k) * dp(8f);
            fillPaint.setColor(0x0E7FE8B0);
            c.drawRect(0f, y, viewW, y + dp(34f), fillPaint);
        }
        // 星空
        for (int k = 0; k < 120; k++) {
            float x = hash01(k * 13 + 1, 3) * viewW;
            float y = hash01(k * 29 + 5, 7) * viewH * 0.62f;
            float tw = 0.55f + 0.45f * (float) Math.sin(timeSec * 1.4f + k * 1.3f);
            int a = (int) (50 + 160 * tw);
            fillPaint.setColor((a << 24) | 0xFFF6EBC8);
            float sz = (k % 11 == 0) ? dp(1.9f) : dp(1.1f);
            c.drawRect(x, y, x + sz, y + sz, fillPaint);
        }
        // 月亮与月晕
        fillPaint.setColor(0x18F2E8CC);
        c.drawCircle(viewW * 0.80f, viewH * 0.20f, dp(86f), fillPaint);
        fillPaint.setColor(0x22F2E8CC);
        c.drawCircle(viewW * 0.80f, viewH * 0.20f, dp(58f), fillPaint);
        fillPaint.setColor(0xFFF2E8CC);
        c.drawCircle(viewW * 0.80f, viewH * 0.20f, dp(30f), fillPaint);
        fillPaint.setColor(0xFFE2D6B8);
        c.drawCircle(viewW * 0.80f + dp(9f), viewH * 0.20f - dp(4f), dp(24f), fillPaint);
        fillPaint.setColor(0xFFF2E8CC);
        c.drawCircle(viewW * 0.80f - dp(5f), viewH * 0.20f + dp(4f), dp(23f), fillPaint);
        // 远山（多层不规则轮廓）
        drawStartRidge(c, 0.56f, 0.10f, 0xFF122436, 11, 0.055f);
        drawStartRidge(c, 0.63f, 0.075f, 0xFF17313F, 13, 0.041f);
        drawStartRidge(c, 0.70f, 0.06f, 0xFF1C3B40, 9, 0.031f);
        // 海面/地面
        fillPaint.setColor(0xFF0C202C);
        c.drawRect(0f, viewH * 0.70f, viewW, viewH, fillPaint);
        fillPaint.setColor(0xFF102C28);
        c.drawRect(0f, viewH * 0.76f, viewW, viewH, fillPaint);
        // 水面反光
        for (int k = 0; k < 26; k++) {
            float y = viewH * 0.705f + k * dp(2.4f);
            float x = hash01(k * 17 + 3, 19) * viewW;
            fillPaint.setColor(0x166FD8D0);
            c.drawRect(x, y, x + dp(28f + hash01(k, 23) * 60f), y + dp(1.1f), fillPaint);
        }
        // 前景山坡
        Path hill = new Path();
        hill.moveTo(0f, viewH);
        hill.lineTo(0f, viewH * 0.78f);
        hill.quadTo(viewW * 0.18f, viewH * 0.70f, viewW * 0.36f, viewH * 0.79f);
        hill.quadTo(viewW * 0.58f, viewH * 0.88f, viewW * 0.74f, viewH * 0.79f);
        hill.quadTo(viewW * 0.88f, viewH * 0.72f, viewW, viewH * 0.82f);
        hill.lineTo(viewW, viewH);
        hill.close();
        fillPaint.setColor(0xFF0A1A16);
        c.drawPath(hill, fillPaint);
        // 暖色营火/窗口光晕
        float flicker = 0.75f + 0.25f * (float) Math.sin(timeSec * 5f);
        fillPaint.setColor(((int) (26 * flicker) << 24) | 0xFFB040);
        c.drawCircle(viewW * 0.24f, viewH * 0.715f, dp(74f) * flicker, fillPaint);
        // 场景：主城、房屋、树林、士兵、僵尸
        drawPortraitSprite(c, "tree_big", viewW * 0.055f, viewH * 0.71f, dp(78), dp(104));
        drawPortraitSprite(c, "house", viewW * 0.125f, viewH * 0.735f, dp(90), dp(78));
        drawPortraitSprite(c, "townhall", viewW * 0.235f, viewH * 0.665f, dp(174), dp(146));
        drawPortraitSprite(c, "academy", viewW * 0.335f, viewH * 0.755f, dp(88), dp(74));
        drawPortraitSprite(c, "tree_big", viewW * 0.405f, viewH * 0.73f, dp(68), dp(92));
        drawPortraitSprite(c, "farm", viewW * 0.47f, viewH * 0.79f, dp(78), dp(54));
        drawPortraitSprite(c, "soldier_e0_stone_v0_a", viewW * 0.57f, viewH * 0.76f, dp(52), dp(74));
        drawPortraitSprite(c, "zombie_brute_v0", viewW * 0.86f, viewH * 0.70f, dp(86), dp(114));
        drawPortraitSprite(c, "zombie_walker_v0_a", viewW * 0.74f, viewH * 0.75f, dp(52), dp(80));
        drawPortraitSprite(c, "zombie_runner_v0_a", viewW * 0.93f, viewH * 0.79f, dp(48), dp(72));
        // 飘散火星
        for (int k = 0; k < 18; k++) {
            float p = (timeSec * 0.16f + hash01(k * 7 + 1, 31)) % 1f;
            float x = viewW * 0.24f + (hash01(k * 13, 37) - 0.5f) * dp(140f);
            float y = viewH * 0.72f - p * dp(110f);
            int a = (int) ((1f - p) * 150f);
            fillPaint.setColor((a << 24) | 0xFFD060);
            float sz = dp(1.2f + hash01(k, 41) * 1.6f);
            c.drawCircle(x, y, sz, fillPaint);
        }
        // 标题区域
        float cx = viewW * 0.5f;
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setShadowLayer(dp(4f), 0f, dp(4f), 0xDD000000);
        textPaint.setTextSize(dp(Math.min(46f, viewW * 0.052f)));
        textPaint.setColor(0xFFFFD76A);
        c.drawText("僵尸与帝国", cx, viewH * 0.30f, textPaint);
        // 标题下装饰线
        strokePaint.setColor(0x99FFD76A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawLine(cx - dp(120f), viewH * 0.34f, cx - dp(16f), viewH * 0.34f, strokePaint);
        c.drawLine(cx + dp(16f), viewH * 0.34f, cx + dp(120f), viewH * 0.34f, strokePaint);
        fillPaint.setColor(0xFFFFD76A);
        c.drawCircle(cx, viewH * 0.34f, dp(2.2f), fillPaint);
        textPaint.setShadowLayer(dp(1.6f), 0f, dp(1.6f), 0xAA000000);
        textPaint.setTextSize(dp(12f));
        textPaint.setColor(0xFFD9E4EE);
        c.drawText("沙盒文明模拟 · 从旧石器到铁器 · 与僵尸争夺大陆", cx, viewH * 0.385f, textPaint);
        textPaint.clearShadowLayer();
        // 按钮
        float bw = dp(238), bh = dp(46), gap = dp(12);
        if (saveAvailable) {
            float top = viewH * 0.47f;
            startContinueRect.set(cx - bw * 0.5f, top, cx + bw * 0.5f, top + bh);
            startNewRect.set(cx - bw * 0.5f, top + bh + gap, cx + bw * 0.5f, top + 2 * bh + gap);
            drawStartButton(c, startContinueRect, "继续游戏", true);
            drawStartButton(c, startNewRect, "新的世界", false);
        } else {
            float top = viewH * 0.50f;
            startContinueRect.setEmpty();
            startNewRect.set(cx - bw * 0.5f, top, cx + bw * 0.5f, top + bh);
            drawStartButton(c, startNewRect, "开始游戏", true);
        }
    }

    /** 不规则远山轮廓（非方格） */
    private void drawStartRidge(Canvas c, float baseY, float amp, int color, int peaks, float step) {
        Path p = new Path();
        p.moveTo(0f, viewH);
        p.lineTo(0f, viewH * baseY);
        for (int i = 0; i <= peaks; i++) {
            float t = i / (float) peaks;
            float x = t * viewW;
            float y = viewH * (baseY - hash01(i * 17 + 3, 59) * amp * (0.55f + 0.45f * (float) Math.sin(t * 3.14f)));
            p.lineTo(x, y);
            if (i < peaks) {
                float x2 = x + viewW / peaks * 0.5f;
                float y2 = viewH * (baseY - amp * step * (0.35f + hash01(i * 29, 61) * 0.6f));
                p.lineTo(x2, y2);
            }
        }
        p.lineTo(viewW, viewH);
        p.close();
        fillPaint.setColor(color);
        c.drawPath(p, fillPaint);
    }

    private void drawStartButton(Canvas c, RectF r, String label, boolean primary) {
        // 底部投影
        fillPaint.setColor(0x66000000);
        c.drawRoundRect(new RectF(r.left, r.top + dp(3f), r.right, r.bottom + dp(3f)), dp(14), dp(14), fillPaint);
        if (primary) {
            fillPaint.setShader(new LinearGradient(0f, r.top, 0f, r.bottom, 0xFF3C6B4C, 0xFF234534, Shader.TileMode.CLAMP));
            fillPaint.setColor(0xFFFFFFFF);
            c.drawRoundRect(r, dp(14), dp(14), fillPaint);
            fillPaint.setShader(null);
        } else {
            fillPaint.setShader(new LinearGradient(0f, r.top, 0f, r.bottom, 0xE61E3244, 0xE60E1B28, Shader.TileMode.CLAMP));
            fillPaint.setColor(0xFFFFFFFF);
            c.drawRoundRect(r, dp(14), dp(14), fillPaint);
            fillPaint.setShader(null);
        }
        // 顶部高光
        fillPaint.setColor(0x14FFFFFF);
        c.drawRoundRect(new RectF(r.left + dp(3f), r.top + dp(2f), r.right - dp(3f), r.top + dp(17f)),
                dp(11), dp(11), fillPaint);
        strokePaint.setColor(primary ? 0xFFFFD76A : 0x88506A80);
        strokePaint.setStrokeWidth(dp(primary ? 1.8f : 1.3f));
        c.drawRoundRect(r, dp(14), dp(14), strokePaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(15.5f));
        textPaint.setShadowLayer(dp(1.6f), 0f, dp(1.4f), 0xCC000000);
        textPaint.setColor(primary ? 0xFFFFE58A : 0xFFE8F0F8);
        c.drawText(label, r.centerX(), r.centerY() + dp(5.2f), textPaint);
        textPaint.clearShadowLayer();
    }

    private void drawMap(Canvas c) {
        c.save();
        c.clipRect(0, 0, viewW, viewH);
        c.save();
        float bgPxPerWorld = (float) BG_TILE_PX / World.TILE;
        float bgScale = ppu / bgPxPerWorld;
        c.translate(viewW * 0.5f - camX * ppu, viewH * 0.5f - camY * ppu);
        c.scale(bgScale, bgScale);
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        int visibleChunksX = (int) Math.ceil((halfW * 2f) / (CHUNK_TILES * World.TILE)) + 1;
        int visibleChunksY = (int) Math.ceil((halfH * 2f) / (CHUNK_TILES * World.TILE)) + 1;
        if ((long) visibleChunksX * visibleChunksY > 56 && overviewBmp != null) {
            // 缩到全局视野：用 8px/格的整图概览（避免一次加载几百个分块）
            dstRect.set(0f, 0f, worldW * bgPxPerWorld, worldH * bgPxPerWorld);
            c.drawBitmap(overviewBmp, null, dstRect, pix);
        } else {
            float chunkWorld = CHUNK_TILES * World.TILE;
            int cc0 = Math.max(0, (int) Math.floor((camX - halfW) / chunkWorld));
            int cc1 = Math.min((world.cols - 1) / CHUNK_TILES, (int) Math.floor((camX + halfW) / chunkWorld));
            int cr0 = Math.max(0, (int) Math.floor((camY - halfH) / chunkWorld));
            int cr1 = Math.min((world.rows - 1) / CHUNK_TILES, (int) Math.floor((camY + halfH) / chunkWorld));
            for (int cy = cr0; cy <= cr1; cy++) {
                for (int cx = cc0; cx <= cc1; cx++) {
                    Bitmap bmp = chunkBitmap(cx, cy);
                    c.drawBitmap(bmp, cx * CHUNK_TILES * BG_TILE_PX, cy * CHUNK_TILES * BG_TILE_PX, pix);
                }
            }
        }
        c.restore();
        drawMountains(c);
        drawWaterShimmer(c);
        drawHexZone(c);
        drawDecals(c);
        drawEntities(c);
        drawShips(c);
        drawProjectiles(c);
        drawParticles(c);
        drawFloatTexts(c);
        c.restore();
    }

    /** 近景群山：跨格不规则山峰（后山、亮暗坡面、雪脊、岩层裂缝、山脚松林），拒绝方格灰墙 */
    private void drawMountains(Canvas c) {
        if (world == null) return;
        float tilePx = World.TILE * ppu;
        if (tilePx < 5f) return; // 缩到全图时用概览
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        int c0 = Math.max(0, (int) Math.floor((camX - halfW) / World.TILE) - 2);
        int c1 = Math.min(world.cols - 1, (int) Math.floor((camX + halfW) / World.TILE) + 2);
        int r0 = Math.max(0, (int) Math.floor((camY - halfH) / World.TILE) - 3);
        int r1 = Math.min(world.rows - 1, (int) Math.floor((camY + halfH) / World.TILE) + 1);
        for (int r = r0; r <= r1; r++) {
            for (int col = c0; col <= c1; col++) {
                if (world.terrainCell(col, r) != World.ROCK) continue;
                float h1 = hash01(col * 13 + 5, r * 17 + 3);
                float h2 = hash01(col * 7 + 1, r * 11 + 9);
                float h3 = hash01(col * 19 + 7, r * 5 + 2);
                float pk = hash01(col * 31 + 7, r * 23 + 11);
                float cx = sx((col + 0.5f) * World.TILE + (h1 - 0.5f) * 10f);
                float baseY = sy((r + 1) * World.TILE + 1f);
                // 山脚整片岩基，把相邻山体连成山脉
                fillPoly(c, new float[]{
                        cx - tilePx * 1.05f, baseY + 1f,
                        cx - tilePx * 0.80f, baseY - tilePx * (0.28f + h2 * 0.12f),
                        cx - tilePx * 0.20f, baseY - tilePx * 0.40f,
                        cx + tilePx * 0.35f, baseY - tilePx * 0.34f,
                        cx + tilePx * 0.86f, baseY - tilePx * (0.25f + h3 * 0.12f),
                        cx + tilePx * 1.05f, baseY + 1f}, 0xFF3C4C52);
                boolean tall = pk > 0.52f;
                float height = tilePx * (tall ? (1.75f + h2 * 1.35f) : (0.50f + h1 * 0.55f));
                float halfBase = tilePx * (tall ? (1.15f + h3 * 0.85f) : (0.95f + h3 * 0.55f));
                float apexX = cx + (h3 - 0.5f) * tilePx * 0.55f;
                float topY = baseY - height;
                float ridgeX = apexX + (h1 - 0.5f) * tilePx * 0.28f;
                float kinkL = topY + height * (0.30f + h1 * 0.10f);
                float kinkR = topY + height * (0.26f + h2 * 0.12f);
                // 后山（更暗、更矮，增加纵深）
                fillPoly(c, new float[]{
                        apexX + (h2 - 0.5f) * tilePx * 0.9f, topY + height * 0.10f,
                        apexX + halfBase * 1.18f, baseY,
                        apexX - halfBase * 1.05f, baseY}, 0xFF31434A);
                // 山体左亮面
                fillPoly(c, new float[]{
                        apexX, topY,
                        apexX - halfBase * 0.38f, kinkL,
                        apexX - halfBase * 0.82f, baseY,
                        ridgeX, baseY,
                        apexX - halfBase * 0.05f, topY + height * 0.55f}, 0xFF7C8C8C);
                // 山体右暗面
                fillPoly(c, new float[]{
                        apexX, topY,
                        apexX + halfBase * 0.34f, kinkR,
                        apexX + halfBase * 0.86f, baseY,
                        ridgeX, baseY,
                        apexX + halfBase * 0.05f, topY + height * 0.55f}, 0xFF4C5E64);
                // 山脊亮线
                fillPoly(c, new float[]{
                        apexX, topY,
                        ridgeX + tilePx * 0.06f, baseY,
                        ridgeX - tilePx * 0.07f, baseY,
                        apexX - tilePx * 0.04f, topY + height * 0.35f}, 0xFF9AA9A5);
                if (tall && pk > 0.63f) {
                    // 雪顶（不规则锯齿下沿，只覆盖很高的山尖）
                    float sl = 0.55f, sr = 0.50f;
                    float snowLx = apexX + (apexX - halfBase * 0.38f - apexX) * sl;
                    float snowLy = topY + (kinkL - topY) * sl;
                    float snowRx = apexX + (apexX + halfBase * 0.34f - apexX) * sr;
                    float snowRy = topY + (kinkR - topY) * sr;
                    fillPoly(c, new float[]{
                            apexX, topY,
                            snowLx, snowLy,
                            apexX - halfBase * 0.15f, topY + height * 0.17f,
                            apexX - halfBase * 0.04f, topY + height * 0.14f,
                            apexX + halfBase * 0.04f, topY + height * 0.19f,
                            apexX + halfBase * 0.13f, topY + height * 0.15f,
                            snowRx, snowRy}, 0xFFDDE7E1);
                    fillPoly(c, new float[]{
                            apexX, topY,
                            snowRx, snowRy,
                            apexX + halfBase * 0.13f, topY + height * 0.15f,
                            apexX + halfBase * 0.04f, topY + height * 0.19f,
                            apexX + halfBase * 0.01f, topY + height * 0.22f}, 0xFFC5D2CE);
                }
                if (tall) {
                    // 岩层横纹
                    strokePaint.setColor(0x70404F55);
                    strokePaint.setStrokeWidth(Math.max(1f, tilePx * 0.035f));
                    for (int k = 1; k <= 3; k++) {
                        float t = 0.30f + k * 0.16f;
                        float ly = topY + height * t;
                        float lx = apexX + halfBase * 0.75f * t;
                        float rx = ridgeX + tilePx * 0.03f;
                        c.drawLine(rx, ly, lx, ly + tilePx * 0.07f, strokePaint);
                    }
                    // 竖向裂缝
                    strokePaint.setColor(0x80404F55);
                    c.drawLine(apexX + halfBase * 0.08f, topY + height * 0.34f,
                            apexX + halfBase * 0.20f, baseY - tilePx * 0.15f, strokePaint);
                }
                // 山脚松林剪影
                if (pk > 0.18f && pk < 0.72f) {
                    int trees = 1 + (int) (h1 * 3f);
                    for (int k = 0; k < trees; k++) {
                        float th = tilePx * (0.26f + hash01(col * 17 + k, r * 29 + k) * 0.24f);
                        float tx = cx + (hash01(col * 41 + k * 7, r * 13 + 3) - 0.5f) * tilePx * 1.25f;
                        float ty = baseY - th;
                        fillPoly(c, new float[]{
                                tx, ty,
                                tx + th * 0.42f, baseY - th * 0.05f,
                                tx - th * 0.42f, baseY - th * 0.05f}, 0xFF1F3629);
                        fillPoly(c, new float[]{
                                tx, ty + th * 0.22f,
                                tx + th * 0.52f, baseY,
                                tx - th * 0.52f, baseY}, 0xFF284534);
                    }
                }
                // 山脚投影
                fillPaint.setColor(0x44212D30);
                dstRect.set(cx - tilePx * 0.95f, baseY - tilePx * 0.10f,
                        cx + tilePx * 0.95f, baseY + tilePx * 0.10f);
                c.drawOval(dstRect, fillPaint);
            }
        }
    }

    private void fillPoly(Canvas c, float[] pts, int color) {
        fillPaint.setColor(color);
        hexPath.reset();
        hexPath.moveTo(pts[0], pts[1]);
        for (int i = 2; i + 1 < pts.length; i += 2) hexPath.lineTo(pts[i], pts[i + 1]);
        hexPath.close();
        c.drawPath(hexPath, fillPaint);
    }

    // ================== 昼夜与自然现象 ==================
    private void drawTimeWeather(Canvas c) {
        if (game == null) return;
        float h = game.hourOfDay();
        // 夜晚压暗（蓝黑）
        float nightA = 0f;
        if (h >= 19f || h < 5f) nightA = 0.52f;
        else if (h >= 17f && h < 19f) nightA = (h - 17f) / 2f * 0.52f;
        else if (h >= 5f && h < 7f) nightA = (1f - (h - 5f) / 2f) * 0.52f;
        if (nightA > 0.01f) {
            fillPaint.setColor(((int) (clamp(nightA, 0f, 1f) * 255) << 24) | 0x0A1630);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
        }
        // 黄昏/凌晨太阳散射的暖黄色
        float warm = 0f;
        if (h >= 16.5f && h < 19.5f) warm = 1f - Math.abs(h - 18f) / 1.5f;
        else if (h >= 4.5f && h < 7.5f) warm = 1f - Math.abs(h - 6f) / 1.5f;
        warm = clamp(warm, 0f, 1f);
        if (warm > 0.02f) {
            fillPaint.setColor(((int) (warm * 105f) << 24) | 0xFFB02E);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            float r = Math.min(viewW, viewH) * (0.26f + 0.1f * warm);
            fillPaint.setColor(((int) (warm * 90f) << 24) | 0xFFE178);
            c.drawCircle(viewW * 0.80f, viewH * 0.20f, r, fillPaint);
        }
        // 夜晚星空（固定位置闪烁）
        float starA = 0f;
        if (h >= 20f || h < 4f) starA = 1f;
        else if (h >= 18f && h < 20f) starA = (h - 18f) / 2f;
        else if (h >= 4f && h < 6f) starA = 1f - (h - 4f) / 2f;
        starA = clamp(starA, 0f, 1f);
        if (starA > 0.03f) {
            for (int k = 0; k < 120; k++) {
                float x = hash01(k * 13 + 1, 7) * viewW;
                float y = hash01(k * 29 + 3, 11) * viewH;
                float tw = 0.55f + 0.45f * (float) Math.sin(timeSec * 1.8f + k * 1.7f);
                int a = (int) (starA * (75f + 130f * tw));
                if (a <= 6) continue;
                fillPaint.setColor((a << 24) | 0xFFF6EBC8);
                float sz = k % 7 == 0 ? dp(1.8f) : dp(1.1f);
                c.drawRect(x, y, x + sz, y + sz, fillPaint);
            }
            // 月亮
            fillPaint.setColor((int) (starA * 190) << 24 | 0xFFF2E8CC);
            c.drawCircle(viewW * 0.18f, viewH * 0.20f, dp(15f), fillPaint);
            fillPaint.setColor((int) (starA * 140) << 24 | 0xE8DCC0);
            c.drawCircle(viewW * 0.18f + dp(5f), viewH * 0.20f - dp(3f), dp(13f), fillPaint);
        }
        int wk = game.weatherKind;
        if (wk == Game.WEATHER_RAIN || wk == Game.WEATHER_STORM) {
            int drops = wk == Game.WEATHER_STORM ? 120 : 55;
            strokePaint.setColor(wk == Game.WEATHER_STORM ? 0x88A9C6E0 : 0x66BFD9EE);
            strokePaint.setStrokeWidth(dp(1f));
            for (int k = 0; k < drops; k++) {
                float x = hash01(k * 17 + 5, 23) * (viewW + 120f) - 60f;
                float speed = 260f + hash01(k * 7 + 2, 31) * 180f;
                float y = ((hash01(k * 23 + 9, 37) * (viewH + 80f)) + timeSec * speed) % (viewH + 80f) - 40f;
                float len = dp(9f) + hash01(k, 41) * dp(7f);
                c.drawLine(x, y, x - len * 0.35f, y + len, strokePaint);
            }
            if (wk == Game.WEATHER_STORM) {
                int tick = (int) (timeSec * 1.6f);
                if (hash01(tick * 7 + 1, 53) < 0.32f) {
                    int a = (int) (40f + 60f * Math.abs(Math.sin(timeSec * 30f)));
                    fillPaint.setColor((a << 24) | 0xFFFFFFE0);
                    c.drawRect(0f, 0f, viewW, viewH, fillPaint);
                }
            }
        } else if (wk == Game.WEATHER_FOG) {
            fillPaint.setColor(0x38C8D2DA);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            for (int k = 0; k < 5; k++) {
                float y = ((hash01(k * 11 + 3, 59) * viewH) + timeSec * 6f) % viewH;
                fillPaint.setColor(0x1EFFFFFF);
                c.drawRect(0f, y, viewW, y + dp(26f), fillPaint);
            }
        } else if (wk == Game.WEATHER_WIND) {
            strokePaint.setColor(0x55E8F2F8);
            strokePaint.setStrokeWidth(dp(1f));
            for (int k = 0; k < 16; k++) {
                float x = ((hash01(k * 13 + 2, 61) * (viewW + 180f)) + timeSec * (140f + k * 6f)) % (viewW + 180f) - 160f;
                float y = hash01(k * 19 + 7, 67) * viewH;
                float len = dp(18f) + hash01(k, 71) * dp(22f);
                c.drawLine(x, y, x + len, y - dp(2.5f), strokePaint);
            }
        }
        drawCrisisVisuals(c);
    }

    /** 四种危机各自的专属视觉特效：寒潮飘雪结霜 / 洪水暴雨涨水 / 旱灾热浪龟裂 / 尸潮红色警报 */
    private void drawCrisisVisuals(Canvas c) {
        if (game == null || game.crisisKind == Game.CRISIS_NONE) return;
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 3.2f);
        if (game.crisisKind == Game.CRISIS_COLD) {
            fillPaint.setColor(0x241E5A8C);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            // 屏幕边缘结霜
            fillPaint.setColor((int) (30 + 30 * pulse) << 24 | 0xDDEEFF);
            c.drawRect(0f, 0f, viewW, dp(26f), fillPaint);
            c.drawRect(0f, viewH - dp(26f), viewW, viewH, fillPaint);
            c.drawRect(0f, 0f, dp(26f), viewH, fillPaint);
            c.drawRect(viewW - dp(26f), 0f, viewW, viewH, fillPaint);
            // 飘雪
            fillPaint.setColor(0xD8F2FAFF);
            for (int k = 0; k < 90; k++) {
                float x = (hash01(k * 17 + 3, 71) * (viewW + 120f)
                        + timeSec * (18f + hash01(k, 73) * 28f)) % (viewW + 120f) - 60f;
                float y = (hash01(k * 23 + 5, 79) * (viewH + 80f)
                        + timeSec * (34f + hash01(k * 3, 83) * 42f)) % (viewH + 80f) - 40f;
                float sz = dp(1.4f) + hash01(k * 7, 89) * dp(2.2f);
                c.drawCircle(x, y, sz, fillPaint);
            }
        } else if (game.crisisKind == Game.CRISIS_FLOOD) {
            fillPaint.setColor(0x2A16354F);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            // 暴雨
            strokePaint.setColor(0x99B8D4EA);
            strokePaint.setStrokeWidth(dp(1.1f));
            for (int k = 0; k < 150; k++) {
                float x = hash01(k * 13 + 7, 97) * (viewW + 140f) - 70f;
                float y = (hash01(k * 29 + 9, 101) * (viewH + 100f) + timeSec * (330f + hash01(k, 103) * 150f))
                        % (viewH + 100f) - 50f;
                float len = dp(10f) + hash01(k * 5, 107) * dp(9f);
                c.drawLine(x, y, x - len * 0.4f, y + len, strokePaint);
            }
            // 上涨的浑浊水面与泥泞
            int rise = (int) (viewH * (0.055f + 0.02f * pulse));
            fillPaint.setColor(0x553B6A7A);
            c.drawRect(0f, viewH - rise, viewW, viewH, fillPaint);
            for (int k = 0; k < 14; k++) {
                float y = viewH - rise - dp(4f) + (float) Math.sin(timeSec * 2f + k * 1.7f) * dp(2f);
                float x = hash01(k * 11, 109) * viewW;
                fillPaint.setColor(0x33D8F0F2);
                c.drawRect(x, y, x + dp(40f + hash01(k, 113) * 60f), y + dp(2f), fillPaint);
            }
        } else if (game.crisisKind == Game.CRISIS_DROUGHT) {
            fillPaint.setColor(0x2A8A5A16);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            // 热浪
            strokePaint.setColor((int) (35 + 25 * pulse) << 24 | 0xFFD070);
            strokePaint.setStrokeWidth(dp(1.4f));
            for (int k = 0; k < 10; k++) {
                float y = viewH * (0.12f + k * 0.085f) + (float) Math.sin(timeSec * 1.7f + k) * dp(5f);
                c.drawLine(0f, y, viewW, y + (float) Math.sin(timeSec * 1.1f + k * 0.8f) * dp(8f), strokePaint);
            }
            // 龟裂的地面
            strokePaint.setColor(0x663A2410);
            strokePaint.setStrokeWidth(dp(1.1f));
            for (int k = 0; k < 16; k++) {
                float x = hash01(k * 19 + 3, 127) * viewW;
                float y = hash01(k * 31 + 7, 131) * viewH;
                float a = hash01(k * 11, 137) * 6.28f;
                float len = dp(26f) + hash01(k * 7, 139) * dp(46f);
                c.drawLine(x, y, x + (float) Math.cos(a) * len, y + (float) Math.sin(a) * len, strokePaint);
                c.drawLine(x + (float) Math.cos(a) * len * 0.5f, y + (float) Math.sin(a) * len * 0.5f,
                        x + (float) Math.cos(a + 1.1f) * len * 0.45f, y + (float) Math.sin(a + 1.1f) * len * 0.45f, strokePaint);
            }
            // 毒辣的太阳光晕
            fillPaint.setColor((int) (24 + 18 * pulse) << 24 | 0xFFE080);
            c.drawCircle(viewW * 0.82f, viewH * 0.16f, Math.min(viewW, viewH) * 0.20f, fillPaint);
        } else if (game.crisisKind == Game.CRISIS_HORDE) {
            int a = (int) (18 + 28 * pulse);
            fillPaint.setColor((a << 24) | 0xAA1010);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            // 红色警报边框与条纹
            fillPaint.setColor(((int) (60 + 70 * pulse) << 24) | 0xFF2A1A);
            c.drawRect(0f, 0f, viewW, dp(5f), fillPaint);
            c.drawRect(0f, viewH - dp(5f), viewW, viewH, fillPaint);
            c.drawRect(0f, 0f, dp(5f), viewH, fillPaint);
            c.drawRect(viewW - dp(5f), 0f, viewW, viewH, fillPaint);
            strokePaint.setColor((int) (55 + 60 * pulse) << 24 | 0xFF6050);
            strokePaint.setStrokeWidth(dp(1.4f));
            for (int k = 0; k < 9; k++) {
                float y = viewH * (0.18f + k * 0.08f);
                float x = viewW - ((timeSec * 120f + k * 90f) % (viewW + 240f)) + 120f;
                c.drawLine(x, y, x + dp(70f), y, strokePaint);
            }
        }
    }

    private void drawWaterShimmer(Canvas c) {
        // 波光固定在世界网格上、缓慢明暗，不再每秒随机换位置（旧版像满屏乱跳的白色小横线）
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        int c0 = (int) Math.floor((camX - halfW) / 96f), c1 = (int) Math.floor((camX + halfW) / 96f);
        int r0 = (int) Math.floor((camY - halfH) / 96f), r1 = (int) Math.floor((camY + halfH) / 96f);
        for (int r = r0; r <= r1; r++) {
            for (int cc = c0; cc <= c1; cc++) {
                if (hash01(cc * 37 + 11, r * 53 + 29) > 0.34f) continue;
                float wx = (cc + 0.2f + hash01(cc * 7 + 1, r * 13 + 5) * 0.6f) * 96f;
                float wy = (r + 0.25f + hash01(cc * 17 + 3, r * 19 + 7) * 0.5f) * 96f;
                byte t = world.terrainAt(wx, wy);
                if (!World.isOceanTerrain(t) && t != World.RIVER) continue;
                float phase = hash01(cc * 5 + 2, r * 3 + 9) * 6.283f;
                float a = 0.08f + 0.20f * (0.5f + 0.5f * (float) Math.sin(timeSec * 1.6f + phase));
                fillPaint.setColor(((int) (clamp(a, 0f, 0.4f) * 255) << 24) | 0xD6F0F0);
                float px = sx(wx), py = sy(wy);
                c.drawRect(px, py, px + 7f * ppu, py + Math.max(1.5f, 1.1f * ppu), fillPaint);
            }
        }
    }

    private void drawHexZone(Canvas c) {
        if (!creativeMode || game.awaitingMain) return;
        float zr = game.zoneRadius(), zr2 = zr * zr;
        HashSet<Long> seen = new HashSet<Long>();
        hedgePaint.setColor(0x1A6EE89A);
        hedgeStroke.setColor(0x5A78D99B);
        hedgeStroke.setStrokeWidth(Math.max(1f, dp(0.8f)));
        for (int bi = 0; bi < game.buildings.size(); bi++) {
            Game.Building b = game.buildings.get(bi);
            if (!b.alive) continue;
            if (!(b.type == Game.TOWN_HALL || Game.isHouseType(b.type))) continue;
            int[] aq = worldToHex(b.x, b.y);
            int K = (int) Math.ceil(zr / (Game.HEX_R * 1.5f)) + 2;
            for (int dq = -K; dq <= K; dq++) {
                for (int dr = Math.max(-K, -dq - K); dr <= Math.min(K, -dq + K); dr++) {
                    int q = aq[0] + dq, r = aq[1] + dr;
                    float hx = hexCenterX(q, r), hy = hexCenterY(r);
                    if (hx < 2f || hy < 2f || hx > worldW - 2f || hy > worldH - 2f) continue;
                    float dx = hx - b.x, dy = hy - b.y;
                    if (dx * dx + dy * dy > zr2) continue;
                    if (world.continentAt(hx, hy) < 0 || !world.isBuildable(hx, hy)) continue;
                    long key = (((long) (q + 2048)) << 24) ^ (r + 2048);
                    if (!seen.add(key)) continue;
                    float px = sx(hx), py = sy(hy);
                    float pr = Game.HEX_R * ppu;
                    if (px < -pr || px > viewW + pr || py < -pr || py > viewH + pr) continue;
                    buildHexPath(c, px, py, pr * 0.94f);
                    c.drawPath(hexPath, hedgePaint);
                    c.drawPath(hexPath, hedgeStroke);
                }
            }
        }
        // 轮盘中选中的六边形高亮
        if (radialOpen) {
            float hwxx = radialCellWX, hwyy = radialCellWY;
            float pr = Game.HEX_R * ppu * 0.94f;
            hedgePaint.setColor(0x3AFFD76A);
            hedgeStroke.setColor(0xFFE2C15A);
            hedgeStroke.setStrokeWidth(dp(1.8f));
            buildHexPath(c, sx(hwxx), sy(hwyy), pr);
            c.drawPath(hexPath, hedgePaint);
            c.drawPath(hexPath, hedgeStroke);
        }
    }

    private void drawShadow(Canvas c, float wxx, float wyy, float widthWorld) {
        float w = widthWorld * ppu;
        float px = sx(wxx), py = sy(wyy);
        dstRect.set(px - w * 0.5f, py - w * 0.14f, px + w * 0.5f, py + w * 0.12f);
        c.drawBitmap(shadowBmp, null, dstRect, pix);
    }

    private void drawSpriteH(Canvas c, String name, float wxx, float wyBottom, float hWorld, int facing, Paint paint) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float hPx = hWorld * ppu;
        float wPx = hPx * b.getWidth() / b.getHeight();
        drawBitmapAt(c, b, sx(wxx), sy(wyBottom), wPx, hPx, facing, paint);
    }

    private void drawBitmapAt(Canvas c, Bitmap b, float cx, float bottomY, float wPx, float hPx, int facing, Paint paint) {
        if (facing < 0) {
            c.save();
            c.translate(cx, bottomY);
            c.scale(-1f, 1f);
            dstRect.set(-wPx * 0.5f, -hPx, wPx * 0.5f, 0f);
            c.drawBitmap(b, null, dstRect, paint);
            c.restore();
        } else {
            dstRect.set(cx - wPx * 0.5f, bottomY - hPx, cx + wPx * 0.5f, bottomY);
            c.drawBitmap(b, null, dstRect, paint);
        }
    }

    private void drawIconCentered(Canvas c, String name, float cx, float cy, float hPx, int alpha) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float wPx = hPx * b.getWidth() / b.getHeight();
        iconPaint.setAlpha(alpha);
        dstRect.set(cx - wPx * 0.5f, cy - hPx * 0.5f, cx + wPx * 0.5f, cy + hPx * 0.5f);
        c.drawBitmap(b, null, dstRect, iconPaint);
        iconPaint.setAlpha(255);
    }

    private SortItem obtainItem(int kind, Object ref, int type, float y) {
        SortItem it;
        if (sortCount < sortList.size()) it = sortList.get(sortCount);
        else { it = new SortItem(); sortList.add(it); }
        it.kind = kind; it.ref = ref; it.type = type; it.y = y;
        sortCount++;
        return it;
    }

    private boolean inView(float wx, float wy, float margin) {
        float px = sx(wx), py = sy(wy);
        float m = margin * ppu;
        return px > -m && px < viewW + m && py > -m && py < viewH + m;
    }

    private void drawEntities(Canvas c) {
        sortCount = 0;
        for (int i = 0; i < game.portalCount; i++) {
            if (!inView(game.portalX[i], game.portalY[i], 100f)) continue;
            obtainItem(1, null, i, game.portalY[i]);
        }
        for (int i = 0; i < game.decor.size(); i++) {
            Game.Decor d = game.decor.get(i);
            if (!inView(d.x, d.y, 70f)) continue;
            obtainItem(0, d, d.type, d.y);
        }
        for (int i = 0; i < game.trees.size(); i++) {
            Game.Tree t = game.trees.get(i);
            if (!inView(t.x, t.y, 90f)) continue;
            obtainItem(6, t, t.big ? 1 : 0, t.y);
        }
        for (int i = 0; i < game.seeds.size(); i++) {
            Game.Seed sd = game.seeds.get(i);
            if (!inView(sd.x, sd.y, 20f)) continue;
            obtainItem(7, sd, 0, sd.y);
        }
        for (int i = 0; i < game.berries.size(); i++) {
            Game.Berry br = game.berries.get(i);
            if (!inView(br.x, br.y, 30f)) continue;
            obtainItem(8, br, 0, br.y);
        }
        for (int i = 0; i < game.buildings.size(); i++) {
            Game.Building b = game.buildings.get(i);
            if (!inView(b.x, b.y, 110f)) continue;
            obtainItem(2, b, b.type, b.y);
        }
        for (int i = 0; i < game.humans.size(); i++) {
            Game.Human h = game.humans.get(i);
            if (!inView(h.x, h.y, 40f)) continue;
            obtainItem(3, h, h.type, h.y);
        }
        for (int i = 0; i < game.zombies.size(); i++) {
            Game.Zombie z = game.zombies.get(i);
            if (!inView(z.x, z.y, 50f)) continue;
            obtainItem(4, z, z.type, z.y);
        }
        for (int i = 0; i < game.animals.size(); i++) {
            Game.Animal a = game.animals.get(i);
            if (!inView(a.x, a.y, 40f)) continue;
            obtainItem(5, a, a.type, a.y);
        }
        Collections.sort(sortList.subList(0, sortCount));
        for (int i = 0; i < sortCount; i++) {
            SortItem it = sortList.get(i);
            switch (it.kind) {
                case 0: drawDecor(c, (Game.Decor) it.ref); break;
                case 1: drawPortal(c, it.type); break;
                case 2: drawBuilding(c, (Game.Building) it.ref); break;
                case 3: drawHuman(c, (Game.Human) it.ref); break;
                case 4: drawZombie(c, (Game.Zombie) it.ref); break;
                case 5: drawAnimal(c, (Game.Animal) it.ref); break;
                case 6: drawTree(c, (Game.Tree) it.ref); break;
                case 7: drawSeed(c, (Game.Seed) it.ref); break;
                case 8: drawBerry(c, (Game.Berry) it.ref); break;
            }
        }
    }

    private void drawPortal(Canvas c, int idx) {
        float px = game.portalX[idx], py = game.portalY[idx];
        int lvl = game.nestLevel[idx];
        boolean any = false;
        for (int i = 0; i < game.nestParts.size(); i++) {
            Game.NestPart p = game.nestParts.get(i);
            if (p.portal != idx || !p.alive) continue;
            any = true;
            if (p.kind == Game.NEST_SPAWN) {
                drawShadow(c, p.x, p.y, 68f);
                drawSpriteH(c, "graveyard", p.x, p.y, 70f, 1, pix);
                if (p.hitFlash > 0f) drawSpriteH(c, "graveyard", p.x, p.y, 70f, 1, flashPix);
                if (p.hp < p.maxHp - 0.01f) drawHealthBar(c, p.x, p.y - 78f, 30f, p.hp / p.maxHp);
            } else {
                // 骨塔（守卫）与骨图腾（升级）分工不同
                drawShadow(c, p.x, p.y, 22f);
                drawSpriteH(c, "zombie_totem", p.x, p.y, p.kind == Game.NEST_GUARD ? 46f : 40f, 1, pix);
                if (p.hitFlash > 0f) drawSpriteH(c, "zombie_totem", p.x, p.y, 42f, 1, flashPix);
                if (p.hp < p.maxHp - 0.01f) drawHealthBar(c, p.x, p.y - 48f, 22f, p.hp / p.maxHp);
            }
        }
        if (!any) {
            drawShadow(c, px, py, 68f);
            drawSpriteH(c, "graveyard", px, py, 70f, 1, pix);
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.2f + idx);
        fillPaint.setColor(((int) (16 + pulse * 22) << 24) | 0x9CFF6A);
        c.drawCircle(sx(px), sy(py - 22f), 30f * ppu * (0.9f + pulse * 0.15f), fillPaint);
    }

    private void drawDecor(Canvas c, Game.Decor d) {
        String name = DECOR_SPRITES[d.type];
        float h = Game.D_SPRITE_H[d.type];
        drawShadow(c, d.x, d.y, d.type == Game.D_TREE_BIG ? 36f : (d.type == Game.D_TREE_SMALL ? 26f : 18f));
        drawSpriteH(c, name, d.x, d.y, h, 1, pix);
    }

    private void drawTree(Canvas c, Game.Tree t) {
        float frac = clamp(t.grow / Game.TREE_GROW_TIME, 0f, 1f);
        String name;
        float h;
        if (frac >= 1f) {
            name = t.big ? "tree_big" : "tree_small";
            h = t.big ? 64f : 44f;
        } else {
            name = "tree_small";
            h = 44f * (0.28f + 0.72f * frac);
        }
        float shake = t.shake > 0f ? (float) Math.sin(timeSec * 55f + t.x) * 1.6f : 0f;
        drawShadow(c, t.x, t.y, h * 0.45f);
        if (t.falling) {
            // 倒下过场动画：绕树根旋转倒下，然后消失
            float k = clamp(t.fallT / 0.55f, 0f, 1f);
            k = k * k;
            float dir = ((int) (t.x / 13f) & 1) == 0 ? 1f : -1f;
            c.save();
            c.rotate(dir * 82f * k, sx(t.x), sy(t.y));
            drawSpriteH(c, name, t.x + shake, t.y, h, 1, pix);
            c.restore();
            return;
        }
        drawSpriteH(c, name, t.x + shake, t.y, h, 1, pix);
        if (t.hurtFlash > 0f) {
            // 每砍一下，树发出白光
            drawSpriteH(c, name, t.x + shake, t.y, h, 1, whiteTreePix);
        }
    }

    private void drawSeed(Canvas c, Game.Seed sd) {
        float bob = (float) Math.sin(timeSec * 3f + sd.x * 0.1f) * 0.8f;
        int alpha = sd.life < 8f ? (int) (255 * clamp(sd.life / 8f, 0.15f, 1f)) : 255;
        drawIconCentered(c, "seed", sx(sd.x), sy(sd.y) - 4f * ppu + bob, 14f * ppu, alpha);
    }

    private void drawBerry(Canvas c, Game.Berry br) {
        int alpha = br.regen > 0f ? 120 : 255;
        drawShadow(c, br.x, br.y, 18f);
        Bitmap b = sprites.get("berry_bush");
        if (b == null) return;
        float hPx = 24f * ppu;
        float wPx = hPx * b.getWidth() / b.getHeight();
        iconPaint.setAlpha(alpha);
        dstRect.set(sx(br.x) - wPx * 0.5f, sy(br.y) - hPx, sx(br.x) + wPx * 0.5f, sy(br.y));
        c.drawBitmap(b, null, dstRect, iconPaint);
        iconPaint.setAlpha(255);
    }

    private void drawBuilding(Canvas c, Game.Building b) {
        String name = BUILDING_SPRITES[b.type];
        float h = Game.B_SPRITE_H[b.type];
        drawShadow(c, b.x, b.y, Math.min(Game.B_SPRITE_W[b.type], h) * 0.8f);
        float offset = 0f;
        if (b.type == Game.BRAZIER) {
            float glow = 0.5f + 0.5f * (float) Math.sin(timeSec * 7f + b.x);
            fillPaint.setColor(((int) (16 + glow * 22) << 24) | 0xFF8A3C);
            c.drawCircle(sx(b.x), sy(b.y - 24f), 24f * ppu, fillPaint);
        }
        if (b.attackAnim > 0f && (b.type == Game.TOWER || b.type == Game.BRAZIER)) {
            offset = (float) Math.sin(b.attackAnim * 55f) * 1.1f;
        }
        drawSpriteH(c, name, b.x, b.y + offset, h, 1, pix);
        if (b.hitFlash > 0f) drawSpriteH(c, name, b.x, b.y, h, 1, flashPix);
        if (b.hp < b.maxHp - 0.01f) {
            drawHealthBar(c, b.x, b.y - h - 8f, Math.max(26f, Game.B_SPRITE_W[b.type] * 0.55f), b.hp / b.maxHp);
        }
    }

    private void drawHuman(Canvas c, Game.Human h) {
        float hWorld = Game.H_SPRITE_H[h.type];
        int frame = ((int) (h.animT * 6.5f + h.x * 0.07f)) & 1;
        String name = humanSpriteName(h, frame);
        float lunge = h.attackAnim > 0f ? h.facing * h.attackAnim * 24f : 0f;
        drawShadow(c, h.x, h.y, 20f);
        drawSpriteH(c, name, h.x + lunge, h.y, hWorld, (int) (h.facing < 0 ? -1 : 1), pix);
        if (h.hitFlash > 0f) drawSpriteH(c, name, h.x + lunge, h.y, hWorld, (int) (h.facing < 0 ? -1 : 1), flashPix);
        if (h.hp < h.maxHp - 0.01f) drawHealthBar(c, h.x, h.y - hWorld - 4f, 20f, h.hp / h.maxHp);
    }

    /** 人类贴图名：士兵造型完全跟科技树装备等级走（旧石器尖锐石块→木矛→石矛→青铜→铁器） */
    private String humanSpriteName(Game.Human h, int frame) {
        if (h.type == Game.H_HUNTER) return frame == 0 ? "hunter_0_a" : "hunter_0_b";
        int hv = ((h.variant % 4) + 4) % 4;
        if (h.type == Game.H_SOLDIER) {
            int tier = game.soldierGearTier();
            String base;
            if (tier <= 0) base = "soldier_e0_stone";
            else if (tier == 1) base = "soldier_e0";
            else if (tier == 2) base = "soldier_e1";
            else if (tier == 3) base = "soldier_e2";
            else base = "soldier_e3";
            return base + "_v" + hv + (frame == 0 ? "_a" : "_b");
        }
        if (h.type == Game.H_SCHOLAR) {
            int er = Math.max(0, Math.min(3, game.era));
            return "scholar_e" + er + (frame == 0 ? "_a" : "_b");
        }
        return "villager_" + hv + (frame == 0 ? "_a" : "_b");
    }

    private String zombieSpriteName(Game.Zombie z, int frame) {
        int zv = ((z.variant % 3) + 3) % 3;
        if (z.type == Game.Z_WALKER) return "zombie_walker_v" + zv + (frame == 0 ? "_a" : "_b");
        if (z.type == Game.Z_RUNNER) return "zombie_runner_v" + zv + (frame == 0 ? "_a" : "_b");
        if (z.type == Game.Z_BRUTE) return "zombie_brute_v" + zv;
        return "zombie_spitter_v" + zv;
    }

    private void drawZombie(Canvas c, Game.Zombie z) {
        float hWorld = Game.Z_SPRITE_H[z.type];
        boolean moving = z.vx * z.vx + z.vy * z.vy > 0.01f;
        int zframe = !moving ? 0 : (z.type == Game.Z_RUNNER)
                ? ((int) (timeSec * 11f + z.animPhase) & 1)
                : ((int) (timeSec * 7f + z.animPhase) & 1);
        String name = zombieSpriteName(z, zframe);
        float bob = moving ? (float) Math.sin(timeSec * 9f + z.animPhase) * 1.2f : 0f;
        float lunge = z.attackAnim > 0f ? z.facing * z.attackAnim * 26f : 0f;
        drawShadow(c, z.x, z.y, z.type == Game.Z_BRUTE ? 34f : 22f);
        drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), pix);
        if (z.hitFlash > 0f) drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), flashPix);
        if (z.hp < z.maxHp - 0.01f) drawHealthBar(c, z.x, z.y - hWorld - 4f, 20f, z.hp / z.maxHp);
        if (z.level >= 4) {
            textPaint.setTypeface(boldFace);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(7.6f));
            textPaint.setColor(z.level >= 4 ? 0xFFFFA86A : 0xFFE6C15A);
            textPaint.setShadowLayer(dp(1f), 0f, dp(1f), 0xCC000000);
            float topY = z.y - hWorld - (z.hp < z.maxHp - 0.01f ? 18f : 6f);
            c.drawText("Lv" + z.level, sx(z.x), sy(topY), textPaint);
            textPaint.clearShadowLayer();
        }
    }

    private void drawAnimal(Canvas c, Game.Animal a) {
        float hWorld = Game.A_SPRITE_H[a.type];
        String name = Game.A_SPRITES[a.type];
        boolean moving = a.vx * a.vx + a.vy * a.vy > 0.01f;
        float bob = moving ? (float) Math.sin(timeSec * 8f + a.animT) * 0.8f : 0f;
        drawShadow(c, a.x, a.y, a.radius * 1.5f);
        drawSpriteH(c, name, a.x, a.y + bob, hWorld, (int) (a.facing < 0 ? -1 : 1), pix);
        if (a.hitFlash > 0f) drawSpriteH(c, name, a.x, a.y + bob, hWorld, (int) (a.facing < 0 ? -1 : 1), flashPix);
        if (a.hp < a.maxHp - 0.01f) drawHealthBar(c, a.x, a.y - hWorld - 4f, 18f, a.hp / a.maxHp);
    }

    private void drawShips(Canvas c) {
        for (int i = 0; i < game.ships.size(); i++) {
            Game.Ship s = game.ships.get(i);
            if (!inView(s.x, s.y, 100f)) continue;
            drawShadow(c, s.x, s.y, 42f);
            int facing = (float) Math.cos(s.angle) < 0 ? -1 : 1;
            float bob = (float) Math.sin(timeSec * 2.5f + i) * 1.5f;
            drawSpriteH(c, "ship", s.x, s.y + bob, 64f, facing, pix);
        }
    }

    private void drawHealthBar(Canvas c, float wxx, float wyTop, float widthWorld, float frac) {
        float w = Math.max(dp(16f), widthWorld * ppu);
        float h = Math.max(dp(3f), 3f * ppu * 0.55f);
        float x = sx(wxx) - w * 0.5f;
        float y = sy(wyTop);
        fillPaint.setColor(0xAA000000);
        c.drawRect(x - 1, y - 1, x + w + 1, y + h + 1, fillPaint);
        fillPaint.setColor(frac > 0.5f ? 0xFF62D86B : (frac > 0.25f ? 0xFFE8C24A : 0xFFE45A4F));
        c.drawRect(x, y, x + w * clamp(frac, 0f, 1f), y + h, fillPaint);
    }

    private void drawDecals(Canvas c) {
        for (int i = 0; i < game.decals.size(); i++) {
            Game.Decal d = game.decals.get(i);
            if (!inView(d.x, d.y, 80f)) continue;
            float px = sx(d.x), py = sy(d.y);
            int alpha = 255;
            if (d.life >= 0f && d.life < 2f) alpha = (int) (255 * clamp(d.life / 2f, 0f, 1f));
            if (alpha <= 0) continue;
            if (d.kind == Game.DECAL_BLOOD_RED || d.kind == Game.DECAL_BLOOD_GREEN) {
                String name = d.kind == Game.DECAL_BLOOD_RED ? "blood_red" : "blood_green";
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                c.save();
                c.rotate((float) Math.toDegrees(d.rotation), px, py);
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wPx = 26f * ppu;
                dstRect.set(px - wPx * 0.5f, py - wPx * 0.35f, px + wPx * 0.5f, py + wPx * 0.35f);
                c.drawBitmap(b, null, dstRect, p);
                c.restore();
            } else if (d.kind == Game.DECAL_CORPSE_HUMAN || d.kind == Game.DECAL_CORPSE_ZOMBIE) {
                String name = d.kind == Game.DECAL_CORPSE_HUMAN ? "corpse_human" : "corpse_zombie";
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                c.save();
                c.rotate((float) Math.toDegrees(d.rotation), px, py);
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wPx = 26f * ppu;
                dstRect.set(px - wPx * 0.5f, py - wPx * 0.3f, px + wPx * 0.5f, py + wPx * 0.3f);
                c.drawBitmap(b, null, dstRect, p);
                c.restore();
            } else if (d.kind == Game.DECAL_RUIN) {
                String name = RUIN_SPRITES[d.ruinType];
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wWorld = Game.B_SPRITE_W[d.ruinType] * 1.05f;
                float hPx = wWorld * ppu * b.getHeight() / b.getWidth();
                dstRect.set(px - wWorld * ppu * 0.5f, py - hPx, px + wWorld * ppu * 0.5f, py);
                c.drawBitmap(b, null, dstRect, p);
            }
        }
    }

    private void drawProjectiles(Canvas c) {
        for (int i = 0; i < game.projectiles.size(); i++) {
            Game.Projectile p = game.projectiles.get(i);
            float px = sx(p.x), py = sy(p.y);
            if (p.kind == Game.PROJ_ARROW) {
                Bitmap b = sprites.get("arrow");
                if (b == null) continue;
                float wPx = 22f * ppu;
                float hPx = wPx * b.getHeight() / b.getWidth();
                c.save();
                c.translate(px, py);
                c.rotate((float) Math.toDegrees(p.angle));
                dstRect.set(-wPx * 0.5f, -hPx * 0.5f, wPx * 0.5f, hPx * 0.5f);
                c.drawBitmap(b, null, dstRect, pix);
                c.restore();
            } else {
                String name = (((int) (timeSec * 9f)) & 1) == 0 ? "acid_a" : "acid_b";
                drawIconCentered(c, name, px, py, 18f * ppu, 255);
            }
        }
    }

    private void drawParticles(Canvas c) {
        for (int i = 0; i < game.particles.size(); i++) {
            Game.Particle p = game.particles.get(i);
            if (!inView(p.x, p.y, 30f)) continue;
            float alpha = clamp(p.life / p.maxLife, 0f, 1f);
            float px = sx(p.x), py = sy(p.y);
            if (p.kind == Game.PART_DUST) {
                drawIconCentered(c, "smoke", px, py, 16f * p.size * ppu, (int) (alpha * 190));
            } else if (p.kind == Game.PART_SPARK) {
                drawIconCentered(c, "spark", px, py, 14f * ppu, (int) (alpha * 255));
            } else {
                int col = p.kind == Game.PART_ICHOR ? 0xFF9ACB4A : 0xFFFFB24A;
                fillPaint.setColor((((int) (alpha * 255)) << 24) | (col & 0xFFFFFF));
                float sz = Math.max(2f, 3.2f * ppu);
                c.drawRect(px - sz * 0.5f, py - sz * 0.5f, px + sz * 0.5f, py + sz * 0.5f, fillPaint);
            }
        }
    }

    private void drawFloatTexts(Canvas c) {
        for (int i = 0; i < game.texts.size(); i++) {
            Game.FloatText t = game.texts.get(i);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(boldFace);
            textPaint.setTextSize(dp(11.5f));
            textPaint.setShadowLayer(dp(1.5f), 0, dp(1f), 0xCC000000);
            int alpha = (int) (255 * clamp(t.life / 0.3f, 0f, 1f));
            int col = t.style == 0 ? C_WOOD : (t.style == 2 ? 0xFFB8E986 : C_BAD);
            textPaint.setColor((alpha << 24) | (col & 0xFFFFFF));
            c.drawText(t.text, sx(t.x), sy(t.y), textPaint);
            textPaint.clearShadowLayer();
        }
    }

    // ================== 极简 HUD ==================
    private void drawHud(Canvas c) {
        float mL = safeL(), mT = safeT(), mR = safeR(), mB = safeB();
        textPaint.setTypeface(boldFace);
        textPaint.clearShadowLayer();

        // 左上：木材 / 食物（资源上移，不放底部）+ 时代人口小字
        float rx = mL;
        rx += drawChip(c, rx, mT, "wood", String.valueOf((int) game.materials), C_WOOD) + dp(4);
        rx += drawChip(c, rx, mT, "food", String.valueOf((int) game.food), C_FOOD) + dp(4);
        if (!game.awaitingMain) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(9f));
            textPaint.setColor(0xC0B7C5D3);
            c.drawText(Game.ERA_NAMES[game.era] + "·" + Game.ERA_TOOLS[game.era]
                    + "  ·  人口 " + game.population() + "  ·  房屋 " + game.houseCount(),
                    mL + dp(2), mT + dp(38), textPaint);
            textPaint.setTextSize(dp(8.6f));
            c.drawText(game.clockText() + " · " + game.weatherName(),
                    mL + dp(2), mT + dp(49), textPaint);
            textPaint.setColor(0xB8B9D2E8);
            c.drawText(game.nextTechText() + "  ▸科技树",
                    mL + dp(2), mT + dp(60), textPaint);
            if (game.crisisKind != Game.CRISIS_NONE) {
                textPaint.setColor(0xFFFF8A7E);
                c.drawText("危机：" + Game.CRISIS_NAMES[game.crisisKind] + " "
                                + (int) Math.ceil(Math.max(0f, game.crisisTime)) + "s · " + game.crisisDesc(),
                        mL + dp(2), mT + dp(71), textPaint);
            }
            if (game.raidWarningActive()) {
                textPaint.setColor(0xFFFF9A5A);
                c.drawText("尸潮夜袭倒计时 " + game.raidSecondsLeft() + "s · 士兵回防箭塔",
                        mL + dp(2), mT + dp(82), textPaint);
            }
            techInfoRect.set(mL - dp(4), mT + dp(50), mL + dp(300), mT + dp(66));
        } else {
            techInfoRect.setEmpty();
        }

        // 右上：设置按钮
        float sbW = dp(46), sbH = dp(24);
        settingsBtnRect.set(mR - sbW, mT, mR, mT + sbH);
        fillPaint.setColor(0x80101820);
        c.drawRoundRect(settingsBtnRect, dp(12), dp(12), fillPaint);
        strokePaint.setColor(0x554E6A80);
        strokePaint.setStrokeWidth(dp(1f));
        c.drawRoundRect(settingsBtnRect, dp(12), dp(12), strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(10f));
        textPaint.setColor(C_TEXT);
        c.drawText("设置", settingsBtnRect.centerX(), settingsBtnRect.centerY() + dp(3.6f), textPaint);

        // 顶部中间：只保留事件提示（没有任何波次倒计时/波次提示）
        if (game.messageTime > 0f && game.message != null && game.message.length() > 0) {
            int alpha = 255;
            if (game.messageTime < 0.4f) alpha = (int) (255 * clamp(game.messageTime / 0.4f, 0f, 1f));
            drawPill(c, game.message, dp(14), mT - dp(1), Math.min(viewW * 0.52f, dp(360)), dp(10.5f),
                    0xCC0E1820, 0x00FFFFFF, C_TEXT, alpha, true);
        }
        if (game.awaitingMain) {
            String hint = "点草地放置主建筑（免费）";
            textPaint.setTextSize(dp(11f));
            float tw = textPaint.measureText(hint);
            float pw = tw + dp(26), ph = dp(26);
            float px = viewW * 0.5f - pw * 0.5f, py = mB - ph - dp(4);
            fillPaint.setColor(0xAA0E1820);
            c.drawRoundRect(new RectF(px, py, px + pw, py + ph), dp(13), dp(13), fillPaint);
            textPaint.setColor(C_GOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(hint, viewW * 0.5f, py + ph * 0.5f + dp(3.8f), textPaint);
            // 小地图/缩放按钮仍可点
            drawMinimapAndZoom(c, mT + dp(30), mR);
            rebuildVisible = false;
            modeRect.setEmpty();
            observeRect.setEmpty();
            observePanelRect.setEmpty();
            techInfoRect.setEmpty();
            expeditionVisible = false;
            return;
        }

        // 重建按钮（轻量胶囊）
        rebuildVisible = false;
        for (Game.Colony col : game.colonies) {
            if (col.founded && (col.townHall == null || !col.townHall.alive)) { rebuildVisible = true; break; }
        }
        if (rebuildVisible) {
            float rw = dp(138), rh = dp(26);
            rebuildRect.set(viewW * 0.5f - rw * 0.5f, mT + dp(28), viewW * 0.5f + rw * 0.5f, mT + dp(28) + rh);
            boolean can = game.materials >= Game.TOWN_HALL_REBUILD_COST;
            fillPaint.setColor(0xCC0E1820);
            c.drawRoundRect(rebuildRect, rh * 0.5f, rh * 0.5f, fillPaint);
            textPaint.setTextSize(dp(10f));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(can ? C_GOLD : C_MUTED);
            c.drawText("重建市政厅 " + (int) Game.TOWN_HALL_REBUILD_COST + " 木材", rebuildRect.centerX(),
                    rebuildRect.centerY() + dp(3.6f), textPaint);
        }

        // 右上：小地图与缩放按钮
        drawMinimapAndZoom(c, mT + dp(30), mR);

        // 右下：建造模式按钮（现在所有建筑都只能从建造模式的六边形轮盘里选）
        float bw2 = dp(52), bh3 = dp(44);
        modeRect.set(mR - bw2, mB - bh3, mR, mB);
        observeRect.set(modeRect.left - dp(4) - bw2, mB - bh3, modeRect.left - dp(4), mB);
        fillPaint.setColor(creativeMode ? 0xB02F4A3A : 0x8C0E1820);
        c.drawRoundRect(modeRect, dp(10), dp(10), fillPaint);
        strokePaint.setColor(creativeMode ? 0xFFE2C15A : 0x554E6A80);
        strokePaint.setStrokeWidth(dp(creativeMode ? 1.6f : 1f));
        c.drawRoundRect(modeRect, dp(10), dp(10), strokePaint);
        if (creativeMode) {
            // 高亮描边已画
        }
        drawIconCentered(c, "hammer", modeRect.centerX(), modeRect.top + dp(16), dp(20), 255);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(creativeMode ? C_GOLD : C_TEXT);
        c.drawText(creativeMode ? "退出" : "建造", modeRect.centerX(), modeRect.bottom - dp(5), textPaint);

        // 观察者模式按钮（在建造旁边，单词简化成“观察”）
        fillPaint.setColor(observeMode ? 0xB0283D4E : 0x8C0E1820);
        c.drawRoundRect(observeRect, dp(10), dp(10), fillPaint);
        strokePaint.setColor(observeMode ? 0xFFE2C15A : 0x554E6A80);
        strokePaint.setStrokeWidth(dp(observeMode ? 1.6f : 1f));
        c.drawRoundRect(observeRect, dp(10), dp(10), strokePaint);
        if (observeMode) {
            // 高亮描边已画
        }
        drawEyeIcon(c, observeRect.centerX(), observeRect.top + dp(16), dp(16),
                observeMode ? C_GOLD : C_TEXT);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(observeMode ? C_GOLD : C_TEXT);
        c.drawText("观察", observeRect.centerX(), observeRect.bottom - dp(5), textPaint);

        // 远征按钮（有码头时）
        boolean hasDock = false;
        for (Game.Building b : game.buildings) if (b.alive && b.type == Game.DOCK) { hasDock = true; break; }
        expeditionVisible = hasDock && game.uncolonizedContinents() > 0;
        if (expeditionVisible) {
            expeditionRect.set(mR - bw2, modeRect.top - dp(4) - dp(36), mR, modeRect.top - dp(4));
            boolean ok = game.expeditionError() == null;
            fillPaint.setColor(0x8C0E1820);
            c.drawRoundRect(expeditionRect, dp(9), dp(9), fillPaint);
            drawIconCentered(c, "ship", expeditionRect.centerX(), expeditionRect.top + dp(13), dp(17), ok ? 255 : 120);
            textPaint.setTextSize(dp(7.5f));
            textPaint.setColor(ok ? C_GOLD : C_MUTED);
            c.drawText("远征", expeditionRect.centerX(), expeditionRect.bottom - dp(4), textPaint);
        }

        // 模式提示（轻量，仅进入建造/观察模式时显示）
        if (creativeMode) {
            String hint2 = "长按六边形弹出轮盘 · 滑动选择 · 松手建造";
            textPaint.setTextSize(dp(9f));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(0xB0C7D3DE);
            c.drawText(hint2, viewW * 0.5f, mB - dp(5), textPaint);
        } else if (observeMode && observeHintTime > 0f
                && obsBuilding == null && obsHuman == null && obsZombie == null) {
            // 教程只在首次进入观察模式时短暂出现
            int alpha = (int) (255 * clamp(observeHintTime / 0.6f, 0f, 1f));
            drawPill(c, "观察者模式：点击建筑/人类/僵尸看详情 · 点空白取消",
                    dp(14), mB - dp(30), viewW - dp(28), dp(9.5f),
                    0xCC0E1820, 0x66FFD76A, C_TEXT, alpha, true);
        }
    }

    private void drawMinimapAndZoom(Canvas c, float top, float right) {
        float mmW = dp(92), mmH = dp(65);
        minimapRect.set(right - mmW, top, right, top + mmH);
        fillPaint.setColor(0x800B131A);
        c.drawRect(minimapRect, fillPaint);
        strokePaint.setColor(0x66506A80);
        strokePaint.setStrokeWidth(dp(1f));
        c.drawRect(minimapRect, strokePaint);
        RectF inner = new RectF(minimapRect.left + dp(2), minimapRect.top + dp(2),
                minimapRect.right - dp(2), minimapRect.bottom - dp(2));
        if (minimapBmp != null) { dstRect.set(inner); c.drawBitmap(minimapBmp, null, dstRect, pix); }
        float iw = inner.width(), ih = inner.height();
        for (Game.Colony col : game.colonies) {
            if (!col.founded) continue;
            fillPaint.setColor(0xFFFFD76A);
            float px = inner.left + col.x / worldW * iw, py = inner.top + col.y / worldH * ih;
            c.drawRect(px - dp(1.8f), py - dp(1.8f), px + dp(1.8f), py + dp(1.8f), fillPaint);
        }
        for (int i = 0; i < game.portalCount; i++) {
            if (!game.continentActive[game.portalContinent[i]]) continue;
            fillPaint.setColor(0xFFC07BFF);
            float px = inner.left + game.portalX[i] / worldW * iw, py = inner.top + game.portalY[i] / worldH * ih;
            c.drawRect(px - dp(1.3f), py - dp(1.3f), px + dp(1.3f), py + dp(1.3f), fillPaint);
        }
        for (Game.Ship s : game.ships) {
            fillPaint.setColor(0xFFFFFFFF);
            float px = inner.left + s.x / worldW * iw, py = inner.top + s.y / worldH * ih;
            c.drawRect(px - dp(1.5f), py - dp(1.5f), px + dp(1.5f), py + dp(1.5f), fillPaint);
        }
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        float vx0 = inner.left + clamp((camX - halfW) / worldW, 0f, 1f) * iw;
        float vy0 = inner.top + clamp((camY - halfH) / worldH, 0f, 1f) * ih;
        float vx1 = inner.left + clamp((camX + halfW) / worldW, 0f, 1f) * iw;
        float vy1 = inner.top + clamp((camY + halfH) / worldH, 0f, 1f) * ih;
        strokePaint.setColor(0xCCFFFFFF);
        strokePaint.setStrokeWidth(dp(1.1f));
        c.drawRect(vx0, vy0, vx1, vy1, strokePaint);

        float bs = dp(23), bh2 = dp(20), gap = dp(3);
        float bx = right - (bs * 4 + gap * 3), by2 = minimapRect.bottom + dp(4);
        fullMapRect.set(bx, by2, bx + bs, by2 + bh2);
        zoomOutRect.set(bx + bs + gap, by2, bx + bs * 2 + gap, by2 + bh2);
        zoomInRect.set(bx + (bs + gap) * 2, by2, bx + (bs + gap) * 2 + bs, by2 + bh2);
        homeRect.set(bx + (bs + gap) * 3, by2, bx + (bs + gap) * 3 + bs, by2 + bh2);
        drawMiniBtn(c, fullMapRect, "全");
        drawMiniBtn(c, zoomOutRect, "−");
        drawMiniBtn(c, zoomInRect, "+");
        drawMiniBtn(c, homeRect, "城");
    }

    private float drawChip(Canvas c, float x, float y, String icon, String text, int color) {
        textPaint.setTypeface(boldFace);
        textPaint.setTextSize(dp(12f));
        textPaint.setTextAlign(Paint.Align.LEFT);
        float tw = textPaint.measureText(text);
        float w = dp(10) + dp(16) + dp(4) + tw + dp(10);
        fillPaint.setColor(0x8C0B131A);
        c.drawRoundRect(new RectF(x, y, x + w, y + dp(24)), dp(12), dp(12), fillPaint);
        strokePaint.setColor(0x554E6A80);
        strokePaint.setStrokeWidth(dp(0.9f));
        c.drawRoundRect(new RectF(x, y, x + w, y + dp(24)), dp(12), dp(12), strokePaint);
        drawIconCentered(c, icon, x + dp(10) + dp(8), y + dp(12), dp(16), 255);
        textPaint.setColor(color);
        c.drawText(text, x + dp(10) + dp(16) + dp(4), y + dp(16.5f), textPaint);
        return w;
    }

    private void drawMiniBtn(Canvas c, RectF r, String label) {
        fillPaint.setColor(0x8C0E1820);
        c.drawRoundRect(r, dp(6), dp(6), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(label.length() > 1 ? 8f : 12f));
        textPaint.setColor(C_TEXT);
        c.drawText(label, r.centerX(), r.centerY() + dp(label.length() > 1 ? 3f : 4.2f), textPaint);
    }

    private float drawPill(Canvas c, String text, float x, float top, float maxWidth, float textSize,
                           int bgColor, int borderColor, int textColor, int alpha, boolean centered) {
        textPaint.setTypeface(boldFace);
        textPaint.setTextSize(textSize);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(textColor);
        int maxW = (int) Math.max(10, maxWidth - dp(18));
        ArrayList<String> lines = wrapText(text, maxW);
        float lineH = textSize * 1.38f;
        float padX = dp(10), padY = dp(5);
        float maxLineW = 0;
        for (int i = 0; i < lines.size(); i++) maxLineW = Math.max(maxLineW, textPaint.measureText(lines.get(i)));
        float w = Math.min(maxWidth, maxLineW + padX * 2);
        float h = lines.size() * lineH + padY * 2;
        float left = centered ? x + (maxWidth - w) * 0.5f : x;
        fillPaint.setColor((alpha << 24) | (bgColor & 0xFFFFFF));
        c.drawRoundRect(new RectF(left, top, left + w, top + h), dp(9), dp(9), fillPaint);
        if ((borderColor >>> 24) != 0) {
            strokePaint.setColor((alpha << 24) | (borderColor & 0xFFFFFF));
            strokePaint.setStrokeWidth(dp(1f));
            c.drawRoundRect(new RectF(left, top, left + w, top + h), dp(9), dp(9), strokePaint);
        }
        textPaint.setColor((alpha << 24) | (textColor & 0xFFFFFF));
        for (int i = 0; i < lines.size(); i++) {
            float tw = textPaint.measureText(lines.get(i));
            c.drawText(lines.get(i), left + (w - tw) * 0.5f, top + padY + textSize * 0.95f + i * lineH, textPaint);
        }
        return h;
    }

    private ArrayList<String> wrapText(String text, int maxW) {
        ArrayList<String> lines = new ArrayList<String>();
        if (text == null) return lines;
        textPaint.setTypeface(boldFace);
        String[] paras = text.split("\n");
        for (int pi = 0; pi < paras.length; pi++) {
            String para = paras[pi];
            if (para.length() == 0) { lines.add(""); continue; }
            int start = 0;
            while (start < para.length()) {
                int count = textPaint.breakText(para, start, para.length(), true, maxW, null);
                if (count <= 0) count = 1;
                lines.add(para.substring(start, start + count));
                start += count;
            }
        }
        return lines;
    }

    // ================== 科技树面板 ==================
    private void drawTechTree(Canvas c) {
        fillPaint.setColor(0x99000000);
        c.drawRect(0f, 0f, viewW, viewH, fillPaint);
        float pw = Math.min(dp(430f), viewW - dp(36f));
        float ph = Math.min(dp(316f), viewH - dp(28f));
        float x0 = (viewW - pw) * 0.5f, y0 = (viewH - ph) * 0.5f;
        techPanelRect.set(x0, y0, x0 + pw, y0 + ph);
        fillPaint.setColor(0xF2101A22);
        c.drawRoundRect(techPanelRect, dp(12), dp(12), fillPaint);
        strokePaint.setColor(0x88FFD76A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRoundRect(techPanelRect, dp(12), dp(12), strokePaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(C_GOLD);
        textPaint.setTextSize(dp(12f));
        c.drawText("文明科技树", x0 + dp(14), y0 + dp(21), textPaint);
        techCloseRect.set(x0 + pw - dp(54), y0 + dp(6), x0 + pw - dp(8), y0 + dp(26));
        drawFlatBtn(c, techCloseRect, "关闭", 0x8C1B2B3A, C_TEXT);

        float y = y0 + dp(40f);
        int lastEra = -1;
        int next = game.nextTechId();
        for (int id = 0; id < Game.TECH_COUNT; id++) {
            int te = Game.TECH_ERA[id];
            if (te != lastEra) {
                lastEra = te;
                textPaint.setTextSize(dp(8.5f));
                textPaint.setColor(0xFF9FB6CC);
                c.drawText("— " + Game.ERA_NAMES[te] + " —", x0 + dp(14), y, textPaint);
                y += dp(13f);
            }
            boolean unlocked = game.hasTech(id);
            textPaint.setTextSize(dp(9.4f));
            textPaint.setColor(unlocked ? 0xFFDDE7F0 : (id == next ? 0xFFFFD76A : 0xFF8394A6));
            String mark = unlocked ? "✓ " : (id == next ? "▸ " : "· ");
            c.drawText(mark + Game.TECH_NAMES[id], x0 + dp(15), y, textPaint);
            String status;
            if (unlocked) status = "已领悟";
            else if (id == next) {
                if (game.era < te) status = "需进入" + Game.ERA_NAMES[te];
                else if (Game.TECH_AUTO_TIME[id] > 0f)
                    status = (int) Math.min(100f, game.techProgress[id] / Game.TECH_AUTO_TIME[id] * 100f) + "%";
                else status = (int) Math.min(game.researchPoints, Game.TECH_RESEARCH_COST[id])
                        + "/" + (int) Game.TECH_RESEARCH_COST[id] + " 研究点";
            } else status = Game.TECH_AUTO_TIME[id] > 0f ? "随时间领悟" : "需研究点";
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setTextSize(dp(8.3f));
            c.drawText(status, x0 + pw - dp(14), y, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            y += dp(17.5f);
        }
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(0xFF9FB6CC);
        c.drawText("早期靠时间领悟；青铜/铁器需" + game.academyName() + "里的" + game.researcherName()
                + "积累研究点（每名 +" + String.format("%.2f", Game.SCHOLAR_RESEARCH_PER_SEC * game.researchRateMul())
                + "/秒）", x0 + dp(14), y0 + ph - dp(10), textPaint);
    }

    // ================== 设置 / 关于 ==================
    private void drawSettings(Canvas c) {
        fillPaint.setColor(0x88000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        float pw = Math.min(viewW - dp(80), dp(270));
        float ph = aboutOpen ? dp(250) : (announceOpen ? dp(252) : dp(204));
        ph = Math.min(ph, viewH - dp(20));
        float x0 = (viewW - pw) * 0.5f, y0 = (viewH - ph) * 0.5f;
        fillPaint.setColor(0xEE101A22);
        c.drawRoundRect(new RectF(x0, y0, x0 + pw, y0 + ph), dp(14), dp(14), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(14f));
        textPaint.setColor(C_TEXT);
        if (aboutOpen) {
            c.drawText("关于我们", x0 + pw * 0.5f, y0 + dp(24), textPaint);
            String info = "僵尸与帝国 v" + versionName + "\n"
                    + "像素风大世界生存经营 · 自动存档\n"
                    + "单块大陆 · 河流 · 动物畜牧 · 科技树\n"
                    + "昼夜天气 · 时代危机 · 观察者模式\n"
                    + "每 24 分钟一个昼夜 · 旧石器→铁器\n"
                    + "士兵守兵营/市政厅，不设集结点\n"
                    + "危机不会永久失败，建筑可重建\n"
                    + "全部像素素材手绘\n"
                    + "github.com/zqy520150/-";
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(9.5f));
            textPaint.setColor(0xFFCFD8E3);
            String[] lines = info.split("\n");
            float ly = y0 + dp(48);
            for (int i = 0; i < lines.length; i++) {
                c.drawText(lines[i], x0 + pw * 0.5f, ly, textPaint);
                ly += dp(17f);
            }
            float bw = pw - dp(36), bh = dp(30);
            aboutCloseRect.set(x0 + dp(18), y0 + ph - dp(40), x0 + dp(18) + bw, y0 + ph - dp(40) + bh);
            drawFlatBtn(c, aboutCloseRect, "关闭", 0x8C1B2B3A, C_TEXT);
        } else if (announceOpen) {
            c.drawText("公告", x0 + pw * 0.5f, y0 + dp(24), textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(9.2f));
            textPaint.setColor(0xFFCFD8E3);
            ArrayList<String> lines = wrapText(ANNOUNCEMENT, (int) (pw - dp(30)));
            float ly = y0 + dp(42);
            float lineH = dp(13.2f);
            int maxLines = Math.max(1, (int) ((ph - dp(42) - dp(46)) / lineH));
            for (int i = 0; i < lines.size() && i < maxLines; i++) {
                c.drawText(lines.get(i), x0 + dp(15), ly, textPaint);
                ly += lineH;
            }
            float bw = pw - dp(36), bh = dp(30);
            announceCloseRect.set(x0 + dp(18), y0 + ph - dp(40), x0 + dp(18) + bw, y0 + ph - dp(40) + bh);
            drawFlatBtn(c, announceCloseRect, "关闭", 0x8C1B2B3A, C_TEXT);
        } else {
            c.drawText("设置", x0 + pw * 0.5f, y0 + dp(24), textPaint);
            float bw = pw - dp(36), bh = dp(30), gap = dp(8);
            float bx = x0 + dp(18);
            float by = y0 + dp(44);
            setCheckRect.set(bx, by, bx + bw, by + bh);
            setAnnounceRect.set(bx, by + (bh + gap), bx + bw, by + (bh + gap) + bh);
            setAboutRect.set(bx, by + (bh + gap) * 2, bx + bw, by + (bh + gap) * 2 + bh);
            setCloseRect.set(bx, by + (bh + gap) * 3, bx + bw, by + (bh + gap) * 3 + bh);
            drawFlatBtn(c, setCheckRect, "检查更新", 0xB02F4A3A, C_TEXT);
            drawFlatBtn(c, setAnnounceRect, "公告", 0x8C1B2B3A, C_TEXT);
            drawFlatBtn(c, setAboutRect, "关于我们", 0x8C1B2B3A, C_TEXT);
            drawFlatBtn(c, setCloseRect, "关闭", 0x8C1B2B3A, C_MUTED);
        }
    }

    private void drawFlatBtn(Canvas c, RectF r, String label, int bg, int color) {
        fillPaint.setColor(bg);
        c.drawRoundRect(r, dp(8), dp(8), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(color);
        c.drawText(label, r.centerX(), r.centerY() + dp(4f), textPaint);
    }

    private boolean settingsTouch(float x, float y) {
        if (aboutOpen) {
            if (aboutCloseRect.contains(x, y)) aboutOpen = false;
            return true;
        }
        if (announceOpen) {
            if (announceCloseRect.contains(x, y)) announceOpen = false;
            return true;
        }
        if (setCheckRect.contains(x, y)) {
            settingsOpen = false;
            if (host != null) host.checkUpdate(true);
            return true;
        }
        if (setAnnounceRect.contains(x, y)) { announceOpen = true; return true; }
        if (setAboutRect.contains(x, y)) { aboutOpen = true; return true; }
        if (setCloseRect.contains(x, y)) { settingsOpen = false; return true; }
        // 点面板外关闭
        settingsOpen = false;
        return true;
    }

    // ================== 轮盘 ==================
    private void openRadialAt(float screenX, float screenY) {
        if (game == null) return;
        float wxx = wxAt(screenX), wyy = wyAt(screenY);
        int[] qr = worldToHex(wxx, wyy);
        float hx = hexCenterX(qr[0], qr[1]), hy = hexCenterY(qr[1]);
        if (hx < 2f || hy < 2f || hx > worldW - 2f || hy > worldH - 2f
                || world.continentAt(hx, hy) < 0 || !world.isBuildable(hx, hy)) {
            game.say("六边形要落在陆地草地上才能建造");
            return;
        }
        if (!game.inBuildZone(hx, hy)) {
            game.say("超出建造范围（多建民居、增加人口可扩大范围）");
            return;
        }
        radialCellWX = hx; radialCellWY = hy;
        float marginX = dp(104), marginY = dp(124);
        float px = sx(hx), py = sy(hy);
        if (viewW < 2 * marginX) radialCx = viewW * 0.5f;
        else radialCx = clamp(px, marginX, viewW - marginX);
        if (viewH < 2 * marginY) radialCy = viewH * 0.5f;
        else radialCy = clamp(py, marginY, viewH - marginY);
        radialItemPx = dp(64);
        radialSelected = -1;
        radialOpen = true;
    }

    private void updateRadialSelection(float fx, float fy) {
        float dx = fx - radialCx, dy = fy - radialCy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < dp(16)) { radialSelected = -1; return; }
        int n = Game.SPECIAL_TYPES.length;
        double a = (Math.toDegrees(Math.atan2(dy, dx)) + 90 + 180.0 / n + 720.0) % 360.0;
        radialSelected = ((int) Math.floor(a / (360.0 / n))) % n;
    }

    private void drawRadial(Canvas c) {
        fillPaint.setColor(0x55000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        // 高亮选中的六边形
        hedgePaint.setColor(0x3AFFD76A);
        hedgeStroke.setColor(0xFFE2C15A);
        hedgeStroke.setStrokeWidth(dp(1.8f));
        buildHexPath(c, sx(radialCellWX), sy(radialCellWY), Game.HEX_R * ppu * 0.94f);
        c.drawPath(hexPath, hedgePaint);
        c.drawPath(hexPath, hedgeStroke);

        int n = Game.SPECIAL_TYPES.length;
        float outer = dp(94);
        fillPaint.setColor(0xE60E1820);
        c.drawCircle(radialCx, radialCy, outer, fillPaint);
        strokePaint.setColor(0x55FFD76A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawCircle(radialCx, radialCy, outer, strokePaint);
        fillPaint.setColor(0xCC0A1118);
        c.drawCircle(radialCx, radialCy, dp(24), fillPaint);

        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setShadowLayer(dp(1.2f), 0, dp(1f), 0xCC000000);
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(-90 + i * (360.0 / n));
            float ix = radialCx + (float) Math.cos(ang) * radialItemPx;
            float iy = radialCy + (float) Math.sin(ang) * radialItemPx;
            int type = Game.SPECIAL_TYPES[i];
            boolean sel = radialSelected == i;
            boolean afford = game.materials + 0.001f >= Game.wheelCost(type);
            float rad = dp(16.5f) * (sel ? 1.16f : 1f);
            fillPaint.setColor(sel ? 0xE62F4A3A : 0xDD14222E);
            c.drawCircle(ix, iy, rad, fillPaint);
            strokePaint.setColor(sel ? 0xFFE2C15A : 0xFF3A5064);
            strokePaint.setStrokeWidth(sel ? dp(2.0f) : dp(1.2f));
            c.drawCircle(ix, iy, rad, strokePaint);
            // 图标按比例缩放到圆内
            float ih = sel ? dp(20) : dp(17);
            drawIconCenteredInCircle(c, BUILDING_SPRITES[type], ix, iy, ih, afford ? 255 : 95);
            // 每个图标下方直接标出木材价格（原来底部建造卡片上的价格搬进轮盘）
            textPaint.setTextSize(dp(7.5f));
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(Game.wheelCost(type) + "木", ix, iy + rad + dp(9f), textPaint);
        }
        textPaint.clearShadowLayer();
        textPaint.setTextAlign(Paint.Align.CENTER);
        // 轮盘下方：当前选中的建筑名称与木材消耗
        float labelY = radialCy + outer + dp(13);
        if (radialSelected >= 0 && radialSelected < n) {
            int type = Game.SPECIAL_TYPES[radialSelected];
            boolean afford = game.materials + 0.001f >= Game.wheelCost(type);
            String label = game.buildingTypeName(type) + " · " + Game.wheelCost(type) + " 木材";
            textPaint.setTypeface(boldFace);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(label, radialCx, labelY, textPaint);
        } else {
            textPaint.setTypeface(boldFace);
            textPaint.setTextSize(dp(9f));
            textPaint.setColor(C_MUTED);
            c.drawText("按住滑动选择 · 松手建造 · 滑回中心取消", radialCx, labelY, textPaint);
        }
        // 上方提示
        textPaint.setTextSize(dp(8.5f));
        textPaint.setColor(0x99A9B9C8);
        float tipY = Math.max(dp(14), radialCy - outer - dp(8));
        c.drawText("建筑都在这里建，价格用木材", radialCx, tipY, textPaint);
    }

    /** 画在圆形按钮里的图标：把矩形图标限制在直径的 0.9 范围内 */
    private void drawIconCenteredInCircle(Canvas c, String name, float cx, float cy, float sizePx, int alpha) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float maxSide = Math.max(b.getWidth(), b.getHeight());
        float scaleF = sizePx / maxSide;
        float w = b.getWidth() * scaleF, h = b.getHeight() * scaleF;
        iconPaint.setAlpha(alpha);
        dstRect.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
        c.drawBitmap(b, null, dstRect, iconPaint);
        iconPaint.setAlpha(255);
    }

    // ================== 观察者模式 ==================
    private void drawEyeIcon(Canvas c, float cx, float cy, float h, int color) {
        eyePath.reset();
        float w = h * 1.55f;
        eyePath.moveTo(cx - w * 0.5f, cy);
        eyePath.quadTo(cx, cy - h * 0.62f, cx + w * 0.5f, cy);
        eyePath.quadTo(cx, cy + h * 0.62f, cx - w * 0.5f, cy);
        eyePath.close();
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(dp(1.5f));
        c.drawPath(eyePath, strokePaint);
        fillPaint.setColor(color);
        c.drawCircle(cx, cy, h * 0.22f, fillPaint);
    }

    /** 在矩形中间按比例画立绘（角色/建筑的样子） */
    private void drawPortraitSprite(Canvas c, String name, float cx, float cy, float maxW, float maxH) {
        if (name == null) return;
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float scale = Math.min(maxW / b.getWidth(), maxH / b.getHeight());
        float w = b.getWidth() * scale, h = b.getHeight() * scale;
        iconPaint.setAlpha(255);
        dstRect.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
        c.drawBitmap(b, null, dstRect, iconPaint);
    }

    private void drawObserver(Canvas c) {
        if (game == null) return;
        boolean hasSel = false;
        String body = "", portrait = null;
        if (obsBuilding != null) {
            hasSel = true;
            body = game.buildingSummary(obsBuilding);
            portrait = BUILDING_SPRITES[obsBuilding.type];
        } else if (obsHuman != null) {
            hasSel = true;
            body = game.humanSummary(obsHuman);
            int fr = ((int) (timeSec * 4f)) & 1;
            portrait = humanSpriteName(obsHuman, fr);
        } else if (obsZombie != null) {
            hasSel = true;
            body = game.zombieSummary(obsZombie);
            boolean moving = obsZombie.vx * obsZombie.vx + obsZombie.vy * obsZombie.vy > 0.01f;
            int fr = moving ? (((int) (timeSec * 5f)) & 1) : 0;
            portrait = zombieSpriteName(obsZombie, fr);
        }
        // 没有选中对象时收起面板，不再常驻教程文字
        if (!hasSel) {
            observePanelRect.setEmpty();
            return;
        }

        float pw = Math.min(dp(hasSel ? 368f : 310f), viewW * (hasSel ? 0.58f : 0.44f));
        float left = safeL();
        float top = safeT() + dp(52f);
        float maxH = safeB() - top - dp(34f);
        if (maxH < dp(90f)) { top = safeT(); maxH = safeB() - top - dp(34f); }
        float portraitW = hasSel ? dp(66f) : 0f;
        float textLeft = left + dp(10f) + portraitW;
        float wrapW = pw - dp(20f) - portraitW;

        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(9.2f));
        ArrayList<String> lines = wrapText(body.trim(), (int) wrapW);
        float lineH = dp(12.4f), headH = dp(25f), padB = dp(9f);
        float portraitH = hasSel ? dp(62f) : 0f;
        int maxLines = Math.max(1, (int) ((maxH - headH - padB - dp(12f)) / lineH));
        boolean cut = lines.size() > maxLines;
        if (cut) lines = new ArrayList<String>(lines.subList(0, maxLines));
        float textH = lines.size() * lineH + (cut ? dp(10f) : 0f);
        float bodyH = Math.max(textH, portraitH);
        float h = headH + bodyH + padB;
        observePanelRect.set(left, top, left + pw, top + h);
        fillPaint.setColor(0xE60E1820);
        c.drawRoundRect(observePanelRect, dp(10), dp(10), fillPaint);
        strokePaint.setColor(0x99FFD76A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRoundRect(observePanelRect, dp(10), dp(10), strokePaint);

        textPaint.setColor(C_GOLD);
        textPaint.setTextSize(dp(10.5f));
        c.drawText("观察者模式", left + dp(10f), top + dp(16.5f), textPaint);
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(C_MUTED);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("点空白取消", left + pw - dp(10f), top + dp(16f), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        if (hasSel) {
            RectF pb = new RectF(left + dp(9f), top + headH, left + dp(9f) + dp(56f), top + headH + dp(58f));
            fillPaint.setColor(0x80131F2A);
            c.drawRoundRect(pb, dp(6), dp(6), fillPaint);
            drawPortraitSprite(c, portrait, pb.centerX(), pb.centerY(), pb.width() - dp(8f), pb.height() - dp(6f));
        }

        float ty = top + headH + dp(9f);
        textPaint.setTextSize(dp(9.2f));
        for (int i = 0; i < lines.size(); i++) {
            String ln = lines.get(i);
            boolean key = ln.startsWith("作用") || ln.startsWith("物品") || ln.startsWith("武器")
                    || ln.startsWith("状态") || ln.startsWith("攻击") || ln.startsWith("生命")
                    || ln.startsWith("工具") || ln.startsWith("身份") || ln.startsWith("产出");
            textPaint.setColor(key ? 0xFFD9E7F2 : 0xFFC6D4E0);
            c.drawText(ln, textLeft, ty, textPaint);
            ty += lineH;
        }
        if (cut) {
            textPaint.setColor(C_MUTED);
            c.drawText("…", textLeft, ty, textPaint);
        }
    }

    private void toggleObserve() {
        observeMode = !observeMode;
        creativeMode = false; radialOpen = false;
        mapDown = false; panning = false; pressing = false;
        if (observeMode) {
            obsBuilding = null; obsHuman = null; obsZombie = null;
            observeHintTime = 3.2f;
            game.say("观察者模式：点击建筑或人类/僵尸查看详情");
        } else {
            obsBuilding = null; obsHuman = null; obsZombie = null;
            observePanelRect.setEmpty();
            game.say("退出观察者模式");
        }
        game.messageTime = 2.6f;
    }

    private void pickObserve(float wx, float wy) {
        float bestQ = 1e9f;
        int kind = 0;
        Game.Building pb = null;
        Game.Human ph = null;
        Game.Zombie pz = null;
        for (Game.Building b : game.buildings) {
            if (!b.alive) continue;
            float cx = b.x, cy = b.y - Game.B_SPRITE_H[b.type] * 0.42f;
            float rx = Math.max(Game.B_SPRITE_W[b.type] * 0.62f, 16f);
            float ry = Math.max(Game.B_SPRITE_H[b.type] * 0.62f, 16f);
            float nx = (wx - cx) / rx, ny = (wy - cy) / ry;
            float q = nx * nx + ny * ny;
            if (q <= 1f && q < bestQ) { bestQ = q; kind = 1; pb = b; }
        }
        for (Game.Human h : game.humans) {
            if (!h.alive) continue;
            float cx = h.x, cy = h.y - 15f;
            float nx = (wx - cx) / 19f, ny = (wy - cy) / 22f;
            float q = nx * nx + ny * ny;
            if (q <= 1f && q < bestQ) { bestQ = q; kind = 2; ph = h; }
        }
        for (Game.Zombie z : game.zombies) {
            if (!z.alive) continue;
            float cx = z.x, cy = z.y - 14f;
            float rr = Math.max(18f, Game.Z_SPRITE_H[z.type] * 0.62f);
            float nx = (wx - cx) / rr, ny = (wy - cy) / rr;
            float q = nx * nx + ny * ny;
            if (q <= 1f && q < bestQ) { bestQ = q; kind = 3; pz = z; }
        }
        obsBuilding = kind == 1 ? pb : null;
        obsHuman = kind == 2 ? ph : null;
        obsZombie = kind == 3 ? pz : null;
        if (kind == 0) {
            // 点空白：清除选中并收起面板
            observeHintTime = 0f;
            observePanelRect.setEmpty();
        }
    }

    // ================== 更新弹窗/提示 ==================
    public void showToast(String s) {
        systemToast = s;
        systemToastUntil = SystemClock.uptimeMillis() + 2800L;
        invalidate();
    }

    private void drawSystemToast(Canvas c) {
        if (systemToast == null || SystemClock.uptimeMillis() > systemToastUntil) return;
        float top = safeT() + dp(60);
        drawPill(c, systemToast, dp(14), top, viewW - dp(28), dp(11f),
                0xE6101B24, 0x557FD4FF, C_TEXT, 255, true);
    }

    public void onUpdateFound(UpdateInfo info) {
        this.updateInfo = info;
        updateState = UPD_AVAILABLE;
        panelHidden = false; updateProgress = 0; updateError = "";
        radialOpen = false; settingsOpen = false; aboutOpen = false;
        invalidate();
    }
    public void onUpdateNone(boolean manual) { if (manual) showToast("已是最新版本"); }
    public void onUpdateCheckError(String msg, boolean manual) { if (manual) showToast("检查更新失败：" + msg); }
    public void onUpdateProgress(int pct, String note) {
        updateState = UPD_DOWNLOADING;
        if (pct >= 0) updateProgress = pct;
        if (note != null && note.length() > 0) updateNote = note;
        invalidate();
    }
    public void onUpdateDownloaded() { updateState = UPD_READY; panelHidden = false; updateProgress = 100; invalidate(); }
    public void onUpdateError(String msg) { updateState = UPD_ERROR; panelHidden = false; updateError = msg == null ? "未知错误" : msg; invalidate(); }
    public void onUpdateInstalling() { updateState = UPD_NONE; panelHidden = false; showToast("已拉起系统安装器，请按提示完成安装"); }

    private void drawUpdateOverlay(Canvas c) {
        fillPaint.setColor(0x99000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        primaryVisible = false; secondaryVisible = false;
        primaryRect.setEmpty(); secondaryRect.setEmpty();
        float pw = Math.min(viewW - dp(100), dp(300));
        float ph = dp(200);
        float x0 = (viewW - pw) * 0.5f, y0 = (viewH - ph) * 0.5f;
        fillPaint.setColor(0xF0101A22);
        c.drawRoundRect(new RectF(x0, y0, x0 + pw, y0 + ph), dp(14), dp(14), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(C_TEXT);
        textPaint.setTextSize(dp(14.5f));
        String title;
        if (updateState == UPD_AVAILABLE) title = "发现新版本 v" + (updateInfo != null ? updateInfo.version : "");
        else if (updateState == UPD_DOWNLOADING) title = "正在下载更新…";
        else if (updateState == UPD_READY) title = "下载完成，可以安装";
        else title = "更新失败";
        c.drawText(title, x0 + pw * 0.5f, y0 + dp(28), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(0xFFCFD8E3);
        String body;
        if (updateState == UPD_AVAILABLE) {
            body = updateInfo != null && updateInfo.notes != null && updateInfo.notes.length() > 0
                    ? updateInfo.notes : "点击“立即更新”在应用内下载新版安装包。";
        } else if (updateState == UPD_DOWNLOADING) {
            body = updateProgress >= 0 ? ("正在下载… " + updateProgress + "%" + (updateNote.length() > 0 ? " · " + updateNote : ""))
                    : ("正在下载… " + updateNote);
        } else if (updateState == UPD_READY) {
            body = "安装包已下载到本地。点击“安装”会拉起系统确认框，按提示确认即可完成更新。";
        } else {
            body = updateError + "\n可点“重试下载”重新下载。";
        }
        ArrayList<String> lines = wrapText(body, (int) (pw - dp(36)));
        float ly = y0 + dp(50);
        for (int i = 0; i < lines.size() && i < 4; i++) {
            c.drawText(lines.get(i), x0 + dp(18), ly, textPaint);
            ly += dp(15f);
        }
        if (updateState == UPD_DOWNLOADING) {
            float bx = x0 + dp(18), by = y0 + ph - dp(76);
            float bw = pw - dp(36), bh = dp(8);
            fillPaint.setColor(0xFF22313F);
            c.drawRect(bx, by, bx + bw, by + bh, fillPaint);
            fillPaint.setColor(0xFF62D86B);
            c.drawRect(bx, by, bx + bw * clamp(updateProgress / 100f, 0f, 1f), by + bh, fillPaint);
        }
        float btnY = y0 + ph - dp(44), btnH = dp(30);
        float btnW = (pw - dp(36) - dp(8)) * 0.5f;
        String primaryLabel = null;
        if (updateState == UPD_AVAILABLE) primaryLabel = "立即更新";
        else if (updateState == UPD_READY) primaryLabel = "安装";
        else if (updateState == UPD_ERROR) primaryLabel = "重试下载";
        else if (updateState == UPD_DOWNLOADING) primaryLabel = "下载中…";
        String secondaryLabel;
        if (updateState == UPD_AVAILABLE) secondaryLabel = "稍后";
        else if (updateState == UPD_DOWNLOADING) secondaryLabel = "隐藏";
        else if (updateState == UPD_READY) secondaryLabel = "稍后";
        else secondaryLabel = "关闭";
        primaryRect.set(x0 + dp(18), btnY, x0 + dp(18) + btnW, btnY + btnH);
        secondaryRect.set(primaryRect.right + dp(8), btnY, primaryRect.right + dp(8) + btnW, btnY + btnH);
        boolean primaryActive = updateState != UPD_DOWNLOADING;
        if (primaryActive) primaryVisible = true;
        drawFlatBtn(c, primaryRect, primaryLabel, primaryActive ? 0xB02F5A42 : 0xFF22303B, primaryActive ? C_TEXT : C_MUTED);
        secondaryVisible = true;
        drawFlatBtn(c, secondaryRect, secondaryLabel, 0x8C1B2B3A, C_TEXT);
    }

    private void handleUpdateTouch(float x, float y) {
        if (primaryVisible && primaryRect.contains(x, y)) {
            if (updateState == UPD_AVAILABLE || updateState == UPD_ERROR) {
                updateState = UPD_DOWNLOADING; updateProgress = 0; updateNote = ""; updateError = "";
                if (updateInfo != null && host != null) host.downloadUpdate(updateInfo);
            } else if (updateState == UPD_READY) {
                if (host != null) host.installUpdate();
            }
            invalidate();
        } else if (secondaryVisible && secondaryRect.contains(x, y)) {
            if (updateState == UPD_DOWNLOADING) panelHidden = true;
            else updateState = UPD_NONE;
            invalidate();
        }
    }

    // ================== 触控 ==================
    private void toggleCreative() {
        creativeMode = !creativeMode;
        if (creativeMode) {
            observeMode = false;
            obsBuilding = null; obsHuman = null; obsZombie = null;
            observePanelRect.setEmpty();
        }
        radialOpen = false; mapDown = false; panning = false; pressing = false;
        if (creativeMode) {
            game.say("建造模式：长按绿色六边形弹出轮盘，按住滑动选择建筑，松手建造（消耗木材）");
            game.messageTime = 3.2f;
        } else {
            game.say("退出建造模式");
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        int action = e.getActionMasked();
        if (updateState != UPD_NONE && !panelHidden) {
            if (action == MotionEvent.ACTION_DOWN) handleUpdateTouch(x, y);
            return true;
        }
        if (startScreen || game == null || world == null) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (saveAvailable && startContinueRect.contains(x, y)) continueGame();
                else if (startNewRect.contains(x, y)) startNewWorld();
            }
            return true;
        }
        if (settingsOpen || aboutOpen) {
            if (action == MotionEvent.ACTION_DOWN) settingsTouch(x, y);
            return true;
        }
        if (techOpen) {
            if (action == MotionEvent.ACTION_DOWN) {
                if (techCloseRect.contains(x, y) || !techPanelRect.contains(x, y)) techOpen = false;
            }
            return true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                if (settingsBtnRect.contains(x, y)) {
                    settingsOpen = true; aboutOpen = false; announceOpen = false;
                    return true;
                }
                if (rebuildVisible && rebuildRect.contains(x, y)) { game.rebuildTownHall(); return true; }
                if (minimapRect.contains(x, y)) { jumpFromMinimap(x, y); return true; }
                if (fullMapRect.contains(x, y)) {
                    setZoom(minZoom);
                    camX = worldW * 0.5f; camY = worldH * 0.5f;
                    clampCamera();
                    return true;
                }
                if (zoomInRect.contains(x, y)) { setZoom(zoom * 1.25f); return true; }
                if (zoomOutRect.contains(x, y)) { setZoom(zoom / 1.25f); return true; }
                if (homeRect.contains(x, y)) { camX = game.townHallX; camY = game.townHallY; clampCamera(); return true; }
                if (observeMode && observePanelRect.contains(x, y)) return true;
                if (game.awaitingMain) {
                    // 点草地放置主建筑；避开顶部 HUD 和底部提示条，别把主建筑建在界面下面
                    if (y > safeT() + dp(52) && y < safeB() - dp(40)) {
                        game.tryPlaceMain(wxAt(x), wyAt(y));
                    }
                    return true;
                }
                if (techInfoRect.contains(x, y)) { techOpen = true; return true; }
                if (expeditionVisible && expeditionRect.contains(x, y)) { game.startExpedition(); return true; }
                if (observeRect.contains(x, y)) { toggleObserve(); return true; }
                if (modeRect.contains(x, y)) { toggleCreative(); return true; }
                gestureDownX = x; gestureDownY = y; lastX = x; lastY = y;
                gestureMoved = false; panning = false; mapDown = true;
                if (creativeMode) {
                    // 长按六边形才弹出轮盘（在 step() 里计时 330ms）；提前拖动则是平移地图
                    pressing = true;
                    pressStartNs = System.nanoTime();
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (e.getPointerCount() >= 2) {
                    radialOpen = false; panning = false; mapDown = false; pressing = false; gestureMoved = true;
                    pinchActive = true;
                    float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
                    pinchStartDist = Math.max(10f, (float) Math.sqrt(dx * dx + dy * dy));
                    pinchStartZoom = zoom;
                    float mx = (e.getX(0) + e.getX(1)) * 0.5f, my = (e.getY(0) + e.getY(1)) * 0.5f;
                    pinchAnchorWX = wxAt(mx); pinchAnchorWY = wyAt(my);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (pinchActive && e.getPointerCount() >= 2) {
                    float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
                    float dist = Math.max(10f, (float) Math.sqrt(dx * dx + dy * dy));
                    float mx = (e.getX(0) + e.getX(1)) * 0.5f, my = (e.getY(0) + e.getY(1)) * 0.5f;
                    zoom = clamp(pinchStartZoom * dist / pinchStartDist, minZoom, MAX_ZOOM);
                    ppu = baseScale * zoom;
                    camX = pinchAnchorWX - (mx - viewW * 0.5f) / ppu;
                    camY = pinchAnchorWY - (my - viewH * 0.5f) / ppu;
                    clampCamera();
                    return true;
                }
                if (radialOpen) { updateRadialSelection(x, y); return true; }
                if (pressing && Math.hypot(x - gestureDownX, y - gestureDownY) > dp(12)) pressing = false;
                if (!panning && mapDown) {
                    if (Math.hypot(x - gestureDownX, y - gestureDownY) > dp(10)) { panning = true; gestureMoved = true; }
                }
                if (panning && mapDown) {
                    camX -= (x - lastX) / ppu;
                    camY -= (y - lastY) / ppu;
                    clampCamera();
                }
                lastX = x; lastY = y;
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                if (pinchActive) { pinchActive = false; mapDown = false; panning = false; pressing = false; gestureMoved = true; }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (pinchActive) { pinchActive = false; mapDown = false; panning = false; return true; }
                if (radialOpen) {
                    updateRadialSelection(x, y);
                    int sel = radialSelected;
                    float hx = radialCellWX, hy = radialCellWY;
                    radialOpen = false; mapDown = false; panning = false;
                    if (sel >= 0) game.tryPlaceWheel(Game.SPECIAL_TYPES[sel], hx, hy);
                    return true;
                }
                if (mapDown) {
                    mapDown = false;
                    pressing = false;
                    if (!panning && !gestureMoved) {
                        if (observeMode) pickObserve(wxAt(x), wyAt(y));
                    }
                    panning = false;
                    return true;
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                radialOpen = false; pinchActive = false; mapDown = false; panning = false; pressing = false;
                return true;
            }
        }
        return true;
    }
}
