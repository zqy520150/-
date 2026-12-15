package com.zqy.zombieempire;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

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
    private static final float MIN_ZOOM = 0.35f, MAX_ZOOM = 2.6f;
    private static final int BG_TILE_PX = 32;
    private float worldW = 1000f, worldH = 1000f;

    private Bitmap worldBg;
    private Canvas worldBgCanvas;
    private Bitmap minimapBmp;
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
    private final Typeface boldFace = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD);
    private final RectF dstRect = new RectF();
    private final Path hexPath = new Path();

    private boolean active = false, frameScheduled = false;
    private long lastFrameNs = 0;
    private float timeSec = 0f;

    // 触控区域
    private final RectF[] cardRects = {new RectF(), new RectF(), new RectF(), new RectF()};
    private boolean cardsVisible = false;
    private final RectF settingsBtnRect = new RectF();
    private final RectF rebuildRect = new RectF();
    private boolean rebuildVisible = false;
    private final RectF modeRect = new RectF();
    private final RectF expeditionRect = new RectF();
    private boolean expeditionVisible = false;
    private final RectF minimapRect = new RectF();
    private final RectF zoomInRect = new RectF();
    private final RectF zoomOutRect = new RectF();
    private final RectF homeRect = new RectF();
    private final RectF primaryRect = new RectF();
    private final RectF secondaryRect = new RectF();
    private boolean primaryVisible = false, secondaryVisible = false;
    // 设置/关于
    private boolean settingsOpen = false, aboutOpen = false;
    private final RectF setCheckRect = new RectF(), setAboutRect = new RectF(), setCloseRect = new RectF();
    private final RectF aboutCloseRect = new RectF();

    // 手势
    private int selectedCard = -1;
    private boolean mapDown = false, pressing = false, panning = false, gestureMoved = false, pinchActive = false;
    private float gestureDownX, gestureDownY, lastX, lastY;
    private float pinchStartDist = 1f, pinchStartZoom = 1f, pinchAnchorWX, pinchAnchorWY;
    private long pressStartNs = 0;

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
            "ranch", "hunter_lodge", "dock"};
    private static final String[] RUIN_SPRITES = {
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier",
            "ruin_ranch", "ruin_hunter_lodge", "ruin_dock"};
    private static final String[] DECOR_SPRITES = {"tree_big", "tree_small", "bush", "rock", "stump", "bones"};
    private static final String[] CARD_SPRITES = {"tower", "barracks", "house", "farm"};
    private static final int[] CARD_TYPES = {Game.TOWER, Game.BARRACKS, Game.HOUSE, Game.FARM};

    private static final String[] ALL_SPRITES = {
            "zombie_walker_v0_a", "zombie_walker_v0_b", "zombie_walker_v1_a", "zombie_walker_v1_b",
            "zombie_walker_v2_a", "zombie_walker_v2_b",
            "zombie_runner_v0_a", "zombie_runner_v0_b", "zombie_runner_v1_a", "zombie_runner_v1_b",
            "zombie_runner_v2_a", "zombie_runner_v2_b",
            "zombie_brute_v0", "zombie_brute_v1", "zombie_brute_v2",
            "zombie_spitter_v0", "zombie_spitter_v1", "zombie_spitter_v2",
            "corpse_human", "corpse_zombie",
            "townhall", "tower", "barracks", "house", "farm", "graveyard",
            "lumber_camp", "quarry", "barricade", "brazier", "hammer", "wood", "coin",
            "ranch", "hunter_lodge", "dock", "ship", "food", "seed", "berry_bush", "zombie_totem",
            "hunter_0_a", "hunter_0_b",
            "animal_deer", "animal_boar", "animal_rabbit", "animal_cow", "animal_sheep", "animal_chicken",
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier",
            "ruin_ranch", "ruin_hunter_lodge", "ruin_dock",
            "tree_big", "tree_small", "bush", "rock", "stump", "bones",
            "arrow", "acid_a", "acid_b", "flag", "blood_red", "blood_green", "smoke", "spark",
            "tile_grass_0", "tile_grass_1", "tile_grass_2", "tile_grass_3", "tile_grass_4",
            "tile_dirt_0", "tile_dirt_1", "tile_grave_0", "tile_grave_1",
            "tile_deep_0", "tile_deep_1", "tile_ocean_0", "tile_ocean_1",
            "tile_shallow_0", "tile_shallow_1", "tile_river_0", "tile_river_1",
            "tile_beach_0", "tile_beach_1", "tile_forest_0", "tile_forest_1",
            "tile_rock_0", "tile_rock_1", "tile_bridge_0", "tile_bridge_1"};

    private static final String[] HUMAN_SPRITES = buildHumanSpriteNames();
    private static String[] buildHumanSpriteNames() {
        String[] out = new String[16];
        for (int v = 0; v < 4; v++) {
            out[v * 4] = "villager_" + v + "_a";
            out[v * 4 + 1] = "villager_" + v + "_b";
            out[v * 4 + 2] = "soldier_" + v + "_a";
            out[v * 4 + 3] = "soldier_" + v + "_b";
        }
        return out;
    }

    private static final int C_TEXT = 0xFFF2F6FA;
    private static final int C_MUTED = 0xC0B7C5D3;
    private static final int C_GOLD = 0xFFFFD76A;
    private static final int C_BAD = 0xFFFF8A7E;
    private static final int C_WOOD = 0xFFE8D3A8;
    private static final int C_FOOD = 0xFFF2B57A;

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
            if (viewW > 0 && viewH > 0) layoutWorld();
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
        zoom = 0.95f;
        ppu = baseScale * zoom;
        long seed = System.nanoTime();
        world = new World(seed);
        game = new Game(world, seed ^ 0x9E3779B97F4A7C15L);
        worldW = world.width; worldH = world.height;
        selectedCard = -1; creativeMode = false; radialOpen = false; pressing = false;
        panning = false; mapDown = false; pinchActive = false;
        settingsOpen = false; aboutOpen = false;
        updateState = UPD_NONE; panelHidden = false;
        buildWorldBg();
        camX = game.townHallX; camY = game.townHallY;
        clampCamera();
        lastFrameNs = System.nanoTime();
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); active = true; lastFrameNs = System.nanoTime(); scheduleFrame();
    }
    @Override protected void onDetachedFromWindow() { active = false; super.onDetachedFromWindow(); }
    public void onAppPause() { active = false; }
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
        if (game == null) return;
        drainRoadEvents();
        if (!isGamePaused()) {
            game.update(dt);
            timeSec += dt;
            if (game.focusPending) {
                camX = game.focusX; camY = game.focusY;
                game.focusPending = false;
                clampCamera();
            }
        }
        if (pressing && !radialOpen && !pinchActive && now - pressStartNs > 330000000L) openRadial();
    }

    private boolean isGamePaused() {
        if (game == null) return true;
        if (updateState != UPD_NONE && !panelHidden) return true;
        if (radialOpen || settingsOpen || aboutOpen) return true;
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
            case World.ROCK: name = "tile_rock_" + (variant & 1); break;
            case World.BRIDGE: name = "tile_bridge_" + (variant & 1); break;
            default: name = "tile_grass_" + (Math.abs(variant) % 5); break;
        }
        Bitmap b = sprites.get(name);
        return b != null ? b : sprites.get("tile_grass_0");
    }

    private void buildWorldBg() {
        if (world == null) return;
        worldBg = Bitmap.createBitmap(world.cols * BG_TILE_PX, world.rows * BG_TILE_PX, Bitmap.Config.RGB_565);
        worldBgCanvas = new Canvas(worldBg);
        for (int r = 0; r < world.rows; r++) {
            for (int c = 0; c < world.cols; c++) {
                byte t = world.terrainCell(c, r);
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 100f);
                Bitmap b = tileBitmap(t, v);
                if (b == null) continue;
                dstRect.set(c * BG_TILE_PX, r * BG_TILE_PX, (c + 1) * BG_TILE_PX, (r + 1) * BG_TILE_PX);
                worldBgCanvas.drawBitmap(b, null, dstRect, pix);
            }
        }
        minimapBmp = Bitmap.createBitmap(world.cols, world.rows, Bitmap.Config.ARGB_8888);
        for (int r = 0; r < world.rows; r++) {
            for (int c = 0; c < world.cols; c++) {
                minimapBmp.setPixel(c, r, World.terrainColor(world.terrainCell(c, r)));
            }
        }
    }

    private void paintRoadTile(int c, int r) {
        if (worldBgCanvas == null || world == null) return;
        byte ter = world.terrainCell(c, r);
        String name = ter == World.BRIDGE ? ("tile_bridge_" + ((c + r) & 1)) : ("tile_dirt_" + ((c + r) & 1));
        Bitmap b = sprites.get(name);
        if (b == null) return;
        dstRect.set(c * BG_TILE_PX, r * BG_TILE_PX, (c + 1) * BG_TILE_PX, (r + 1) * BG_TILE_PX);
        worldBgCanvas.drawBitmap(b, null, dstRect, pix);
    }

    private void drainRoadEvents() {
        if (game == null || worldBgCanvas == null) return;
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
        if (worldBg == null) return;
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        if (halfW * 2f >= worldW) camX = worldW * 0.5f;
        else camX = clamp(camX, halfW, worldW - halfW);
        if (halfH * 2f >= worldH) camY = worldH * 0.5f;
        else camY = clamp(camY, halfH, worldH - halfH);
    }

    private void setZoom(float z) {
        zoom = clamp(z, MIN_ZOOM, MAX_ZOOM);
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
        if (game == null || worldBg == null) { c.drawColor(0xFF0A1016); return; }
        c.drawColor(0xFF0A1016);
        drainRoadEvents();
        scale = ppu;
        drawMap(c);
        drawHud(c);
        if (settingsOpen || aboutOpen) drawSettings(c);
        if (radialOpen) drawRadial(c);
        if (updateState != UPD_NONE && !panelHidden) drawUpdateOverlay(c);
        drawSystemToast(c);
    }

    private void drawMap(Canvas c) {
        c.save();
        c.clipRect(0, 0, viewW, viewH);
        c.save();
        float bgPxPerWorld = (float) BG_TILE_PX / World.TILE;
        float bgScale = ppu / bgPxPerWorld;
        c.translate(viewW * 0.5f - camX * ppu, viewH * 0.5f - camY * ppu);
        c.scale(bgScale, bgScale);
        c.drawBitmap(worldBg, 0f, 0f, pix);
        c.restore();
        drawWaterShimmer(c);
        drawHexZone(c);
        drawDecals(c);
        drawEntities(c);
        drawShips(c);
        drawProjectiles(c);
        drawParticles(c);
        drawFloatTexts(c);
        if (game.hasRally) {
            drawShadow(c, game.rallyX, game.rallyY, 20f);
            drawSpriteH(c, "flag", game.rallyX, game.rallyY, 44f, 1, pix);
        }
        c.restore();
    }

    private void drawWaterShimmer(Canvas c) {
        float halfW = viewW * 0.5f / ppu, halfH = viewH * 0.5f / ppu;
        int tq = (int) (timeSec * 1.4f);
        for (int k = 0; k < 30; k++) {
            float wx = camX + (hash01(k * 17 + 3, tq + k * 5) * 2f - 1f) * halfW;
            float wy = camY + (hash01(k * 13 + 7, tq + k * 3 + 11) * 2f - 1f) * halfH;
            byte t = world.terrainAt(wx, wy);
            if (!World.isOceanTerrain(t) && t != World.RIVER) continue;
            float alpha = 0.22f + 0.22f * (float) Math.sin(timeSec * 2.0f + k * 1.3f);
            fillPaint.setColor(((int) (clamp(alpha, 0f, 0.55f) * 255) << 24) | 0xD6F0F0);
            float px = sx(wx), py = sy(wy);
            c.drawRect(px, py, px + 9f * ppu, py + Math.max(1.5f, 1.3f * ppu), fillPaint);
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
        // 正在长按/轮盘中的六边形高亮
        if (pressing || radialOpen) {
            float hwxx, hwyy;
            if (radialOpen) { hwxx = radialCellWX; hwyy = radialCellWY; }
            else {
                int[] qr = worldToHex(wxAt(gestureDownX), wyAt(gestureDownY));
                hwxx = hexCenterX(qr[0], qr[1]); hwyy = hexCenterY(qr[1]);
            }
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
        // 僵尸聚落等级越高，墓地周围长出的骨堆建筑越多
        float[][] offs = {{-54f, 0f}, {52f, -6f}, {-32f, 6f}, {34f, 8f}, {2f, 4f}};
        for (int i = 0; i < lvl - 1 && i < offs.length; i++) {
            drawShadow(c, px + offs[i][0], py + offs[i][1], 22f);
            drawSpriteH(c, "zombie_totem", px + offs[i][0], py + offs[i][1], 42f, 1, pix);
        }
        drawShadow(c, px, py, 68f);
        drawSpriteH(c, "graveyard", px, py, 70f, 1, pix);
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
            h = t.big ? 76f : 52f;
        } else {
            name = "tree_small";
            h = 52f * (0.28f + 0.72f * frac);
        }
        float shake = t.shake > 0f ? (float) Math.sin(timeSec * 55f + t.x) * 1.6f : 0f;
        drawShadow(c, t.x, t.y, h * 0.45f);
        drawSpriteH(c, name, t.x + shake, t.y, h, 1, pix);
    }

    private void drawSeed(Canvas c, Game.Seed sd) {
        float bob = (float) Math.sin(timeSec * 3f + sd.x * 0.1f) * 0.8f;
        drawIconCentered(c, "seed", sx(sd.x), sy(sd.y) - 4f * ppu + bob, 14f * ppu, 255);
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
        String name;
        if (h.type == Game.H_HUNTER) {
            name = frame == 0 ? "hunter_0_a" : "hunter_0_b";
        } else {
            int hv = h.variant % 4;
            if (hv < 0) hv = 0;
            if (h.type == Game.H_SOLDIER) name = "soldier_" + hv + (frame == 0 ? "_a" : "_b");
            else name = "villager_" + hv + (frame == 0 ? "_a" : "_b");
        }
        float lunge = h.attackAnim > 0f ? h.facing * h.attackAnim * 24f : 0f;
        drawShadow(c, h.x, h.y, 20f);
        drawSpriteH(c, name, h.x + lunge, h.y, hWorld, (int) (h.facing < 0 ? -1 : 1), pix);
        if (h.hitFlash > 0f) drawSpriteH(c, name, h.x + lunge, h.y, hWorld, (int) (h.facing < 0 ? -1 : 1), flashPix);
        if (h.hp < h.maxHp - 0.01f) drawHealthBar(c, h.x, h.y - hWorld - 4f, 20f, h.hp / h.maxHp);
    }

    private void drawZombie(Canvas c, Game.Zombie z) {
        float hWorld = Game.Z_SPRITE_H[z.type];
        String name;
        int zv = z.variant % 3;
        if (zv < 0) zv = 0;
        if (z.type == Game.Z_WALKER) name = "zombie_walker_v" + zv + ((((int) (timeSec * 7f + z.animPhase)) & 1) == 0 ? "_a" : "_b");
        else if (z.type == Game.Z_RUNNER) name = "zombie_runner_v" + zv + ((((int) (timeSec * 11f + z.animPhase)) & 1) == 0 ? "_a" : "_b");
        else if (z.type == Game.Z_BRUTE) name = "zombie_brute_v" + zv;
        else name = "zombie_spitter_v" + zv;
        boolean moving = z.vx * z.vx + z.vy * z.vy > 0.01f;
        float bob = moving ? (float) Math.sin(timeSec * 9f + z.animPhase) * 1.2f : 0f;
        float lunge = z.attackAnim > 0f ? z.facing * z.attackAnim * 26f : 0f;
        drawShadow(c, z.x, z.y, z.type == Game.Z_BRUTE ? 34f : 22f);
        drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), pix);
        if (z.hitFlash > 0f) drawSpriteH(c, name, z.x + lunge, z.y + bob, hWorld, (int) (z.facing < 0 ? -1 : 1), flashPix);
        if (z.hp < z.maxHp - 0.01f) drawHealthBar(c, z.x, z.y - hWorld - 4f, 20f, z.hp / z.maxHp);
        if (z.level >= 2) {
            textPaint.setTypeface(boldFace);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(8.5f));
            textPaint.setColor(z.level >= 4 ? 0xFFFFA86A : 0xFFE6C15A);
            float topY = z.y - hWorld - (z.hp < z.maxHp - 0.01f ? 18f : 6f);
            c.drawText("Lv" + z.level, sx(z.x), sy(topY), textPaint);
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

        // 左上：时代/人口
        if (!game.awaitingMain) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(9.5f));
            textPaint.setColor(0xC0B7C5D3);
            c.drawText(Game.ERA_NAMES[game.era] + "·" + Game.ERA_TOOLS[game.era]
                    + "  ·  人口 " + game.population() + "  ·  房屋 " + game.houseCount(), mL, mT + dp(10), textPaint);
        }
        // 右上：设置按钮
        float sbW = dp(46), sbH = dp(24);
        settingsBtnRect.set(mR - sbW, mT, mR, mT + sbH);
        fillPaint.setColor(0x80101820);
        c.drawRoundRect(settingsBtnRect, dp(12), dp(12), fillPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(10f));
        textPaint.setColor(C_TEXT);
        c.drawText("设置", settingsBtnRect.centerX(), settingsBtnRect.centerY() + dp(3.6f), textPaint);

        // 顶部中间：波次小胶囊
        if (!game.awaitingMain) {
            String waveTxt;
            if (game.wave == 0) waveTxt = "准备迎战 · " + (int) Math.ceil(game.nextWaveIn) + "s";
            else waveTxt = "第 " + game.wave + " 波 · " + (game.isWaveSpawning() ? "僵尸来袭中"
                    : "下一波 " + (int) Math.ceil(Math.max(0, game.nextWaveIn)) + "s");
            textPaint.setTextSize(dp(10.5f));
            float tw = textPaint.measureText(waveTxt);
            float pw = tw + dp(22), ph = dp(22);
            float px = viewW * 0.5f - pw * 0.5f, py = mT - dp(2);
            fillPaint.setColor(0x80101820);
            c.drawRoundRect(new RectF(px, py, px + pw, py + ph), ph * 0.5f, ph * 0.5f, fillPaint);
            textPaint.setColor(game.isWaveSpawning() ? 0xFFFF9B8C : C_TEXT);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(waveTxt, viewW * 0.5f, py + ph * 0.5f + dp(3.8f), textPaint);
            // 消息提示（轻量胶囊，不遮地图）
            if (game.messageTime > 0f && game.message != null && game.message.length() > 0) {
                int alpha = 255;
                if (game.messageTime < 0.4f) alpha = (int) (255 * clamp(game.messageTime / 0.4f, 0f, 1f));
                drawPill(c, game.message, dp(14), py + ph + dp(4), viewW - dp(28), dp(10.5f),
                        0xCC0E1820, 0x00FFFFFF, C_TEXT, alpha, true);
            }
        }

        // 重建按钮（轻量胶囊）
        rebuildVisible = false;
        for (Game.Colony col : game.colonies) {
            if (col.founded && (col.townHall == null || !col.townHall.alive)) { rebuildVisible = true; break; }
        }
        if (rebuildVisible) {
            float rw = dp(138), rh = dp(26);
            rebuildRect.set(viewW * 0.5f - rw * 0.5f, mT + dp(26), viewW * 0.5f + rw * 0.5f, mT + dp(26) + rh);
            boolean can = game.materials >= Game.TOWN_HALL_REBUILD_COST;
            fillPaint.setColor(0xCC0E1820);
            c.drawRoundRect(rebuildRect, rh * 0.5f, rh * 0.5f, fillPaint);
            textPaint.setTextSize(dp(10f));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(can ? C_GOLD : C_MUTED);
            c.drawText("重建市政厅 " + (int) Game.TOWN_HALL_REBUILD_COST + " 木材", rebuildRect.centerX(),
                    rebuildRect.centerY() + dp(3.6f), textPaint);
        }

        // 小地图（右上，设置下方）
        float mmW = dp(92), mmH = dp(62);
        minimapRect.set(mR - mmW, mT + dp(30), mR, mT + dp(30) + mmH);
        fillPaint.setColor(0x800B131A);
        c.drawRect(minimapRect, fillPaint);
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

        // 缩放/回城小按钮（小地图下方，右对齐）
        float bs = dp(26), bh2 = dp(20), gap = dp(4);
        float bx = mR - (bs * 3 + gap * 2), by2 = minimapRect.bottom + dp(4);
        zoomOutRect.set(bx, by2, bx + bs, by2 + bh2);
        zoomInRect.set(bx + bs + gap, by2, bx + bs * 2 + gap, by2 + bh2);
        homeRect.set(bx + (bs + gap) * 2, by2, bx + bs * 3 + gap * 2, by2 + bh2);
        drawMiniBtn(c, zoomOutRect, "−");
        drawMiniBtn(c, zoomInRect, "+");
        drawMiniBtn(c, homeRect, "城");

        // 底部：资源 + 建造按钮
        if (game.awaitingMain) {
            float cy = mB - dp(24);
            float rx = mL;
            rx += drawChip(c, rx, cy, "wood", String.valueOf((int) game.materials), C_WOOD) + dp(4);
            rx += drawChip(c, rx, cy, "food", String.valueOf((int) game.food), C_FOOD) + dp(4);
            String hint = "点草地放置主建筑（免费）";
            textPaint.setTextSize(dp(11f));
            float tw = textPaint.measureText(hint);
            float pw = tw + dp(26), ph = dp(26);
            float px = viewW * 0.5f - pw * 0.5f;
            fillPaint.setColor(0xAA0E1820);
            c.drawRoundRect(new RectF(px, cy - dp(1), px + pw, cy - dp(1) + ph), dp(13), dp(13), fillPaint);
            textPaint.setColor(C_GOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(hint, viewW * 0.5f, cy + dp(16), textPaint);
            cardsVisible = false;
            modeRect.setEmpty();
            expeditionVisible = false;
            return;
        }
        // 资源胶囊在按钮上方
        float btnW = dp(46), btnH = dp(58), gapB = dp(4);
        float btnY = mB - btnH;
        float rx = mL;
        rx += drawChip(c, rx, btnY - dp(4) - dp(24), "wood", String.valueOf((int) game.materials), C_WOOD) + dp(4);
        rx += drawChip(c, rx, btnY - dp(4) - dp(24), "food", String.valueOf((int) game.food), C_FOOD);
        cardsVisible = true;
        textPaint.setTypeface(boldFace);
        for (int i = 0; i < 4; i++) {
            RectF r = cardRects[i];
            r.set(mL + i * (btnW + gapB), btnY, mL + i * (btnW + gapB) + btnW, btnY + btnH);
            int type = CARD_TYPES[i];
            boolean sel = selectedCard == i;
            boolean afford = game.materials >= Game.B_COST[type];
            fillPaint.setColor(sel ? 0xB02F4A3A : 0x8C0E1820);
            c.drawRoundRect(r, dp(8), dp(8), fillPaint);
            if (sel) {
                strokePaint.setColor(0xFFE2C15A);
                strokePaint.setStrokeWidth(dp(1.6f));
                c.drawRoundRect(r, dp(8), dp(8), strokePaint);
            }
            drawIconCentered(c, CARD_SPRITES[i], r.centerX(), r.top + dp(18), dp(26), afford ? 255 : 105);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(8.2f));
            textPaint.setColor(afford ? C_TEXT : C_MUTED);
            c.drawText(Game.B_NAMES[type], r.centerX(), r.top + dp(36), textPaint);
            String cost = String.valueOf(Game.B_COST[type]);
            textPaint.setTextSize(dp(9f));
            float cw = textPaint.measureText(cost) + dp(10);
            drawIconCentered(c, "wood", r.centerX() - cw * 0.5f + dp(4.5f), r.top + dp(47), dp(9), afford ? 255 : 130);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(cost, r.centerX() - cw * 0.5f + dp(11), r.top + dp(50.5f), textPaint);
        }

        // 右下：建造模式按钮
        float bw2 = dp(52), bh3 = dp(44);
        modeRect.set(mR - bw2, mB - bh3, mR, mB);
        fillPaint.setColor(creativeMode ? 0xB02F4A3A : 0x8C0E1820);
        c.drawRoundRect(modeRect, dp(10), dp(10), fillPaint);
        if (creativeMode) {
            strokePaint.setColor(0xFFE2C15A);
            strokePaint.setStrokeWidth(dp(1.6f));
            c.drawRoundRect(modeRect, dp(10), dp(10), strokePaint);
        }
        drawIconCentered(c, "hammer", modeRect.centerX(), modeRect.top + dp(16), dp(20), 255);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(creativeMode ? C_GOLD : C_TEXT);
        c.drawText(creativeMode ? "退出" : "建造", modeRect.centerX(), modeRect.bottom - dp(5), textPaint);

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

        // 底部操作小提示（很轻）
        String hint2;
        if (creativeMode) hint2 = "长按六边形：滑动轮盘选择建筑";
        else hint2 = "点地面集结士兵 · 拖动平移 · 双指缩放";
        textPaint.setTextSize(dp(8.5f));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(0x99A9B9C8);
        c.drawText(hint2, viewW * 0.5f, mB - dp(5), textPaint);
    }

    private float drawChip(Canvas c, float x, float y, String icon, String text, int color) {
        textPaint.setTypeface(boldFace);
        textPaint.setTextSize(dp(12f));
        textPaint.setTextAlign(Paint.Align.LEFT);
        float tw = textPaint.measureText(text);
        float w = dp(10) + dp(16) + dp(4) + tw + dp(10);
        fillPaint.setColor(0x8C0B131A);
        c.drawRoundRect(new RectF(x, y, x + w, y + dp(24)), dp(12), dp(12), fillPaint);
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

    // ================== 设置 / 关于 ==================
    private void drawSettings(Canvas c) {
        fillPaint.setColor(0x88000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        float pw = Math.min(viewW - dp(80), dp(270));
        float ph = aboutOpen ? dp(220) : dp(186);
        float x0 = (viewW - pw) * 0.5f, y0 = (viewH - ph) * 0.5f;
        fillPaint.setColor(0xEE101A22);
        c.drawRoundRect(new RectF(x0, y0, x0 + pw, y0 + ph), dp(14), dp(14), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(14f));
        textPaint.setColor(C_TEXT);
        if (!aboutOpen) {
            c.drawText("设置", x0 + pw * 0.5f, y0 + dp(24), textPaint);
            float bw = pw - dp(36), bh = dp(30), gap = dp(8);
            float bx = x0 + dp(18);
            float by = y0 + dp(44);
            setCheckRect.set(bx, by, bx + bw, by + bh);
            setAboutRect.set(bx, by + bh + gap, bx + bw, by + bh + gap + bh);
            setCloseRect.set(bx, by + (bh + gap) * 2, bx + bw, by + (bh + gap) * 2 + bh);
            drawFlatBtn(c, setCheckRect, "检查更新", 0xB02F4A3A, C_TEXT);
            drawFlatBtn(c, setAboutRect, "关于我们", 0x8C1B2B3A, C_TEXT);
            drawFlatBtn(c, setCloseRect, "关闭", 0x8C1B2B3A, C_MUTED);
        } else {
            c.drawText("关于我们", x0 + pw * 0.5f, y0 + dp(24), textPaint);
            String info = "僵尸与帝国 v" + versionName + "\n"
                    + "上帝视角像素风大世界半塔防\n"
                    + "多大陆 · 海洋与河流 · 动物与畜牧 · 航海远征\n"
                    + "原生 Android Java · 全部像素素材手绘\n"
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
        if (setCheckRect.contains(x, y)) {
            settingsOpen = false;
            if (host != null) host.checkUpdate(true);
            return true;
        }
        if (setAboutRect.contains(x, y)) { aboutOpen = true; return true; }
        if (setCloseRect.contains(x, y)) { settingsOpen = false; return true; }
        // 点面板外关闭
        settingsOpen = false;
        return true;
    }

    // ================== 轮盘 ==================
    private void openRadial() {
        pressing = false;
        if (game == null) return;
        float wxx = wxAt(gestureDownX), wyy = wyAt(gestureDownY);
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
        float marginX = dp(106), marginY = dp(118);
        float px = sx(hx), py = sy(hy);
        if (viewW < 2 * marginX) radialCx = viewW * 0.5f;
        else radialCx = clamp(px, marginX, viewW - marginX);
        if (viewH < 2 * marginY) radialCy = viewH * 0.5f;
        else radialCy = clamp(py, marginY, viewH - marginY);
        radialItemPx = dp(66);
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
        fillPaint.setColor(0x5A000000);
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
        strokePaint.setColor(0x66FFD76A);
        strokePaint.setStrokeWidth(dp(1.4f));
        c.drawCircle(radialCx, radialCy, outer, strokePaint);
        fillPaint.setColor(0xCC0A1118);
        c.drawCircle(radialCx, radialCy, dp(20), fillPaint);

        textPaint.setTypeface(boldFace);
        textPaint.setShadowLayer(dp(1.2f), 0, dp(1f), 0xCC000000);
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(-90 + i * (360.0 / n));
            float ix = radialCx + (float) Math.cos(ang) * radialItemPx;
            float iy = radialCy + (float) Math.sin(ang) * radialItemPx;
            int type = Game.SPECIAL_TYPES[i];
            boolean sel = radialSelected == i;
            boolean afford = game.materials + 0.001f >= Game.B_MAT_COST[type];
            float rad = dp(21) * (sel ? 1.1f : 1f);
            fillPaint.setColor(sel ? 0xE62F4A3A : 0xDD14222E);
            c.drawCircle(ix, iy, rad, fillPaint);
            strokePaint.setColor(sel ? 0xFFE2C15A : 0xFF3A5064);
            strokePaint.setStrokeWidth(sel ? dp(2.2f) : dp(1.4f));
            c.drawCircle(ix, iy, rad, strokePaint);
            drawIconCentered(c, BUILDING_SPRITES[type], ix, iy - dp(1), dp(26), afford ? 255 : 105);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(8.5f));
            textPaint.setColor(afford ? C_TEXT : 0xFF8C9BAA);
            c.drawText(Game.B_NAMES[type], ix, iy + rad + dp(9.5f), textPaint);
            textPaint.setTextSize(dp(8f));
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(Game.B_MAT_COST[type] + "木", ix, iy + rad + dp(19.5f), textPaint);
        }
        textPaint.clearShadowLayer();
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(9f));
        textPaint.setColor(C_MUTED);
        float tipY = Math.max(dp(16), radialCy - dp(108));
        c.drawText("按住滑动选择 · 松手建造 · 滑回中心取消", radialCx, tipY, textPaint);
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
        radialOpen = false; pressing = false; settingsOpen = false; aboutOpen = false;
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
        selectedCard = -1; pressing = false; radialOpen = false; mapDown = false; panning = false;
        if (creativeMode) {
            game.say("建造模式：长按绿色六边形，滑动轮盘选择建筑（消耗木材）");
            game.messageTime = 3.2f;
        } else {
            game.say("退出建造模式");
        }
    }

    private void selectCard(int i) {
        if (selectedCard == i) selectedCard = -1;
        else {
            selectedCard = i; creativeMode = false; pressing = false; radialOpen = false;
            game.say("已选择" + Game.B_NAMES[CARD_TYPES[i]] + "：点空地建造（" + Game.B_COST[CARD_TYPES[i]] + " 木材）");
            game.messageTime = 1.8f;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (game == null) return true;
        float x = e.getX(), y = e.getY();
        int action = e.getActionMasked();
        if (updateState != UPD_NONE && !panelHidden) {
            if (action == MotionEvent.ACTION_DOWN) handleUpdateTouch(x, y);
            return true;
        }
        if (settingsOpen || aboutOpen) {
            if (action == MotionEvent.ACTION_DOWN) settingsTouch(x, y);
            return true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                if (settingsBtnRect.contains(x, y)) { settingsOpen = true; return true; }
                if (rebuildVisible && rebuildRect.contains(x, y)) { game.rebuildTownHall(); return true; }
                if (minimapRect.contains(x, y)) { jumpFromMinimap(x, y); return true; }
                if (zoomInRect.contains(x, y)) { setZoom(zoom * 1.25f); return true; }
                if (zoomOutRect.contains(x, y)) { setZoom(zoom / 1.25f); return true; }
                if (homeRect.contains(x, y)) { camX = game.townHallX; camY = game.townHallY; clampCamera(); return true; }
                if (game.awaitingMain) {
                    // 点地图放置主建筑；点在 HUD 区域则忽略
                    if (!(y > viewH - dp(64) && x < dp(180))) {
                        game.tryPlaceMain(wxAt(x), wyAt(y));
                    }
                    return true;
                }
                if (expeditionVisible && expeditionRect.contains(x, y)) { game.startExpedition(); return true; }
                if (modeRect.contains(x, y)) { toggleCreative(); return true; }
                for (int i = 0; i < 4; i++) {
                    if (cardsVisible && cardRects[i].contains(x, y)) { selectCard(i); return true; }
                }
                if (minimapRect.contains(x, y)) { jumpFromMinimap(x, y); return true; }
                if (zoomInRect.contains(x, y)) { setZoom(zoom * 1.25f); return true; }
                if (zoomOutRect.contains(x, y)) { setZoom(zoom / 1.25f); return true; }
                if (homeRect.contains(x, y)) { camX = game.townHallX; camY = game.townHallY; clampCamera(); return true; }
                gestureDownX = x; gestureDownY = y; lastX = x; lastY = y;
                gestureMoved = false; panning = false; mapDown = true;
                if (creativeMode) { pressing = true; pressStartNs = System.nanoTime(); radialOpen = false; }
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (e.getPointerCount() >= 2) {
                    pressing = false; radialOpen = false; panning = false; mapDown = false; gestureMoved = true;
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
                    zoom = clamp(pinchStartZoom * dist / pinchStartDist, MIN_ZOOM, MAX_ZOOM);
                    ppu = baseScale * zoom;
                    camX = pinchAnchorWX - (mx - viewW * 0.5f) / ppu;
                    camY = pinchAnchorWY - (my - viewH * 0.5f) / ppu;
                    clampCamera();
                    return true;
                }
                if (radialOpen) { updateRadialSelection(x, y); return true; }
                if (pressing) {
                    if (Math.hypot(x - gestureDownX, y - gestureDownY) > dp(12)) { pressing = false; panning = true; gestureMoved = true; }
                }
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
                if (pinchActive) { pinchActive = false; mapDown = false; panning = false; pressing = false; return true; }
                if (radialOpen) {
                    updateRadialSelection(x, y);
                    int sel = radialSelected;
                    float hx = radialCellWX, hy = radialCellWY;
                    radialOpen = false; pressing = false; mapDown = false;
                    if (sel >= 0) game.tryPlaceSpecial(Game.SPECIAL_TYPES[sel], hx, hy);
                    return true;
                }
                if (mapDown) {
                    mapDown = false;
                    if (pressing) { pressing = false; return true; }
                    if (!panning && !gestureMoved) {
                        float wxx = wxAt(x), wyy = wyAt(y);
                        if (selectedCard >= 0) game.tryPlace(CARD_TYPES[selectedCard], wxx, wyy);
                        else game.setRally(wxx, wyy);
                    }
                    panning = false;
                    return true;
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressing = false; radialOpen = false; pinchActive = false; mapDown = false; panning = false;
                return true;
            }
        }
        return true;
    }
}
