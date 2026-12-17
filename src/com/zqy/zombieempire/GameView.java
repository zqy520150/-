package com.zqy.zombieempire;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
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
    private static final int BG_TILE_PX = 48;
    private static final int CHUNK_TILES = 8;
    private static final int OVERVIEW_PX = 8;
    private static final int LOW_TILE_PX = 12;
    /** 远景概览只在这一屏每格像素以下才启用（比旧版 9px 更晚切概览）。 */
    private static final float FAR_TILE_PX = 6f;
    /** 每格显示像素小于此值时改用整图预渲染的 12px/格陆地层（保留地形细节与海岸/河流）。 */
    private static final float DETAIL_MIN_TILE_PX = 20f;
    /** 海岸平滑场每格采样数（用于自然海岸线、沙滩边、岸边浪花）。 */
    private static final int FIELD_STEP = 4;
    /** 河道距离场分辨率（每格采样数），用于生成等宽、连续、圆滑转弯的河道。 */
    private static final int RIVER_F = 6;
    private float worldW = 1000f, worldH = 1000f;
    private float minZoom = DEFAULT_MIN_ZOOM;

    private final LinkedHashMap<Long, Bitmap> chunkCache = new LinkedHashMap<Long, Bitmap>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Long, Bitmap> eldest) {
            return size() > 256;
        }
    };
    private Bitmap emptyChunk;
    private Bitmap seaBaseBmp;
    /** 海岸/陆地平滑场：byte 0..255 陆地覆盖度，FIELD_STEP 采样/格。 */
    private byte[] landField;
    private int fieldW, fieldH;
    /** 与 landField 同尺寸的平滑地形颜色（0xFFRRGGBB），用于海岸沙滩过渡与溢出色。 */
    private int[] fieldColor;
    /** 河道距离场（每格 RIVER_F 采样；离河道中心线的距离，单位：格）。 */
    private byte[] riverField;
    private int riverFieldW, riverFieldH;
    /** 每格河道半宽（0.01 格，经扩张，供河道渲染按下游位置渐变宽度）。 */
    private byte[] riverWidthField;
    private int[] riverWaterPx;
    private int riverWaterW, riverWaterH;
    private final HashMap<String, Bitmap> lowSprites = new HashMap<String, Bitmap>();
    private BitmapShader[] seaShaderA, seaShaderB;
    private final Matrix shaderMatrix = new Matrix();
    private final Paint filteredPix = new Paint();
    private final Paint spritePix = new Paint();
    private final Paint seaPaintA = new Paint();
    private final Paint seaPaintB = new Paint();
    private final Paint flowPaint = new Paint();
    private final Paint chunkFilterPaint = new Paint();
    private Bitmap minimapBmp;
    private Bitmap overviewBmp;
    /** 中等缩放用整图预渲染陆地层（12px/格，海面透明）；一次烘焙进基础内存，缩放时不再重建分块。 */
    private Bitmap midMapBmp;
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
    private final Rect srcRect = new Rect();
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
            "tile_rock_0", "tile_rock_1", "tile_rock_2", "tile_rock_3", "tile_bridge_0", "tile_bridge_1",
            "tile_grass_hi_0", "tile_grass_hi_1", "tile_grass_hi_2", "tile_grass_hi_3", "tile_grass_hi_4",
            "tile_dirt_hi_0", "tile_dirt_hi_1", "tile_grave_hi_0", "tile_grave_hi_1",
            "tile_deep_hi_0", "tile_deep_hi_1", "tile_ocean_hi_0", "tile_ocean_hi_1",
            "tile_shallow_hi_0", "tile_shallow_hi_1", "tile_river_hi_0", "tile_river_hi_1",
            "tile_beach_hi_0", "tile_beach_hi_1", "tile_forest_hi_0", "tile_forest_hi_1",
            "tile_rock_hi_0", "tile_rock_hi_1", "tile_rock_hi_2", "tile_rock_hi_3",
            "tile_bridge_hi_0", "tile_bridge_hi_1",
            "fx_rain", "fx_snow", "fx_fog", "fx_wind", "fx_heat", "fx_flood", "fx_crack",
            "fx_ember", "fx_frost", "fx_horde", "ui_btn_gold", "ui_btn_dark", "start_bg",
            "riverflow", "river_water"};

    private static final String[] HUMAN_SPRITES = buildHumanSpriteNames();
    private static final String[] MOUNTAIN_HI_SPRITES = buildMountainSpriteNames();
    private static final String[] SEA_WAVE_SPRITES = buildSeaWaveSpriteNames();
    private static final String[] MOUNTAIN_RANGE_SPRITES = buildMountainRangeSpriteNames();

    private static String[] buildMountainSpriteNames() {
        ArrayList<String> out = new ArrayList<String>();
        for (int mask = 0; mask < 16; mask++) {
            for (int v = 0; v < 4; v++) out.add("mnt_" + mask + "_" + v);
        }
        return out.toArray(new String[0]);
    }

    private static String[] buildSeaWaveSpriteNames() {
        ArrayList<String> out = new ArrayList<String>();
        for (int f = 0; f < 8; f++) out.add("sea_wave_" + f);
        return out.toArray(new String[0]);
    }

    private static String[] buildMountainRangeSpriteNames() {
        ArrayList<String> out = new ArrayList<String>();
        for (int v = 0; v < MountainMasks.VARIANTS; v++) out.add("mountain_range_hi_" + v);
        return out.toArray(new String[0]);
    }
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
            "v0.13.0 更新：\n"
            + "1. 生物建模重做：村民/士兵/科研人员/猎人/僵尸/动物全部换成高分辨率像素建模（更细致的身体、衣物、武器、面部与行走帧），贴图平滑缩放。\n"
            + "2. 建筑重做：市政厅/箭塔/兵营/民居/农田/伐木场/采石场/拒马/火盆/牧场/猎人小屋/码头/学宫/帆船/僵尸图腾全部重画为高分辨率建筑（屋顶/墙体/门窗/烟囱/瓦片/阴影），宽高比与碰撞范围一致；废墟也从新建筑生成。\n"
            + "3. 性能：实体贴图改为双线性过滤，高分辨率素材在任意缩放都清晰平滑；海面/河流/山脉/缩放优化保持不变。\n"
            + "4. 测试 228 项全部通过。";

    public GameView(Context context) {
        super(context);
        setFocusable(true);
        try {
            versionName = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {}
        pix.setFilterBitmap(false); pix.setAntiAlias(false);
        filteredPix.setFilterBitmap(true); filteredPix.setAntiAlias(false); filteredPix.setDither(true);
        spritePix.setFilterBitmap(true); spritePix.setAntiAlias(false);
        chunkFilterPaint.setFilterBitmap(true); chunkFilterPaint.setAntiAlias(false);
        seaPaintA.setFilterBitmap(true); seaPaintA.setAntiAlias(false); seaPaintA.setDither(true);
        seaPaintB.setFilterBitmap(true); seaPaintB.setAntiAlias(false); seaPaintB.setDither(true);
        seaPaintB.setAlpha(150);
        flowPaint.setFilterBitmap(true); flowPaint.setAntiAlias(false);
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
        emptyChunk = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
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
        for (String n : MOUNTAIN_HI_SPRITES) names.add(n);
        for (String n : SEA_WAVE_SPRITES) names.add(n);
        for (String n : MOUNTAIN_RANGE_SPRITES) names.add(n);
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
        String base; int mod;
        switch (t) {
            case World.DEEP: base = "deep"; mod = 2; break;
            case World.OCEAN: base = "ocean"; mod = 2; break;
            case World.SHALLOW: base = "shallow"; mod = 2; break;
            case World.RIVER: base = "river"; mod = 2; break;
            case World.BEACH: base = "beach"; mod = 2; break;
            case World.FOREST: base = "forest"; mod = 2; break;
            case World.ROCK: base = "rock"; mod = 4; break;
            case World.BRIDGE: base = "bridge"; mod = 2; break;
            default: base = "grass"; mod = 5; break;
        }
        int idx = Math.abs(variant) % mod;
        // 优先用 48px 高清瓦片（离线生成的真实素材），没有时回退旧瓦片
        Bitmap b = sprites.get("tile_" + base + "_hi_" + idx);
        if (b == null) {
            int oldMod = base.equals("grass") ? 5 : (base.equals("rock") ? 4 : 2);
            b = sprites.get("tile_" + base + "_" + (idx % oldMod));
        }
        if (b == null) b = sprites.get("tile_" + base + "_0");
        return b != null ? b : sprites.get("tile_grass_0");
    }

    /** 山岩格子的底层：用林地/草地底，山体由预渲染的大山贴图覆盖，避免灰方格 */
    private Bitmap baseTerrainBitmap(byte t, int variant, int c, int r) {
        if (t == World.ROCK) {
            Bitmap forest = sprites.get("tile_forest_hi_" + ((c + r) & 1));
            if (forest != null) return forest;
            return tileBitmap(World.FOREST, variant);
        }
        return tileBitmap(t, variant);
    }

    private Bitmap roadBitmap(byte t, int variant, int c, int r) {
        String nm = t == World.BRIDGE
                ? ("tile_bridge_hi_" + ((c + r) & 1))
                : ("tile_dirt_hi_" + ((c + r) & 1));
        Bitmap b = sprites.get(nm);
        if (b == null) b = sprites.get("tile_" + (t == World.BRIDGE ? "bridge" : "dirt") + "_" + ((c + r) & 1));
        return b != null ? b : baseTerrainBitmap(t, variant, c, r);
    }

    private void buildWorldCaches() {
        if (world == null) return;
        chunkCache.clear();
        buildSeaAndCoastCaches();
        buildRiverWaterCache();
        buildLowSprites();
        buildSeaShaders();
        buildMidMap();
    }

    private static boolean isSeaCell(byte t) { return World.isOceanTerrain(t); }

    /** 海面平滑水深底色 + 海岸/陆地平滑场（自然海岸线、沙滩过渡与岸边浪花的依据）。 */
    private void buildSeaAndCoastCaches() {
        int cols = world.cols, rows = world.rows;
        int n = cols * rows;
        int[] depth = new int[n];
        java.util.Arrays.fill(depth, 9999);
        int[] q = new int[n];
        int head = 0, tail = 0;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int id = r * cols + c;
                if (!isSeaCell(world.terrainCell(c, r))) {
                    depth[id] = 0;
                    q[tail++] = id;
                }
            }
        }
        int[] ddc = {1, -1, 0, 0}, ddr = {0, 0, 1, -1};
        while (head < tail) {
            int cur = q[head++];
            int c = cur % cols, r = cur / cols;
            if (depth[cur] >= 60) continue;
            for (int k = 0; k < 4; k++) {
                int nc = c + ddc[k], nr = r + ddr[k];
                if (nc < 0 || nr < 0 || nc >= cols || nr >= rows) continue;
                int ni = nr * cols + nc;
                if (depth[ni] > depth[cur] + 1) {
                    depth[ni] = depth[cur] + 1;
                    q[tail++] = ni;
                }
            }
        }
        boolean[] cellLand = new boolean[n];
        int[] cellColor = new int[n];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int id = r * cols + c;
                byte t = world.terrainCell(c, r);
                cellLand[id] = !isSeaCell(t);
                cellColor[id] = landPalette(t);
            }
        }
        fieldW = cols * FIELD_STEP + 1;
        fieldH = rows * FIELD_STEP + 1;
        landField = new byte[fieldW * fieldH];
        fieldColor = new int[fieldW * fieldH];
        int bw = cols * FIELD_STEP, bh = rows * FIELD_STEP;
        int[] seaBuf = new int[bw * bh];
        long seed = world.seed;
        int SAND_R = 204, SAND_G = 183, SAND_B = 134;
        for (int j = 0; j < fieldH; j++) {
            float v = j / (float) FIELD_STEP;
            float sy = v - 0.5f;
            int r0 = (int) Math.floor(sy);
            float fy = sy - r0;
            fy = fy * fy * (3f - 2f * fy);
            for (int i = 0; i < fieldW; i++) {
                float u = i / (float) FIELD_STEP;
                float sx = u - 0.5f;
                int c0 = (int) Math.floor(sx);
                float fx = sx - c0;
                fx = fx * fx * (3f - 2f * fx);
                float landSum = 0f, rSum = 0f, gSum = 0f, bSum = 0f;
                float dSum = 0f, dWeight = 0f;
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int cc = c0 + dx, rr = r0 + dy;
                        if (cc < 0 || rr < 0 || cc >= cols || rr >= rows) continue;
                        float w = (dx == 0 ? 1f - fx : fx) * (dy == 0 ? 1f - fy : fy);
                        int id = rr * cols + cc;
                        dSum += w * depth[id];
                        dWeight += w;
                        if (!cellLand[id]) continue;
                        int col = cellColor[id];
                        landSum += w;
                        rSum += w * ((col >> 16) & 255);
                        gSum += w * ((col >> 8) & 255);
                        bSum += w * (col & 255);
                    }
                }
                float nz = vnoise2(u * 0.55f, v * 0.55f, seed + 91L) * 0.65f
                        + vnoise2(u * 1.65f, v * 1.65f, seed + 133L) * 0.35f;
                float land = landSum + (nz - 0.5f) * 0.22f;
                land = clamp(land, 0f, 1f);
                int idx = j * fieldW + i;
                landField[idx] = (byte) (int) (land * 255f);
                int rawR = SAND_R, rawG = SAND_G, rawB = SAND_B;
                if (landSum > 0.001f) {
                    rawR = (int) (rSum / landSum);
                    rawG = (int) (gSum / landSum);
                    rawB = (int) (bSum / landSum);
                }
                float edge = 1f - smooth01((land - 0.72f) / 0.18f);
                edge = clamp(edge, 0f, 1f) * 0.82f;
                int sn = (int) ((nz - 0.5f) * 16f);
                int sr = clampInt(SAND_R + sn, 0, 255), sg = clampInt(SAND_G + sn, 0, 255), sb = clampInt(SAND_B + sn, 0, 255);
                int er = (int) (rawR + (sr - rawR) * edge);
                int eg = (int) (rawG + (sg - rawG) * edge);
                int eb = (int) (rawB + (sb - rawB) * edge);
                fieldColor[idx] = (clampInt(er, 0, 255) << 16) | (clampInt(eg, 0, 255) << 8) | clampInt(eb, 0, 255);
                if (i < bw && j < bh) {
                    float d = dWeight > 0.001f ? dSum / dWeight : 40f;
                    float wn = vnoise2(u * 0.9f + 17f, v * 0.9f + 9f, seed + 211L) * 0.6f
                            + vnoise2(u * 2.4f, v * 2.4f, seed + 277L) * 0.4f;
                    seaBuf[j * bw + i] = 0xFF000000 | seaColor(d, wn);
                }
            }
        }
        seaBaseBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.RGB_565);
        seaBaseBmp.setPixels(seaBuf, 0, bw, 0, 0, bw, bh);
        buildRiverDistanceField();
        buildOverview(depth);
    }

    private void buildRiverWaterCache() {
        Bitmap b = sprites.get("river_water");
        if (b == null) { riverWaterPx = null; return; }
        riverWaterW = b.getWidth();
        riverWaterH = b.getHeight();
        riverWaterPx = new int[riverWaterW * riverWaterH];
        b.getPixels(riverWaterPx, 0, riverWaterW, 0, 0, riverWaterW, riverWaterH);
    }

    private static int clampInt(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

    private static float smooth01(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return t * t * (3f - 2f * t);
    }

    private int landPalette(byte t) {
        switch (t) {
            case World.BEACH: return 0xCCB486;
            case World.FOREST: return 0x325A30;
            case World.ROCK: return 0x646E68;
            case World.GRAVE: return 0x5E6654;
            case World.RIVER: return 0x3E8E9A;
            case World.BRIDGE: return 0x8A6A48;
            default: return 0x4E7E3C;
        }
    }

    /** 海水颜色：岸边浅青绿 -> 浅海蓝 -> 外海深蓝（平滑渐变）。 */
    private static int seaColor(float d, float noise) {
        float[] stops = {0f, 1.5f, 3f, 5f, 8f, 13f, 22f};
        int[][] cols = {
                {112, 198, 188}, {70, 166, 170}, {44, 132, 152}, {28, 100, 132},
                {18, 74, 110}, {12, 52, 88}, {8, 38, 70}
        };
        int seg = 0;
        while (seg < stops.length - 2 && d > stops[seg + 1]) seg++;
        float t = clamp((d - stops[seg]) / (stops[seg + 1] - stops[seg]), 0f, 1f);
        int r = (int) (cols[seg][0] + (cols[seg + 1][0] - cols[seg][0]) * t);
        int g = (int) (cols[seg][1] + (cols[seg + 1][1] - cols[seg][1]) * t);
        int b = (int) (cols[seg][2] + (cols[seg + 1][2] - cols[seg][2]) * t);
        r = clampInt(r + (int) ((noise - 0.5f) * 14f), 0, 255);
        g = clampInt(g + (int) ((noise - 0.5f) * 18f), 0, 255);
        b = clampInt(b + (int) ((noise - 0.5f) * 22f), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    private static float hashF(int x, int y, long seed) {
        long n = x * 374761393L + y * 668265263L + seed * 1442695040888963407L;
        n = (n ^ (n >>> 13)) * 1274126177L;
        n = n ^ (n >>> 16);
        return (n & 0xFFFFFF) / 16777215f;
    }

    private static float vnoise2(float x, float y, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        float ux = fx * fx * (3f - 2f * fx), uy = fy * fy * (3f - 2f * fy);
        float a = hashF(xi, yi, seed), b = hashF(xi + 1, yi, seed);
        float c = hashF(xi, yi + 1, seed), d = hashF(xi + 1, yi + 1, seed);
        float top = a + (b - a) * ux;
        float bot = c + (d - c) * ux;
        return top + (bot - top) * uy;
    }

    private void drawRiverSegment(float[] dist, int rw, int rh, float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(2, (int) Math.ceil(len * RIVER_F * 2.5f));
        for (int s = 0; s <= steps; s++) {
            float t = s / (float) steps;
            int ix = Math.round((x0 + dx * t) * RIVER_F);
            int iy = Math.round((y0 + dy * t) * RIVER_F);
            if (ix >= 0 && iy >= 0 && ix < rw && iy < rh) dist[iy * rw + ix] = 0f;
        }
    }

    /**
     * 河道中心线距离场：把河流格中心连成线段（含入海/入湖口），再做 8 邻域 chamfer 距离变换。
     * 结果是一条等宽、转弯圆滑、在任何拐角/斜向连接处都不会断开的自然河道。
     */
    private void buildRiverDistanceField() {
        int cols = world.cols, rows = world.rows;
        riverFieldW = cols * RIVER_F + 1;
        riverFieldH = rows * RIVER_F + 1;
        int rw = riverFieldW, rh = riverFieldH, n = rw * rh;
        buildRiverWidthField(cols, rows);
        float[] dist = new float[n];
        java.util.Arrays.fill(dist, 1e9f);
        int[] dc = {1, -1, 0, 0, 1, 1, -1, -1};
        int[] dr = {0, 0, 1, -1, 1, -1, 1, -1};
        int nCells = cols * rows;
        boolean hasDirs = world.riverFlowDir != null;
        int[] parent = new int[nCells];
        java.util.Arrays.fill(parent, -1);
        if (hasDirs) {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    if (world.terrainCell(c, r) != World.RIVER) continue;
                    int dir = world.riverFlowDirAt(c, r);
                    if (dir < 0) { hasDirs = false; break; }
                    int nc = c + RIVER_DIR_DC[dir], nr = r + RIVER_DIR_DR[dir];
                    if (nc >= 0 && nr >= 0 && nc < cols && nr < rows) parent[r * cols + c] = nr * cols + nc;
                }
                if (!hasDirs) break;
            }
        }
        if (hasDirs) {
            // 从每条河的源头沿排水树走到入海口，得到完整折线；再用 Chaikin 切角平滑成自然弯曲的河道
            int[] childCount = new int[nCells];
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int id = r * cols + c;
                    if (world.terrainCell(c, r) != World.RIVER) continue;
                    int p = parent[id];
                    if (p >= 0 && world.terrain[p % cols + (p / cols) * cols] == World.RIVER) childCount[p]++;
                }
            }
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int startId = r * cols + c;
                    if (world.terrainCell(c, r) != World.RIVER) continue;
                    if (childCount[startId] != 0) continue;
                    java.util.ArrayList<float[]> pts = new java.util.ArrayList<float[]>();
                    pts.add(new float[]{c + 0.5f, r + 0.5f});
                    int cur = startId;
                    int guard = 0;
                    while (guard++ < 600) {
                        int p = parent[cur];
                        if (p < 0) break;
                        int pc = p % cols, pr = p / cols;
                        if (world.terrainCell(pc, pr) == World.RIVER) {
                            pts.add(new float[]{pc + 0.5f, pr + 0.5f});
                            cur = p;
                            continue;
                        }
                        // 入海口/入湖口：延伸到相邻海/湖格中心，和海水连成一体
                        if (isSeaCell(world.terrainCell(pc, pr))) {
                            pts.add(new float[]{pc + 0.5f, pr + 0.5f});
                        }
                        break;
                    }
                    if (pts.size() < 2) continue;
                    // Chaikin 两次切角，消除格状折线，形成圆滑连续的河道曲线
                    for (int it = 0; it < 2; it++) {
                        java.util.ArrayList<float[]> next = new java.util.ArrayList<float[]>();
                        next.add(pts.get(0));
                        for (int i = 0; i < pts.size() - 1; i++) {
                            float[] a = pts.get(i), b = pts.get(i + 1);
                            next.add(new float[]{a[0] * 0.75f + b[0] * 0.25f, a[1] * 0.75f + b[1] * 0.25f});
                            next.add(new float[]{a[0] * 0.25f + b[0] * 0.75f, a[1] * 0.25f + b[1] * 0.75f});
                        }
                        next.add(pts.get(pts.size() - 1));
                        pts = next;
                    }
                    for (int i = 0; i < pts.size() - 1; i++) {
                        float[] a = pts.get(i), b = pts.get(i + 1);
                        drawRiverSegment(dist, rw, rh, a[0], a[1], b[0], b[1]);
                    }
                }
            }
        }
        // 旧存档没有流向数据时退化为连接相邻河道格（仍保持连续）
        if (!hasDirs) {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    if (world.terrainCell(c, r) != World.RIVER) continue;
                    float cx = c + 0.5f, cy = r + 0.5f;
                    for (int k = 0; k < 8; k++) {
                        int nc = c + dc[k], nr = r + dr[k];
                        if (!isRiverCell(nc, nr)) continue;
                        if (nr * cols + nc < r * cols + c) continue;
                        drawRiverSegment(dist, rw, rh, cx, cy, nc + 0.5f, nr + 0.5f);
                    }
                    int dir = world.riverFlowDirAt(c, r);
                    if (dir >= 0) {
                        int nc = c + RIVER_DIR_DC[dir], nr = r + RIVER_DIR_DR[dir];
                        if (nc >= 0 && nr >= 0 && nc < cols && nr < rows
                                && isSeaCell(world.terrainCell(nc, nr))) {
                            drawRiverSegment(dist, rw, rh, cx, cy, nc + 0.5f, nr + 0.5f);
                        }
                    }
                }
            }
        }
        // chamfer 3-4 距离变换（两遍扫描）
        final float D1 = 1f, D2 = 1.41421356f;
        for (int y = 0; y < rh; y++) {
            for (int x = 0; x < rw; x++) {
                int i = y * rw + x;
                float v = dist[i];
                if (x > 0 && dist[i - 1] + D1 < v) v = dist[i - 1] + D1;
                if (y > 0 && dist[i - rw] + D1 < v) v = dist[i - rw] + D1;
                if (x > 0 && y > 0 && dist[i - rw - 1] + D2 < v) v = dist[i - rw - 1] + D2;
                if (x + 1 < rw && y > 0 && dist[i - rw + 1] + D2 < v) v = dist[i - rw + 1] + D2;
                dist[i] = v;
            }
        }
        for (int y = rh - 1; y >= 0; y--) {
            for (int x = rw - 1; x >= 0; x--) {
                int i = y * rw + x;
                float v = dist[i];
                if (x + 1 < rw && dist[i + 1] + D1 < v) v = dist[i + 1] + D1;
                if (y + 1 < rh && dist[i + rw] + D1 < v) v = dist[i + rw] + D1;
                if (x + 1 < rw && y + 1 < rh && dist[i + rw + 1] + D2 < v) v = dist[i + rw + 1] + D2;
                if (x > 0 && y + 1 < rh && dist[i + rw - 1] + D2 < v) v = dist[i + rw - 1] + D2;
                dist[i] = v;
            }
        }
        riverField = new byte[n];
        for (int i = 0; i < n; i++) {
            float tiles = dist[i] / RIVER_F;
            riverField[i] = (byte) clampInt((int) (tiles / 1.2f * 255f), 0, 255);
        }
    }

    private void buildRiverWidthField(int cols, int rows) {
        int n = cols * rows;
        float[] w = new float[n];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (world.terrainCell(c, r) == World.RIVER) {
                    w[r * cols + c] = world.hasRiverWidth() ? world.riverHalfWidthAt(c, r) : 0.30f;
                }
            }
        }
        // 半径 2 格的最大值扩张：河道两边的岸和溢出水域也能取到最近的河宽
        float[] tmp = new float[n];
        for (int pass = 0; pass < 2; pass++) {
            System.arraycopy(w, 0, tmp, 0, n);
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    float mx = w[r * cols + c];
                    for (int dr = -1; dr <= 1; dr++) {
                        for (int dc = -1; dc <= 1; dc++) {
                            int nr = r + dr, nc = c + dc;
                            if (nr < 0 || nc < 0 || nr >= rows || nc >= cols) continue;
                            float v = w[nr * cols + nc];
                            if (v > mx) mx = v;
                        }
                    }
                    tmp[r * cols + c] = mx;
                }
            }
            float[] sw = w; w = tmp; tmp = sw;
        }
        riverWidthField = new byte[n];
        for (int i = 0; i < n; i++) {
            riverWidthField[i] = (byte) clampInt(Math.round(w[i] * 100f), 0, 255);
        }
    }

    private float sampleRiverHalfWidth(float u, float v) {
        if (riverWidthField == null) return 0.30f;
        int cols = world.cols, rows = world.rows;
        float sx = u - 0.5f, sy = v - 0.5f;
        int x0 = (int) Math.floor(sx), y0 = (int) Math.floor(sy);
        float tx = sx - x0, ty = sy - y0;
        if (x0 < 0) { x0 = 0; tx = 0f; }
        if (y0 < 0) { y0 = 0; ty = 0f; }
        if (x0 >= cols - 1) { x0 = cols - 2; tx = 1f; }
        if (y0 >= rows - 1) { y0 = rows - 2; ty = 1f; }
        int idx = y0 * cols + x0;
        float v00 = riverWidthField[idx] & 255, v10 = riverWidthField[idx + 1] & 255;
        float v01 = riverWidthField[idx + cols] & 255, v11 = riverWidthField[idx + cols + 1] & 255;
        float top = v00 + (v10 - v00) * tx;
        float bot = v01 + (v11 - v01) * tx;
        return (top + (bot - top) * ty) / 100f;
    }

    private void buildOverview(int[] depth) {
        minimapBmp = Bitmap.createBitmap(world.cols, world.rows, Bitmap.Config.ARGB_8888);
        overviewBmp = Bitmap.createBitmap(world.cols * OVERVIEW_PX, world.rows * OVERVIEW_PX, Bitmap.Config.RGB_565);
        Canvas oc = new Canvas(overviewBmp);
        fillPaint.setShader(null);
        fillPaint.setStyle(Paint.Style.FILL);
        for (int r = 0; r < world.rows; r++) {
            for (int c = 0; c < world.cols; c++) {
                byte t = world.terrainCell(c, r);
                int base = World.terrainColor(t);
                minimapBmp.setPixel(c, r, base);
                if (isSeaCell(t)) {
                    float n = hash01(c * 7 + 3, r * 13 + 5);
                    base = seaColor(depth[r * world.cols + c], n);
                }
                float f = 0.94f + hash01(c * 7 + 3, r * 13 + 5) * 0.12f;
                if (t == World.ROCK) {
                    boolean up = r > 0 && world.terrainCell(c, r - 1) == World.ROCK;
                    boolean down = r + 1 < world.rows && world.terrainCell(c, r + 1) == World.ROCK;
                    if (!up) f += 0.14f;
                    if (down) f -= 0.06f;
                }
                int rr = clampInt((int) (((base >> 16) & 255) * f), 0, 255);
                int gg = clampInt((int) (((base >> 8) & 255) * f), 0, 255);
                int bb = clampInt((int) ((base & 255) * f), 0, 255);
                fillPaint.setColor(0xFF000000 | (rr << 16) | (gg << 8) | bb);
                oc.drawRect(c * OVERVIEW_PX, r * OVERVIEW_PX,
                        (c + 1) * OVERVIEW_PX, (r + 1) * OVERVIEW_PX, fillPaint);
            }
        }
    }

    private void buildLowSprites() {
        lowSprites.clear();
        for (String n : new ArrayList<String>(sprites.keySet())) {
            if (!(n.startsWith("tile_") || n.startsWith("mnt_"))) continue;
            Bitmap b = sprites.get(n);
            if (b == null) continue;
            try {
                lowSprites.put("L_" + n, Bitmap.createScaledBitmap(b, LOW_TILE_PX, LOW_TILE_PX, true));
            } catch (Throwable ignored) {}
        }
    }

    private void buildSeaShaders() {
        seaShaderA = new BitmapShader[8];
        seaShaderB = new BitmapShader[8];
        for (int f = 0; f < 8; f++) {
            Bitmap b = sprites.get("sea_wave_" + f);
            if (b == null) continue;
            seaShaderA[f] = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            seaShaderB[f] = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        }
    }

    private float sampleLandField(float fx, float fy) {
        if (landField == null) return 0f;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
        float tx = fx - x0, ty = fy - y0;
        if (x0 < 0) { x0 = 0; tx = 0f; }
        if (y0 < 0) { y0 = 0; ty = 0f; }
        if (x0 >= fieldW - 1) { x0 = fieldW - 2; tx = 1f; }
        if (y0 >= fieldH - 1) { y0 = fieldH - 2; ty = 1f; }
        int idx = y0 * fieldW + x0;
        int v00 = landField[idx] & 255, v10 = landField[idx + 1] & 255;
        int v01 = landField[idx + fieldW] & 255, v11 = landField[idx + fieldW + 1] & 255;
        float top = v00 + (v10 - v00) * tx;
        float bot = v01 + (v11 - v01) * tx;
        return (top + (bot - top) * ty) / 255f;
    }

    private int sampleFieldColor(float fx, float fy) {
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
        float tx = fx - x0, ty = fy - y0;
        if (x0 < 0) { x0 = 0; tx = 0f; }
        if (y0 < 0) { y0 = 0; ty = 0f; }
        if (x0 >= fieldW - 1) { x0 = fieldW - 2; tx = 1f; }
        if (y0 >= fieldH - 1) { y0 = fieldH - 2; ty = 1f; }
        int i0 = y0 * fieldW + x0, i1 = i0 + 1, i2 = i0 + fieldW, i3 = i2 + 1;
        int c00 = fieldColor[i0], c10 = fieldColor[i1], c01 = fieldColor[i2], c11 = fieldColor[i3];
        int r = (int) (((c00 >> 16) & 255) * (1 - tx) * (1 - ty) + ((c10 >> 16) & 255) * tx * (1 - ty)
                + ((c01 >> 16) & 255) * (1 - tx) * ty + ((c11 >> 16) & 255) * tx * ty);
        int g = (int) (((c00 >> 8) & 255) * (1 - tx) * (1 - ty) + ((c10 >> 8) & 255) * tx * (1 - ty)
                + ((c01 >> 8) & 255) * (1 - tx) * ty + ((c11 >> 8) & 255) * tx * ty);
        int b = (int) ((c00 & 255) * (1 - tx) * (1 - ty) + (c10 & 255) * tx * (1 - ty)
                + (c01 & 255) * (1 - tx) * ty + (c11 & 255) * tx * ty);
        return (clampInt(r, 0, 255) << 16) | (clampInt(g, 0, 255) << 8) | clampInt(b, 0, 255);
    }

    private static long chunkKey(int cx, int cy) { return (((long) cx) << 32) ^ (cy & 0xFFFFFFFFL); }

    private boolean isRockCell(int c, int r) {
        if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) return false;
        return world.terrainCell(c, r) == World.ROCK;
    }

    private boolean isRiverCell(int c, int r) {
        if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) return false;
        return world.terrainCell(c, r) == World.RIVER;
    }

    private int riverMask(int c, int r) {
        int m = 0;
        if (isRiverCell(c, r - 1)) m |= 1;
        if (isRiverCell(c + 1, r - 1)) m |= 2;
        if (isRiverCell(c + 1, r)) m |= 4;
        if (isRiverCell(c + 1, r + 1)) m |= 8;
        if (isRiverCell(c, r + 1)) m |= 16;
        if (isRiverCell(c - 1, r + 1)) m |= 32;
        if (isRiverCell(c - 1, r)) m |= 64;
        if (isRiverCell(c - 1, r - 1)) m |= 128;
        return m;
    }

    private String tileName(byte t, int variant) {
        String base; int mod;
        switch (t) {
            case World.DEEP: base = "deep"; mod = 2; break;
            case World.OCEAN: base = "ocean"; mod = 2; break;
            case World.SHALLOW: base = "shallow"; mod = 2; break;
            case World.RIVER: base = "river"; mod = 2; break;
            case World.BEACH: base = "beach"; mod = 2; break;
            case World.FOREST: base = "forest"; mod = 2; break;
            case World.ROCK: base = "rock"; mod = 4; break;
            case World.BRIDGE: base = "bridge"; mod = 2; break;
            default: base = "grass"; mod = 5; break;
        }
        int idx = Math.abs(variant) % mod;
        String nm = "tile_" + base + "_hi_" + idx;
        if (sprites.get(nm) != null) return nm;
        nm = "tile_" + base + "_" + (idx % (base.equals("grass") ? 5 : (base.equals("rock") ? 4 : 2)));
        if (sprites.get(nm) != null) return nm;
        return "tile_grass_0";
    }

    private String rockGroundName(int c, int r) {
        int[] cnt = new int[3];
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dc == 0 && dr == 0) continue;
                byte t = world.terrainCell(c + dc, r + dr);
                if (t == World.GRASS) cnt[0]++;
                else if (t == World.FOREST) cnt[1]++;
                else if (t == World.BEACH) cnt[2]++;
            }
        }
        int best = 0;
        for (int k = 1; k < 3; k++) if (cnt[k] > cnt[best]) best = k;
        int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
        if (best == 1) return tileName(World.FOREST, v);
        if (best == 2) return tileName(World.BEACH, v);
        return tileName(World.GRASS, v);
    }

    private String riverGroundName(int c, int r) {
        int[] cnt = new int[3];
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dc == 0 && dr == 0) continue;
                byte t = world.terrainCell(c + dc, r + dr);
                if (t == World.GRASS) cnt[0]++;
                else if (t == World.FOREST) cnt[1]++;
                else if (t == World.BEACH) cnt[2]++;
            }
        }
        int best = 0;
        for (int k = 1; k < 3; k++) if (cnt[k] > cnt[best]) best = k;
        int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
        if (best == 1) return tileName(World.FOREST, v);
        if (best == 2) return tileName(World.BEACH, v);
        return tileName(World.GRASS, v);
    }

    private String rockAutotileName(int c, int r, int variant) {
        int mask = 0;
        if (isRockCell(c, r - 1)) mask |= 1;
        if (isRockCell(c + 1, r)) mask |= 2;
        if (isRockCell(c, r + 1)) mask |= 4;
        if (isRockCell(c - 1, r)) mask |= 8;
        String nm = "mnt_" + mask + "_" + (Math.abs(variant) & 3);
        if (sprites.get(nm) == null) nm = "mnt_" + mask + "_0";
        if (sprites.get(nm) == null) nm = tileName(World.FOREST, variant);
        return nm;
    }

    private String roadName(byte t, int c, int r) {
        String nm = t == World.BRIDGE ? "tile_bridge_hi_" : "tile_dirt_hi_";
        nm += ((c + r) & 1);
        if (sprites.get(nm) == null) {
            nm = t == World.BRIDGE ? "tile_bridge_" + ((c + r) & 1) : "tile_dirt_" + ((c + r) & 1);
        }
        return nm;
    }

    private void drawTile(Canvas canvas, String name, float x, float y, int tp, boolean low) {
        Bitmap b = null;
        if (low) b = lowSprites.get("L_" + name);
        if (b == null) b = sprites.get(name);
        if (b == null) return;
        dstRect.set(x, y, x + tp, y + tp);
        Paint p = (low && lowSprites.get("L_" + name) != null) ? pix : ((tp == BG_TILE_PX) ? pix : filteredPix);
        canvas.drawBitmap(b, null, dstRect, p);
    }

    /** 按 LOD 生成一块底图（8x8@48px 或 32x32@12px）；海域整块跳过，陆地块带透明海岸。 */
    private Bitmap buildChunkBitmap(int cx, int cy, int tiles, int tp, boolean low, LinkedHashMap<Long, Bitmap> cache) {
        long key = chunkKey(cx, cy);
        Bitmap cached = cache.get(key);
        if (cached != null) return cached == emptyChunk ? null : cached;
        int c0 = cx * tiles, r0 = cy * tiles;
        boolean hasOcean = false, hasLand = false;
        boolean expOcean = false, expLand = false, expRiver = false;
        for (int dr = -1; dr <= tiles; dr++) {
            for (int dc = -1; dc <= tiles; dc++) {
                int c = c0 + dc, r = r0 + dr;
                boolean insideChunk = dc >= 0 && dc < tiles && dr >= 0 && dr < tiles;
                if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) {
                    expOcean = true;
                    continue;
                }
                byte t = world.terrainCell(c, r);
                boolean sea = isSeaCell(t);
                if (sea) expOcean = true; else expLand = true;
                if (t == World.RIVER) expRiver = true;
                if (insideChunk) {
                    if (sea) hasOcean = true; else hasLand = true;
                }
            }
        }
        if (!hasLand && !expLand) {
            cache.put(key, emptyChunk);
            return null;
        }
        boolean coastal = expOcean && expLand;
        boolean needField = coastal || expRiver;
        int pxSize = tiles * tp;
        Bitmap bmp = Bitmap.createBitmap(pxSize, pxSize, coastal ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(bmp);
        // 第一遍：地面（含河道处的草地/森林/沙滩底），路面/桥稍后再盖在河道之上
        for (int dr = 0; dr < tiles; dr++) {
            for (int dc = 0; dc < tiles; dc++) {
                int c = c0 + dc, r = r0 + dr;
                if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) continue;
                byte t = world.terrainCell(c, r);
                if (isSeaCell(t)) continue;
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
                String name;
                if (t == World.RIVER) {
                    name = riverGroundName(c, r);
                } else if (t == World.ROCK) {
                    if (world.hasMountainRanges()) name = rockGroundName(c, r);
                    else name = rockAutotileName(c, r, (int) (hash01(c * 13 + 7, r * 17 + 3) * 100f));
                } else {
                    name = tileName(t, v);
                }
                drawTile(canvas, name, dc * tp, dr * tp, tp, low);
            }
        }
        // 第二遍：平滑海岸线 + 平滑河道（真实弯曲河道、沙滩/泥岸与浅色岸边）
        if (needField && landField != null) smoothTerrainStrip(bmp, pxSize, c0, r0, tiles, tiles, tp, 0);
        // 第三遍：土路/桥盖在最上面
        if (game != null) {
            for (int dr = 0; dr < tiles; dr++) {
                for (int dc = 0; dc < tiles; dc++) {
                    int c = c0 + dc, r = r0 + dr;
                    if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) continue;
                    byte t = world.terrainCell(c, r);
                    if (isSeaCell(t)) continue;
                    if (!game.onRoadCell((c + 0.5f) * World.TILE, (r + 0.5f) * World.TILE)) continue;
                    drawTile(canvas, roadName(t, c, r), dc * tp, dr * tp, tp, low);
                }
            }
        }
        cache.put(key, bmp);
        return bmp;
    }

    /** 返回离最近河道中心线的距离（单位：格） */
    private float sampleRiverDist(float fx, float fy) {
        if (riverField == null) return 9f;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
        float tx = fx - x0, ty = fy - y0;
        if (x0 < 0) { x0 = 0; tx = 0f; }
        if (y0 < 0) { y0 = 0; ty = 0f; }
        if (x0 >= riverFieldW - 1) { x0 = riverFieldW - 2; tx = 1f; }
        if (y0 >= riverFieldH - 1) { y0 = riverFieldH - 2; ty = 1f; }
        int idx = y0 * riverFieldW + x0;
        int v00 = riverField[idx] & 255, v10 = riverField[idx + 1] & 255;
        int v01 = riverField[idx + riverFieldW] & 255, v11 = riverField[idx + riverFieldW + 1] & 255;
        float top = v00 + (v10 - v00) * tx;
        float bot = v01 + (v11 - v01) * tx;
        float d = (top + (bot - top) * ty) / 255f * 1.2f;
        return d;
    }

    private int riverWaterColor(float u, float v) {
        if (riverWaterPx == null || riverWaterW <= 0) return 0x3E8E9A;
        int tx = (int) (u * World.TILE * 2f) % riverWaterW;
        int ty = (int) (v * World.TILE * 2f) % riverWaterH;
        if (tx < 0) tx += riverWaterW;
        if (ty < 0) ty += riverWaterH;
        return riverWaterPx[ty * riverWaterW + tx] & 0xFFFFFF;
    }

    private static int blendOverPx(int base, int rgb, int alpha) {
        if (alpha <= 0) return base;
        if (alpha >= 255) return 0xFF000000 | (rgb & 0xFFFFFF);
        int ba = (base >>> 24) & 255;
        if (ba == 0) return (alpha << 24) | (rgb & 0xFFFFFF);
        float a = alpha / 255f;
        float outA = a + (ba / 255f) * (1f - a);
        float br = (base >> 16) & 255, bg = (base >> 8) & 255, bb = base & 255;
        float tr = (rgb >> 16) & 255, tg = (rgb >> 8) & 255, tb = rgb & 255;
        float r = (tr * a + br * (ba / 255f) * (1f - a)) / Math.max(outA, 1e-5f);
        float g = (tg * a + bg * (ba / 255f) * (1f - a)) / Math.max(outA, 1e-5f);
        float b = (tb * a + bb * (ba / 255f) * (1f - a)) / Math.max(outA, 1e-5f);
        return (clampInt((int) (outA * 255f), 0, 255) << 24)
                | (clampInt((int) r, 0, 255) << 16) | (clampInt((int) g, 0, 255) << 8) | clampInt((int) b, 0, 255);
    }

    /** 用平滑陆地场/河道场把海岸线和河道变成自然曲线：沙滩过渡、岸边浪花、弯曲河道与河岸。
     *  pxW 为缓冲区整行宽，cols/rows 为本带覆盖的瓦片数，topPx 为写入位图的像素 Y 偏移。 */
    private void smoothTerrainStrip(Bitmap bmp, int pxW, int c0, int r0, int cols, int rows, int tp, int topPx) {
        int pxH = rows * tp;
        int[] px = new int[pxW * pxH];
        bmp.getPixels(px, 0, pxW, 0, topPx, pxW, pxH);
        final float BANK_MARGIN = 0.20f; // 泥岸宽度（格）
        for (int dr = 0; dr < rows; dr++) {
            for (int dc = 0; dc < cols; dc++) {
                int c = c0 + dc, r = r0 + dr;
                if (c < 0 || r < 0 || c >= world.cols || r >= world.rows) continue;
                boolean sea = isSeaCell(world.terrainCell(c, r));
                boolean nearCoast = false, nearRiver = false;
                for (int rr = -2; rr <= 2 && (!nearCoast || !nearRiver); rr++) {
                    for (int cc = -2; cc <= 2; cc++) {
                        int nc = c + cc, nr = r + rr;
                        if (nc < 0 || nr < 0 || nc >= world.cols || nr >= world.rows) continue;
                        byte nt = world.terrainCell(nc, nr);
                        if (isSeaCell(nt) != sea) nearCoast = true;
                        if (nt == World.RIVER) nearRiver = true;
                    }
                }
                if (!nearCoast && !nearRiver) continue;
                int baseX = dc * tp, baseY = dr * tp;
                for (int yy = 0; yy < tp; yy++) {
                    float v = r + (yy + 0.5f) / tp;
                    float fy = v * FIELD_STEP;
                    int rowBase = (baseY + yy) * pxW + baseX;
                    for (int xx = 0; xx < tp; xx++) {
                        float u = c + (xx + 0.5f) / tp;
                        float fx = u * FIELD_STEP;
                        int idx = rowBase + xx;
                        if (nearCoast) {
                            float f = sampleLandField(fx, fy);
                            if (f >= 0.5f) {
                                int base = px[idx];
                                if ((base >>> 24) == 0) {
                                    px[idx] = 0xFF000000 | sampleFieldColor(fx, fy);
                                } else if (f < 0.9f) {
                                    float em = 1f - smooth01((f - 0.70f) / 0.20f);
                                    if (em > 0f) {
                                        int ec = sampleFieldColor(fx, fy);
                                        int br = (base >> 16) & 255, bg = (base >> 8) & 255, bb = base & 255;
                                        int er = (ec >> 16) & 255, eg = (ec >> 8) & 255, eb = ec & 255;
                                        int rr = clampInt((int) (br + (er - br) * em), 0, 255);
                                        int gg = clampInt((int) (bg + (eg - bg) * em), 0, 255);
                                        int bb2 = clampInt((int) (bb + (eb - bb) * em), 0, 255);
                                        px[idx] = 0xFF000000 | (rr << 16) | (gg << 8) | bb2;
                                    }
                                }
                            } else if (f >= 0.36f) {
                                float t = (f - 0.36f) / 0.14f;
                                float noise = hash01(c * 31 + dc * 17 + xx * 7, r * 37 + dr * 11 + yy * 13);
                                float alpha = t * (0.55f + 0.40f * noise);
                                int a = (int) (clamp(alpha, 0f, 0.9f) * 255f);
                                px[idx] = (a << 24) | 0xE9F6F5;
                            } else {
                                px[idx] = 0;
                            }
                        }
                        if (nearRiver) {
                            float rd = sampleRiverDist(u * RIVER_F, v * RIVER_F);
                            float halfW = sampleRiverHalfWidth(u, v);
                            // 只在不透明的陆地像素上画河道/河岸；海边透明/浪花像素不再拖着一条河岸进海
                            if (halfW > 0.02f && ((px[idx] >>> 24) & 255) > 250) {
                                float bankW = halfW + BANK_MARGIN;
                                if (rd < halfW) {
                                    int tex = riverWaterColor(u, v);
                                    float edge = smooth01((halfW - rd) / 0.10f);
                                    int wr = clampInt((int) (((tex >> 16) & 255) * (0.70f + 0.30f * edge)), 0, 255);
                                    int wg = clampInt((int) (((tex >> 8) & 255) * (0.74f + 0.26f * edge)), 0, 255);
                                    int wb = clampInt((int) ((tex & 255) * (0.78f + 0.22f * edge)), 0, 255);
                                    int wa = clampInt((int) (smooth01((halfW - rd) / 0.03f) * 255f), 0, 255);
                                    px[idx] = blendOverPx(px[idx], 0xFF000000 | (wr << 16) | (wg << 8) | wb, wa);
                                } else if (rd < bankW) {
                                    float bt = smooth01((bankW - rd) / (bankW - halfW));
                                    int ba = clampInt((int) (bt * 0.88f * 255f), 0, 255);
                                    float n = hash01(c * 13 + dc * 5 + xx * 3, r * 29 + dr * 7 + yy * 11);
                                    int bc = ((int) (96 + n * 26) << 16) | ((int) (82 + n * 22) << 8) | (int) (56 + n * 16);
                                    px[idx] = blendOverPx(px[idx], 0xFF000000 | bc, ba);
                                }
                            }
                        }
                    }
                }
            }
        }
        bmp.setPixels(px, 0, pxW, 0, topPx, pxW, pxH);
    }

    /** 一次性把整张地图渲染成 12px/格的透明海面陆地层，中等缩放时直接整图缩放绘制。 */
    private void buildMidMap() {
        if (world == null) return;
        int cols = world.cols, rows = world.rows;
        int w = cols * LOW_TILE_PX, h = rows * LOW_TILE_PX;
        midMapBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(midMapBmp);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                byte t = world.terrainCell(c, r);
                if (isSeaCell(t)) continue;
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
                String name;
                if (t == World.RIVER) name = riverGroundName(c, r);
                else if (t == World.ROCK) {
                    if (world.hasMountainRanges()) name = rockGroundName(c, r);
                    else name = rockAutotileName(c, r, (int) (hash01(c * 13 + 7, r * 17 + 3) * 100f));
                } else name = tileName(t, v);
                drawTile(canvas, name, c * LOW_TILE_PX, r * LOW_TILE_PX, LOW_TILE_PX, true);
            }
        }
        int STRIP = 32;
        for (int r0 = 0; r0 < rows; r0 += STRIP) {
            int stripRows = Math.min(STRIP, rows - r0);
            smoothTerrainStrip(midMapBmp, w, 0, r0, cols, stripRows, LOW_TILE_PX, r0 * LOW_TILE_PX);
        }
    }

    private Bitmap chunkBitmap(int cx, int cy) {
        return buildChunkBitmap(cx, cy, CHUNK_TILES, BG_TILE_PX, false, chunkCache);
    }

    private void paintRoadTile(int c, int r) {
        if (world == null) return;
        byte ter = world.terrainCell(c, r);
        boolean hasRoad = game != null && game.onRoadCell((c + 0.5f) * World.TILE, (r + 0.5f) * World.TILE);
        int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
        String name;
        if (hasRoad) name = roadName(ter, c, r);
        else if (ter == World.ROCK) {
            if (world.hasMountainRanges()) name = rockGroundName(c, r);
            else name = rockAutotileName(c, r, (int) (hash01(c * 13 + 7, r * 17 + 3) * 100f));
        } else if (ter == World.RIVER) name = riverGroundName(c, r);
        else name = tileName(ter, v);
        if (sprites.get(name) == null) return;
        int cc = c / CHUNK_TILES, cr = r / CHUNK_TILES;
        Bitmap chunk = chunkCache.get(chunkKey(cc, cr));
        if (chunk != null && chunk != emptyChunk) {
            Canvas canvas = new Canvas(chunk);
            int lc = c - cc * CHUNK_TILES;
            int lr = r - cr * CHUNK_TILES;
            float lx = lc * BG_TILE_PX, ly = lr * BG_TILE_PX;
            if (isSeaCell(ter)) {
                // 路面不能出现在海里；正常不会走到这里
            } else {
                drawTile(canvas, name, lx, ly, BG_TILE_PX, false);
            }
        }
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
        // 开始界面背景：一张离线预渲染的大图（夜空/极光/星月/层叠山脉/海面/城镇/僵尸/营火）
        Bitmap bg = sprites.get("start_bg");
        if (bg != null) {
            float sc = Math.max(viewW / (float) bg.getWidth(), viewH / (float) bg.getHeight());
            float w = bg.getWidth() * sc, h = bg.getHeight() * sc;
            float left = (viewW - w) * 0.5f, top = (viewH - h) * 0.5f;
            dstRect.set(left, top, left + w, top + h);
            c.drawBitmap(bg, null, dstRect, pix);
        } else {
            c.drawColor(0xFF07121C);
        }
        // 轻量动态氛围：雾和火星，用预渲染的可平铺贴图滚动，不再逐帧画大量几何
        drawTiledOverlay(c, "fx_fog", timeSec * 9f, timeSec * 4f, dp(210f), 85);
        drawTiledOverlay(c, "fx_ember", timeSec * 6f, -timeSec * 16f, dp(170f), 150);
        // 标题
        float cx = viewW * 0.5f;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(boldFace);
        textPaint.setShadowLayer(dp(4f), 0f, dp(4f), 0xDD000000);
        textPaint.setTextSize(dp(Math.min(46f, viewW * 0.052f)));
        textPaint.setColor(0xFFFFD76A);
        c.drawText("僵尸与帝国", cx, viewH * 0.25f, textPaint);
        strokePaint.setColor(0x99FFD76A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawLine(cx - dp(120f), viewH * 0.29f, cx - dp(16f), viewH * 0.29f, strokePaint);
        c.drawLine(cx + dp(16f), viewH * 0.29f, cx + dp(120f), viewH * 0.29f, strokePaint);
        fillPaint.setColor(0xFFFFD76A);
        c.drawCircle(cx, viewH * 0.29f, dp(2.2f), fillPaint);
        textPaint.setShadowLayer(dp(1.6f), 0f, dp(1.6f), 0xAA000000);
        textPaint.setTextSize(dp(12f));
        textPaint.setColor(0xFFD9E4EE);
        c.drawText("沙盒文明模拟 · 从旧石器到铁器 · 与僵尸争夺大陆", cx, viewH * 0.335f, textPaint);
        textPaint.clearShadowLayer();
        // 按钮
        float bw = dp(238), bh = dp(46), gap = dp(12);
        if (saveAvailable) {
            float top = viewH * 0.43f;
            startContinueRect.set(cx - bw * 0.5f, top, cx + bw * 0.5f, top + bh);
            startNewRect.set(cx - bw * 0.5f, top + bh + gap, cx + bw * 0.5f, top + 2 * bh + gap);
            drawStartButton(c, startContinueRect, "继续游戏", true);
            drawStartButton(c, startNewRect, "新的世界", false);
        } else {
            float top = viewH * 0.46f;
            startContinueRect.setEmpty();
            startNewRect.set(cx - bw * 0.5f, top, cx + bw * 0.5f, top + bh);
            drawStartButton(c, startNewRect, "开始游戏", true);
        }
    }

    private void drawStartButton(Canvas c, RectF r, String label, boolean primary) {
        Bitmap b = sprites.get(primary ? "ui_btn_gold" : "ui_btn_dark");
        if (b != null) {
            dstRect.set(r.left, r.top + dp(3f), r.right, r.bottom + dp(3f));
            fillPaint.setColor(0x66000000);
            c.drawRoundRect(dstRect, dp(14), dp(14), fillPaint);
            dstRect.set(r);
            c.drawBitmap(b, null, dstRect, pix);
        } else {
            fillPaint.setColor(primary ? 0xE62F4A3A : 0xB01B2B3A);
            c.drawRoundRect(r, dp(12), dp(12), fillPaint);
            strokePaint.setColor(primary ? 0xFFFFD76A : 0x88506A80);
            strokePaint.setStrokeWidth(dp(1.6f));
            c.drawRoundRect(r, dp(12), dp(12), strokePaint);
        }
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
        float tilePx = ppu * World.TILE;
        boolean overview = tilePx < FAR_TILE_PX;
        boolean mid = !overview && tilePx < DETAIL_MIN_TILE_PX;
        if (overview) {
            drawOverview(c);
        } else {
            drawSeaBase(c);
            drawAnimatedWater(c);
            if (mid) {
                drawMidMap(c);
            } else {
                float bgPxPerWorld = (float) BG_TILE_PX / World.TILE;
                float bgScale = ppu / bgPxPerWorld;
                c.save();
                c.translate(viewW * 0.5f - camX * ppu, viewH * 0.5f - camY * ppu);
                c.scale(bgScale, bgScale);
                float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
                float chunkWorld = CHUNK_TILES * World.TILE;
                int cc0 = Math.max(0, (int) Math.floor((camX - halfW) / chunkWorld));
                int cc1 = Math.min((world.cols - 1) / CHUNK_TILES, (int) Math.floor((camX + halfW) / chunkWorld));
                int cr0 = Math.max(0, (int) Math.floor((camY - halfH) / chunkWorld));
                int cr1 = Math.min((world.rows - 1) / CHUNK_TILES, (int) Math.floor((camY + halfH) / chunkWorld));
                for (int cy = cr0; cy <= cr1; cy++) {
                    for (int cx = cc0; cx <= cc1; cx++) {
                        Bitmap bmp = chunkBitmap(cx, cy);
                        if (bmp == null || bmp == emptyChunk) continue;
                        c.drawBitmap(bmp, cx * CHUNK_TILES * BG_TILE_PX, cy * CHUNK_TILES * BG_TILE_PX, chunkFilterPaint);
                    }
                }
                c.restore();
            }
            drawRiverFlow(c, tilePx);
        }
        drawMountainRanges(c);
        if (!overview) drawDecals(c);
        drawHexZone(c);
        drawEntities(c);
        drawShips(c);
        if (!overview) {
            drawProjectiles(c);
            drawParticles(c);
            drawFloatTexts(c);
        }
        c.restore();
    }

    private boolean isFarView() { return ppu * World.TILE < FAR_TILE_PX; }

    private void drawOverview(Canvas c) {
        if (overviewBmp == null) return;
        float bgPxPerWorld = (float) OVERVIEW_PX / World.TILE;
        float bgScale = ppu / bgPxPerWorld;
        c.save();
        c.translate(viewW * 0.5f - camX * ppu, viewH * 0.5f - camY * ppu);
        c.scale(bgScale, bgScale);
        dstRect.set(0f, 0f, worldW * bgPxPerWorld, worldH * bgPxPerWorld);
        c.drawBitmap(overviewBmp, null, dstRect, filteredPix);
        c.restore();
    }

    /** 中等缩放：整图预渲染 12px/格陆地层（透明海面），一次整图缩放绘制，缩放过程不重建分块。 */
    private void drawMidMap(Canvas c) {
        if (midMapBmp == null) return;
        float bgPxPerWorld = (float) LOW_TILE_PX / World.TILE;
        float bgScale = ppu / bgPxPerWorld;
        c.save();
        c.translate(viewW * 0.5f - camX * ppu, viewH * 0.5f - camY * ppu);
        c.scale(bgScale, bgScale);
        dstRect.set(0f, 0f, worldW * bgPxPerWorld, worldH * bgPxPerWorld);
        c.drawBitmap(midMapBmp, null, dstRect, filteredPix);
        c.restore();
    }

    /** 海面底层：平滑的水深渐变（近岸浅青绿→远海深蓝），整屏只画一次。 */
    private void drawSeaBase(Canvas c) {
        if (seaBaseBmp == null) return;
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        float left = clamp(camX - halfW, 0f, worldW);
        float right = clamp(camX + halfW, 0f, worldW);
        float top = clamp(camY - halfH, 0f, worldH);
        float bottom = clamp(camY + halfH, 0f, worldH);
        if (right <= left || bottom <= top) return;
        float pxPerWorld = (float) FIELD_STEP / World.TILE;
        int bw = seaBaseBmp.getWidth(), bh = seaBaseBmp.getHeight();
        int x0 = clampInt((int) Math.floor(left * pxPerWorld), 0, bw - 1);
        int y0 = clampInt((int) Math.floor(top * pxPerWorld), 0, bh - 1);
        int x1 = clampInt((int) Math.ceil(right * pxPerWorld), x0 + 1, bw);
        int y1 = clampInt((int) Math.ceil(bottom * pxPerWorld), y0 + 1, bh);
        srcRect.set(x0, y0, x1, y1);
        // 目标矩形与源矩形保持同一世界范围（用源像素边界反推，避免拉伸错位）
        float sx0w = x0 / pxPerWorld, sy0w = y0 / pxPerWorld;
        float sx1w = x1 / pxPerWorld, sy1w = y1 / pxPerWorld;
        dstRect.set(sx(sx0w), sy(sy0w), sx(sx1w), sy(sy1w));
        c.drawBitmap(seaBaseBmp, srcRect, dstRect, filteredPix);
    }

    /** 动态海面：8 帧 640px 无缝波浪大图，双层（旋转缩放+不同流向）滚动作底纹，避免重复斑点感。 */
    private void drawAnimatedWater(Canvas c) {
        if (seaShaderA == null) return;
        int frame = ((int) (timeSec * 7f)) & 7;
        if (seaShaderA[frame] == null) return;
        float sA = ppu * 0.5f;
        float driftAx = (timeSec * 4.2f) % 320f;
        float driftAy = (timeSec * 2.1f) % 320f;
        shaderMatrix.reset();
        shaderMatrix.setScale(sA, sA);
        shaderMatrix.postTranslate(viewW * 0.5f + (driftAx - camX) * ppu,
                viewH * 0.5f + (driftAy - camY) * ppu);
        seaShaderA[frame].setLocalMatrix(shaderMatrix);
        seaPaintA.setShader(seaShaderA[frame]);
        c.drawRect(0f, 0f, viewW, viewH, seaPaintA);

        int frame2 = (frame + 3) & 7;
        if (seaShaderB[frame2] != null) {
            float sB = ppu * 0.5f * 0.63f;
            float driftBx = ((-timeSec * 2.6f) % 508f + 508f) % 508f;
            float driftBy = (timeSec * 1.7f) % 508f;
            shaderMatrix.reset();
            shaderMatrix.setScale(sB, sB);
            shaderMatrix.postRotate(31f);
            shaderMatrix.postTranslate(viewW * 0.5f + (driftBx - camX) * ppu,
                    viewH * 0.5f + (driftBy - camY) * ppu);
            seaShaderB[frame2].setLocalMatrix(shaderMatrix);
            seaPaintB.setShader(seaShaderB[frame2]);
            c.drawRect(0f, 0f, viewW, viewH, seaPaintB);
        }
    }

    /** 预渲染大山脉贴图：按世界坐标画在分块之上，512x384 高清素材整张缩放，不拆格。 */
    private void drawMountainRanges(Canvas c) {
        if (world == null) return;
        int count = world.mountainRangeCount();
        if (count <= 0) return;
        float ww = MountainMasks.RANGE_W_TILES * World.TILE;
        float wh = MountainMasks.RANGE_H_TILES * World.TILE;
        for (int i = 0; i < count; i++) {
            int[] mr = world.mountainRange(i);
            float left = sx(mr[0] * World.TILE), top = sy(mr[1] * World.TILE);
            float right = sx(mr[0] * World.TILE + ww), bot = sy(mr[1] * World.TILE + wh);
            if (right < -8f || left > viewW + 8f || bot < -8f || top > viewH + 8f) continue;
            Bitmap b = sprites.get("mountain_range_hi_" + mr[2]);
            if (b == null) continue;
            if (mr[3] != 0) {
                c.save();
                c.translate(left, top);
                c.scale(-1f, 1f);
                dstRect.set(0f, 0f, right - left, bot - top);
                c.drawBitmap(b, null, dstRect, filteredPix);
                c.restore();
            } else {
                dstRect.set(left, top, right, bot);
                c.drawBitmap(b, null, dstRect, filteredPix);
            }
        }
    }

    private static final float[] RIVER_DIR_DEG = {0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f};
    private static final int[] RIVER_DIR_DC = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] RIVER_DIR_DR = {0, 1, 1, 1, 0, -1, -1, -1};

    private int guessedRiverDir(int c, int r) {
        int best = -1, bestD = Integer.MAX_VALUE;
        for (int k = 0; k < 8; k++) {
            int nc = c + RIVER_DIR_DC[k], nr = r + RIVER_DIR_DR[k];
            if (!isRiverCell(nc, nr)) continue;
            int d = world.coastDistanceCell(nc, nr);
            if (d < bestD) { bestD = d; best = k; }
        }
        if (best >= 0) return best;
        if (isRiverCell(c + 1, r)) return 0;
        if (isRiverCell(c, r + 1)) return 2;
        if (isRiverCell(c - 1, r)) return 4;
        return 6;
    }

    /** 河流动画：从 4x2 帧的 384px 流纹大图按格裁取，并按下游方向旋转，细密流纹顺着河道流动。 */
    private void drawRiverFlow(Canvas c, float tilePx) {
        if (tilePx < DETAIL_MIN_TILE_PX) return;
        Bitmap sheet = sprites.get("riverflow");
        if (sheet == null) return;
        int frame = ((int) (timeSec * 7f)) & 7;
        int fx0 = (frame % 4) * 384, fy0 = (frame / 4) * 384;
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        int c0 = Math.max(0, (int) Math.floor((camX - halfW) / World.TILE));
        int c1 = Math.min(world.cols - 1, (int) Math.floor((camX + halfW) / World.TILE));
        int r0 = Math.max(0, (int) Math.floor((camY - halfH) / World.TILE));
        int r1 = Math.min(world.rows - 1, (int) Math.floor((camY + halfH) / World.TILE));
        float halfLen = tilePx * 0.55f;
        for (int r = r0; r <= r1; r++) {
            for (int col = c0; col <= c1; col++) {
                if (!isRiverCell(col, r)) continue;
                int dir = world.riverFlowDirAt(col, r);
                if (dir < 0) dir = guessedRiverDir(col, r);
                float deg = RIVER_DIR_DEG[dir & 7];
                float halfWid = Math.max(2f, world.riverHalfWidthAt(col, r) * tilePx * 0.95f);
                int sx0 = (col & 7) * 48, sy0 = (r & 7) * 48;
                srcRect.set(fx0 + sx0, fy0 + sy0, fx0 + sx0 + 48, fy0 + sy0 + 48);
                float cx = sx((col + 0.5f) * World.TILE), cy = sy((r + 0.5f) * World.TILE);
                c.save();
                c.translate(cx, cy);
                if (deg != 0f) c.rotate(deg);
                dstRect.set(-halfLen, -halfWid, halfLen, halfWid);
                c.drawBitmap(sheet, srcRect, dstRect, flowPaint);
                c.restore();
            }
        }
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
            drawTiledOverlay(c, "fx_rain", timeSec * 58f, timeSec * (wk == Game.WEATHER_STORM ? 250f : 155f),
                    dp(150f), wk == Game.WEATHER_STORM ? 205 : 145);
            if (wk == Game.WEATHER_STORM) {
                int tick = (int) (timeSec * 1.6f);
                if (hash01(tick * 7 + 1, 53) < 0.32f) {
                    int a = (int) (40f + 60f * Math.abs(Math.sin(timeSec * 30f)));
                    fillPaint.setColor((a << 24) | 0xFFFFFFE0);
                    c.drawRect(0f, 0f, viewW, viewH, fillPaint);
                }
            }
        } else if (wk == Game.WEATHER_FOG) {
            fillPaint.setColor(0x30C8D2DA);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            drawTiledOverlay(c, "fx_fog", timeSec * 8f, timeSec * 3f, dp(220f), 125);
        } else if (wk == Game.WEATHER_WIND) {
            drawTiledOverlay(c, "fx_wind", timeSec * 85f, 0f, dp(180f), 145);
        }
        drawCrisisVisuals(c);
    }

    /** 把可平铺特效贴图铺满屏幕；滚动偏移由素材整体移动完成，不再每帧画大量线条/圆点 */
    private void drawTiledOverlay(Canvas c, String name, float ox, float oy, float tilePx, int alpha) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        int t = Math.max(1, (int) tilePx);
        int startX = (int) (-ox % t);
        if (startX > 0) startX -= t;
        int startY = (int) (-oy % t);
        if (startY > 0) startY -= t;
        iconPaint.setAlpha(alpha);
        for (int y = startY; y < viewH; y += t) {
            for (int x = startX; x < viewW; x += t) {
                dstRect.set(x, y, x + t, y + t);
                c.drawBitmap(b, null, dstRect, iconPaint);
            }
        }
        iconPaint.setAlpha(255);
    }

    private void drawFullscreenOverlay(Canvas c, String name, int alpha) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        iconPaint.setAlpha(alpha);
        dstRect.set(0f, 0f, viewW, viewH);
        c.drawBitmap(b, null, dstRect, iconPaint);
        iconPaint.setAlpha(255);
    }

    /** 四种危机各自的专属视觉特效（预渲染特效贴图叠加） */
    private void drawCrisisVisuals(Canvas c) {
        if (game == null || game.crisisKind == Game.CRISIS_NONE) return;
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 3.2f);
        if (game.crisisKind == Game.CRISIS_COLD) {
            fillPaint.setColor(0x241E5A8C);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            drawTiledOverlay(c, "fx_snow", timeSec * 19f, timeSec * 42f, dp(175f), 225);
            drawFullscreenOverlay(c, "fx_frost", (int) (120 + 80 * pulse));
        } else if (game.crisisKind == Game.CRISIS_FLOOD) {
            fillPaint.setColor(0x2A16354F);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            drawTiledOverlay(c, "fx_rain", timeSec * 70f, timeSec * 330f, dp(150f), 220);
            drawTiledOverlay(c, "fx_flood", timeSec * 12f, timeSec * 22f, dp(200f), 150);
            int rise = (int) (viewH * (0.045f + 0.018f * pulse));
            fillPaint.setColor(0x553B6A7A);
            c.drawRect(0f, viewH - rise, viewW, viewH, fillPaint);
        } else if (game.crisisKind == Game.CRISIS_DROUGHT) {
            fillPaint.setColor(0x2A8A5A16);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            drawTiledOverlay(c, "fx_heat", timeSec * 7f, timeSec * 3f, dp(180f), 190);
            drawTiledOverlay(c, "fx_crack", timeSec * 2f, timeSec * 2f, dp(210f), 90);
            fillPaint.setColor((int) (24 + 18 * pulse) << 24 | 0xFFE080);
            c.drawCircle(viewW * 0.82f, viewH * 0.16f, Math.min(viewW, viewH) * 0.20f, fillPaint);
        } else if (game.crisisKind == Game.CRISIS_HORDE) {
            fillPaint.setColor(((int) (18 + 28 * pulse) << 24) | 0xAA1010);
            c.drawRect(0f, 0f, viewW, viewH, fillPaint);
            drawFullscreenOverlay(c, "fx_horde", (int) (125 + 80 * pulse));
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
        boolean farLod = isFarView();
        for (int i = 0; i < game.portalCount; i++) {
            if (!inView(game.portalX[i], game.portalY[i], 100f)) continue;
            obtainItem(1, null, i, game.portalY[i]);
        }
        if (!farLod) {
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
        if (!farLod) {
            for (int i = 0; i < game.animals.size(); i++) {
                Game.Animal a = game.animals.get(i);
                if (!inView(a.x, a.y, 40f)) continue;
                obtainItem(5, a, a.type, a.y);
            }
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
                drawSpriteH(c, "graveyard", p.x, p.y, 70f, 1, spritePix);
                if (p.hitFlash > 0f) drawSpriteH(c, "graveyard", p.x, p.y, 70f, 1, flashPix);
                if (p.hp < p.maxHp - 0.01f) drawHealthBar(c, p.x, p.y - 78f, 30f, p.hp / p.maxHp);
            } else {
                // 骨塔（守卫）与骨图腾（升级）分工不同
                drawShadow(c, p.x, p.y, 22f);
                drawSpriteH(c, "zombie_totem", p.x, p.y, p.kind == Game.NEST_GUARD ? 46f : 40f, 1, spritePix);
                if (p.hitFlash > 0f) drawSpriteH(c, "zombie_totem", p.x, p.y, 42f, 1, flashPix);
                if (p.hp < p.maxHp - 0.01f) drawHealthBar(c, p.x, p.y - 48f, 22f, p.hp / p.maxHp);
            }
        }
        if (!any) {
            drawShadow(c, px, py, 68f);
            drawSpriteH(c, "graveyard", px, py, 70f, 1, spritePix);
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.2f + idx);
        fillPaint.setColor(((int) (16 + pulse * 22) << 24) | 0x9CFF6A);
        c.drawCircle(sx(px), sy(py - 22f), 30f * ppu * (0.9f + pulse * 0.15f), fillPaint);
    }

    private void drawDecor(Canvas c, Game.Decor d) {
        String name = DECOR_SPRITES[d.type];
        float h = Game.D_SPRITE_H[d.type];
        drawShadow(c, d.x, d.y, d.type == Game.D_TREE_BIG ? 36f : (d.type == Game.D_TREE_SMALL ? 26f : 18f));
        drawSpriteH(c, name, d.x, d.y, h, 1, spritePix);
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
            drawSpriteH(c, name, t.x + shake, t.y, h, 1, spritePix);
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
        drawSpriteH(c, name, b.x, b.y + offset, h, 1, spritePix);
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
        drawSpriteH(c, name, h.x + lunge, h.y, hWorld, (int) (h.facing < 0 ? -1 : 1), spritePix);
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
        drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), spritePix);
        if (z.hitFlash > 0f) drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), flashPix);
        if (z.hp < z.maxHp - 0.01f) drawHealthBar(c, z.x, z.y - hWorld - 4f, 20f, z.hp / z.maxHp);
        if (z.level >= 4 && !isFarView()) {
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
        drawSpriteH(c, name, a.x, a.y + bob, hWorld, (int) (a.facing < 0 ? -1 : 1), spritePix);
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
            drawSpriteH(c, "ship", s.x, s.y + bob, 64f, facing, spritePix);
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
                    + "高清离线素材 + 预渲染山脉/特效\n"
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
        Bitmap b = sprites.get("ui_btn_dark");
        if (b != null) {
            dstRect.set(r);
            c.drawBitmap(b, null, dstRect, pix);
        } else {
            fillPaint.setColor(bg);
            c.drawRoundRect(r, dp(8), dp(8), fillPaint);
        }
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
