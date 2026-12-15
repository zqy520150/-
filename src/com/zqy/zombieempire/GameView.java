package com.zqy.zombieempire;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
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

/** v0.2 渲染层：可拖动/缩放的像素大世界镜头、HUD、创造模式轮盘、远征/小地图、更新弹窗。 */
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

    // 画面/镜头
    private int viewW, viewH;
    private int insetTop, insetBottom;
    private int topBarH, bottomBarH, mapTop, mapBottom, mapH;
    private float baseScale = 1f;      // ppu at zoom 1
    private float zoom = 0.9f;         // 相对缩放
    private float ppu = 1f;            // pixels per world unit
    private float camX = 0f, camY = 0f;
    private float scale = 1f;          // 绘制辅助 = ppu
    private static final float MIN_ZOOM = 0.30f, MAX_ZOOM = 2.4f;
    /** 底图烘焙分辨率：每个地形瓦片 16 素材像素 → 32 位图像素（整数 2 倍），放大后像素方正清晰 */
    private static final int BG_TILE_PX = 32;
    private float worldW = 1000f, worldH = 1000f;

    private Bitmap worldBg;
    private Canvas worldBgCanvas;
    private Bitmap minimapBmp;
    private long worldSeed = 0;

    private final HashMap<String, Bitmap> sprites = new HashMap<String, Bitmap>();
    private Bitmap shadowBmp;

    private final Paint pix = new Paint();
    private final Paint flashPix = new Paint();
    private final Paint iconPaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface boldFace = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD);
    private final RectF dstRect = new RectF();

    // 状态
    private boolean active = false;
    private boolean frameScheduled = false;
    private long lastFrameNs = 0;
    private float timeSec = 0f;

    // 触控区域
    private final RectF[] cardRects = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF updateBtnRect = new RectF();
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

    // 手势
    private int selectedCard = -1;
    private boolean mapDown = false;
    private boolean pressing = false;
    private boolean panning = false;
    private boolean gestureMoved = false;
    private boolean pinchActive = false;
    private float gestureDownX, gestureDownY, lastX, lastY;
    private float pinchStartDist = 1f, pinchStartZoom = 1f, pinchAnchorWX, pinchAnchorWY;
    private long pressStartNs = 0;

    // 创造模式轮盘
    private boolean creativeMode = false;
    private boolean radialOpen = false;
    private int radialCol, radialRow;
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
        int kind; // 0 decor,1 portal,2 building,3 human,4 zombie,5 animal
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
            "ranch", "hunter_lodge", "dock", "ship", "food", "hunter_0_a", "hunter_0_b",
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
    private static final int C_MUTED = 0xFF9FB2C5;
    private static final int C_GOLD = 0xFFFFD76A;
    private static final int C_BAD = 0xFFFF7A6E;
    private static final int C_PANEL = 0xE60E151C;
    private static final int C_PANEL2 = 0xFF141F29;

    public GameView(Context context) {
        super(context);
        setFocusable(true);
        pix.setFilterBitmap(false);
        pix.setAntiAlias(false);
        flashPix.setFilterBitmap(false);
        flashPix.setAntiAlias(false);
        flashPix.setColorFilter(new PorterDuffColorFilter(0x88FFFFFF, PorterDuff.Mode.SRC_ATOP));
        iconPaint.setFilterBitmap(false);
        iconPaint.setAntiAlias(false);
        fillPaint.setAntiAlias(false);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setAntiAlias(false);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(boldFace);
        shadowBmp = makeShadow();
        loadSprites();
    }

    private Bitmap makeShadow() {
        Bitmap b = Bitmap.createBitmap(16, 6, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(0x66000000);
        p.setAntiAlias(false);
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
    private float sx(float wx) { return viewW * 0.5f + (wx - camX) * ppu; }
    private float sy(float wy) { return mapTop + mapH * 0.5f + (wy - camY) * ppu; }
    private float wxAt(float screenX) { return camX + (screenX - viewW * 0.5f) / ppu; }
    private float wyAt(float screenY) { return camY + (screenY - (mapTop + mapH * 0.5f)) / ppu; }

    // ================== 尺寸与生命周期 ==================
    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int t = insets.getSystemWindowInsetTop();
        int b = insets.getSystemWindowInsetBottom();
        if (t != insetTop || b != insetBottom) {
            insetTop = t; insetBottom = b;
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
        if (viewW <= 0 || viewH <= 0) return;
        topBarH = (int) dp(64) + insetTop;
        bottomBarH = (int) dp(150) + insetBottom;
        mapTop = topBarH;
        mapBottom = viewH - bottomBarH;
        mapH = mapBottom - mapTop;
        if (mapH < 120) return;
        baseScale = viewW / 600f;
        zoom = 0.9f;
        ppu = baseScale * zoom;
        worldSeed = System.nanoTime();
        world = new World(worldSeed);
        game = new Game(world, worldSeed ^ 0x9E3779B97F4A7C15L);
        worldW = world.width;
        worldH = world.height;
        selectedCard = -1;
        creativeMode = false;
        radialOpen = false;
        pressing = false;
        panning = false;
        mapDown = false;
        pinchActive = false;
        updateState = UPD_NONE;
        panelHidden = false;
        buildWorldBg();
        camX = game.townHallX;
        camY = game.townHallY;
        clampCamera();
        lastFrameNs = System.nanoTime();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        active = true;
        lastFrameNs = System.nanoTime();
        scheduleFrame();
    }

    @Override
    protected void onDetachedFromWindow() { active = false; super.onDetachedFromWindow(); }
    public void onAppPause() { active = false; }
    public void onAppResume() { active = true; lastFrameNs = System.nanoTime(); scheduleFrame(); }

    private void scheduleFrame() {
        if (!frameScheduled && active) { frameScheduled = true; postOnAnimation(frame); }
    }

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
        if (radialOpen) return true;
        return false;
    }

    // ================== 大世界地形烘焙 ==================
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
        // 用 RGB_565 省内存：2 倍分辨率底图约 15MB（和旧版 1 倍 ARGB 相近）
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
        n = n ^ (n >>> 16);
        return (n & 0xFFFF) / 65535f;
    }

    // ================== 镜头控制 ==================
    private void clampCamera() {
        if (worldBg == null) return;
        float halfW = viewW * 0.5f / ppu;
        float halfH = mapH * 0.5f / ppu;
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
        float fx = clamp((x - innerL) / innerW, 0f, 1f);
        float fy = clamp((y - innerT) / innerH, 0f, 1f);
        camX = fx * worldW;
        camY = fy * worldH;
        clampCamera();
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
        if (radialOpen) drawRadial(c);
        if (updateState != UPD_NONE && !panelHidden) drawUpdateOverlay(c);
        drawSystemToast(c);
    }

    private void drawMap(Canvas c) {
        c.save();
        c.clipRect(0, mapTop, viewW, mapBottom);
        // 大世界地形背景
        c.save();
        float bgPxPerWorld = (float) BG_TILE_PX / World.TILE;
        float bgScale = ppu / bgPxPerWorld;
        c.translate(viewW * 0.5f - camX * ppu, mapTop + mapH * 0.5f - camY * ppu);
        c.scale(bgScale, bgScale);
        c.drawBitmap(worldBg, 0f, 0f, pix);
        c.restore();
        drawWaterShimmer(c);
        drawCreativeZone(c);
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
        drawMessageBanner(c);
        c.restore();
    }

    private void drawWaterShimmer(Canvas c) {
        float halfW = viewW * 0.5f / ppu, halfH = mapH * 0.5f / ppu;
        int tq = (int) (timeSec * 1.4f);
        for (int k = 0; k < 34; k++) {
            float wx = camX + (hash01(k * 17 + 3, tq + k * 5) * 2f - 1f) * halfW;
            float wy = camY + (hash01(k * 13 + 7, tq + k * 3 + 11) * 2f - 1f) * halfH;
            byte t = world.terrainAt(wx, wy);
            if (!World.isOceanTerrain(t) && t != World.RIVER) continue;
            float alpha = 0.25f + 0.25f * (float) Math.sin(timeSec * 2.0f + k * 1.3f);
            int a = (int) (clamp(alpha, 0f, 0.6f) * 255);
            fillPaint.setColor((a << 24) | 0xD6F0F0);
            float px = sx(wx), py = sy(wy);
            c.drawRect(px, py, px + 9f * ppu, py + Math.max(1.5f, 1.3f * ppu), fillPaint);
        }
    }

    private void drawCreativeZone(Canvas c) {
        if (!creativeMode) return;
        float halfW = viewW * 0.5f / ppu, halfH = mapH * 0.5f / ppu;
        int c0 = Math.max(0, (int) ((camX - halfW) / Game.GRID) - 1);
        int c1 = Math.min((int) Math.ceil(worldW / Game.GRID), (int) ((camX + halfW) / Game.GRID) + 1);
        int r0 = Math.max(0, (int) ((camY - halfH) / Game.GRID) - 1);
        int r1 = Math.min((int) Math.ceil(worldH / Game.GRID), (int) ((camY + halfH) / Game.GRID) + 1);
        float cellPx = Game.GRID * ppu;
        strokePaint.setStrokeWidth(Math.max(1f, dp(0.8f)));
        for (int r = r0; r <= r1; r++) {
            float cyw = r * Game.GRID + Game.GRID * 0.5f;
            for (int col = c0; col <= c1; col++) {
                float cxw = col * Game.GRID + Game.GRID * 0.5f;
                if (cxw > worldW || cyw > worldH) continue;
                if (!game.inBuildZone(cxw, cyw)) continue;
                float px = sx(col * Game.GRID), py = sy(r * Game.GRID);
                fillPaint.setColor(0x1B5BE07A);
                c.drawRect(px, py, px + cellPx, py + cellPx, fillPaint);
                strokePaint.setColor(0x5546D469);
                c.drawRect(px + 1, py + 1, px + cellPx - 1, py + cellPx - 1, strokePaint);
            }
        }
        String info = "建造范围 R=" + (int) game.zoneRadius()
                + " · 房屋 " + game.houseCount() + " · 人口 " + game.population()
                + " · 材料 " + (int) game.materials;
        drawPill(c, info, dp(8), mapTop + (rebuildVisible ? dp(52) : dp(8)), Math.min(viewW - dp(16), dp(300)),
                dp(10f), 0xCC0E1820, 0x885BE07A, C_TEXT, 255, false);
    }

    private void drawShadow(Canvas c, float wxx, float wyy, float widthWorld) {
        float w = widthWorld * ppu;
        float px = sx(wxx), py = sy(wyy);
        dstRect.set(px - w * 0.5f, py - w * 0.14f, px + w * 0.5f, py + w * 0.12f);
        c.drawBitmap(shadowBmp, null, dstRect, pix);
    }

    private void drawSpriteW(Canvas c, String name, float wxx, float wyBottom, float wWorld, int facing, Paint paint) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float wPx = wWorld * ppu;
        float hPx = wPx * b.getHeight() / b.getWidth();
        drawBitmapAt(c, b, sx(wxx), sy(wyBottom), wPx, hPx, facing, paint);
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

    private void drawEntities(Canvas c) {
        sortCount = 0;
        for (int i = 0; i < game.portalCount; i++) obtainItem(1, null, i, game.portalY[i]);
        for (int i = 0; i < game.decor.size(); i++) {
            Game.Decor d = game.decor.get(i);
            if (!inView(d.x, d.y, 60f)) continue;
            obtainItem(0, d, d.type, d.y);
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
            }
        }
    }

    private boolean inView(float wx, float wy, float margin) {
        float px = sx(wx), py = sy(wy);
        float m = margin * ppu;
        return px > -m && px < viewW + m && py > mapTop - m - 40 && py < mapBottom + m;
    }

    private void drawPortal(Canvas c, int idx) {
        float px = game.portalX[idx], py = game.portalY[idx];
        drawShadow(c, px, py, 66f);
        drawSpriteH(c, "graveyard", px, py, 70f, 1, pix);
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.2f + idx);
        fillPaint.setColor(((int) (20 + pulse * 24) << 24) | 0x9CFF6A);
        float r = 30f * ppu * (0.9f + pulse * 0.15f);
        c.drawCircle(sx(px), sy(py - 22f), r, fillPaint);
    }

    private void drawDecor(Canvas c, Game.Decor d) {
        String name = DECOR_SPRITES[d.type];
        float h = Game.D_SPRITE_H[d.type];
        drawShadow(c, d.x, d.y, d.type == Game.D_TREE_BIG ? 36f : (d.type == Game.D_TREE_SMALL ? 26f : 18f));
        drawSpriteH(c, name, d.x, d.y, h, 1, pix);
    }

    private void drawBuilding(Canvas c, Game.Building b) {
        String name = BUILDING_SPRITES[b.type];
        float h = Game.B_SPRITE_H[b.type];
        drawShadow(c, b.x, b.y, Math.min(Game.B_SPRITE_W[b.type], h) * 0.8f);
        float offset = 0f;
        if (b.type == Game.BRAZIER) {
            float glow = 0.5f + 0.5f * (float) Math.sin(timeSec * 7f + b.x);
            fillPaint.setColor(((int) (18 + glow * 26) << 24) | 0xFF8A3C);
            c.drawCircle(sx(b.x), sy(b.y - 24f), 26f * ppu, fillPaint);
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
        float w = Math.max(dp(18f), widthWorld * ppu);
        float h = Math.max(dp(3.2f), 3.2f * ppu * 0.55f);
        float x = sx(wxx) - w * 0.5f;
        float y = sy(wyTop);
        fillPaint.setColor(0xCC000000);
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
            int col = t.style == 0 ? C_GOLD : (t.style == 2 ? 0xFFB8E986 : C_BAD);
            textPaint.setColor((alpha << 24) | (col & 0xFFFFFF));
            c.drawText(t.text, sx(t.x), sy(t.y), textPaint);
            textPaint.clearShadowLayer();
        }
    }

    private void drawMessageBanner(Canvas c) {
        if (game.messageTime <= 0f || game.message == null || game.message.length() == 0) return;
        int alpha = 255;
        if (game.messageTime < 0.4f) alpha = (int) (255 * clamp(game.messageTime / 0.4f, 0f, 1f));
        float top = mapTop + (rebuildVisible ? dp(54) : dp(12));
        if (creativeMode) top += dp(40);
        drawPill(c, game.message, dp(10), top, viewW - dp(20), dp(12f),
                0xDD0F171F, 0xDDFFD76A, C_TEXT, alpha, true);
    }

    private float drawPill(Canvas c, String text, float x, float top, float maxWidth, float textSize,
                           int bgColor, int borderColor, int textColor, int alpha, boolean centered) {
        textPaint.setTypeface(boldFace);
        textPaint.setTextSize(textSize);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(textColor);
        int maxW = (int) Math.max(10, maxWidth - dp(20));
        ArrayList<String> lines = wrapText(text, maxW);
        float lineH = textSize * 1.38f;
        float padX = dp(10), padY = dp(6);
        float maxLineW = 0;
        for (int i = 0; i < lines.size(); i++) maxLineW = Math.max(maxLineW, textPaint.measureText(lines.get(i)));
        float w = Math.min(maxWidth, maxLineW + padX * 2);
        float h = lines.size() * lineH + padY * 2;
        float left = centered ? x + (maxWidth - w) * 0.5f : x;
        fillPaint.setColor((alpha << 24) | (bgColor & 0xFFFFFF));
        c.drawRoundRect(new RectF(left, top, left + w, top + h), dp(7), dp(7), fillPaint);
        strokePaint.setColor((alpha << 24) | (borderColor & 0xFFFFFF));
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRoundRect(new RectF(left, top, left + w, top + h), dp(7), dp(7), strokePaint);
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

    // ================== HUD ==================
    private void drawHud(Canvas c) {
        drawTopBar(c);
        drawBottomBar(c);
        drawMinimap(c);
        // 模式按钮
        float bw = dp(66), bh = dp(62);
        modeRect.set(viewW - dp(8) - bw, mapBottom - dp(8) - bh, viewW - dp(8), mapBottom - dp(8));
        fillPaint.setColor(0xE615212C);
        c.drawRoundRect(modeRect, dp(8), dp(8), fillPaint);
        strokePaint.setColor(creativeMode ? C_GOLD : 0xAA44586A);
        strokePaint.setStrokeWidth(creativeMode ? dp(2.2f) : dp(1.4f));
        c.drawRoundRect(modeRect, dp(8), dp(8), strokePaint);
        drawIconCentered(c, "hammer", modeRect.centerX(), modeRect.top + dp(23), dp(26), 255);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(creativeMode ? C_GOLD : C_TEXT);
        c.drawText(creativeMode ? "创造中" : "建造模式", modeRect.centerX(), modeRect.bottom - dp(7), textPaint);
        // 远征按钮
        boolean hasDock = false;
        for (Game.Building b : game.buildings) if (b.alive && b.type == Game.DOCK) { hasDock = true; break; }
        expeditionVisible = hasDock && game.uncolonizedContinents() > 0;
        if (expeditionVisible) {
            expeditionRect.set(modeRect.left, modeRect.top - dp(6) - dp(54), modeRect.right, modeRect.top - dp(6));
            boolean ok = game.expeditionError() == null;
            fillPaint.setColor(0xE615212C);
            c.drawRoundRect(expeditionRect, dp(8), dp(8), fillPaint);
            strokePaint.setColor(ok ? C_GOLD : 0xAA44586A);
            strokePaint.setStrokeWidth(dp(1.4f));
            c.drawRoundRect(expeditionRect, dp(8), dp(8), strokePaint);
            drawIconCentered(c, "ship", expeditionRect.centerX(), expeditionRect.top + dp(20), dp(22), ok ? 255 : 120);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(9.5f));
            textPaint.setColor(ok ? C_GOLD : C_MUTED);
            c.drawText("远征", expeditionRect.centerX(), expeditionRect.bottom - dp(6), textPaint);
        }
    }

    private void drawTopBar(Canvas c) {
        fillPaint.setColor(C_PANEL);
        c.drawRect(0, 0, viewW, topBarH, fillPaint);
        fillPaint.setColor(0xFF394C5D);
        c.drawRect(0, topBarH - Math.max(2f, dp(1.5f)), viewW, topBarH, fillPaint);
        float midY = insetTop + (topBarH - insetTop) * 0.5f;
        textPaint.setTypeface(boldFace);
        textPaint.setShadowLayer(dp(1.2f), 0, dp(1f), 0xAA000000);
        float rowH = dp(17.5f);
        // 三行资源：金币 / 材料 / 食物
        drawResourceRow(c, "coin", "金币", game.gold, game.incomePerSec(), C_GOLD, midY - rowH, true);
        drawResourceRow(c, "wood", "材料", game.materials, game.materialIncomePerSec(), 0xFFE8D3A8, midY, true);
        drawResourceRow(c, "food", "食物", game.food, game.foodNetPerSec(), 0xFFF2B57A, midY + rowH, true);

        float cx = viewW * 0.54f;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(13.5f));
        textPaint.setColor(C_TEXT);
        if (game.wave == 0) c.drawText("准备迎战", cx, midY - dp(4), textPaint);
        else c.drawText("第 " + game.wave + " 波", cx, midY - dp(4), textPaint);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(game.isWaveSpawning() ? C_BAD : C_MUTED);
        String sub = game.isWaveSpawning() ? "僵尸来袭中"
                : (game.wave == 0 ? "首波 " + (int) Math.ceil(game.nextWaveIn) + "s"
                : "下一波 " + (int) Math.ceil(Math.max(0, game.nextWaveIn)) + "s");
        c.drawText(sub, cx, midY + dp(12), textPaint);

        float uw = dp(46), uh = dp(30);
        updateBtnRect.set(viewW - dp(8) - uw, midY - uh * 0.5f, viewW - dp(8), midY + uh * 0.5f);
        fillPaint.setColor(0xFF1B2B3A);
        c.drawRoundRect(updateBtnRect, dp(6), dp(6), fillPaint);
        strokePaint.setColor(0xFF4A6379);
        strokePaint.setStrokeWidth(dp(1.3f));
        c.drawRoundRect(updateBtnRect, dp(6), dp(6), strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(C_TEXT);
        c.drawText("更新", updateBtnRect.centerX(), updateBtnRect.centerY() + dp(4), textPaint);

        rebuildVisible = false;
        for (Game.Colony col : game.colonies) {
            if (col.founded && (col.townHall == null || !col.townHall.alive)) { rebuildVisible = true; break; }
        }
        if (rebuildVisible) {
            float rw = dp(178), rh = dp(34);
            rebuildRect.set(viewW * 0.5f - rw * 0.5f, mapTop + dp(8), viewW * 0.5f + rw * 0.5f, mapTop + dp(8) + rh);
            boolean can = game.gold >= Game.TOWN_HALL_REBUILD_COST;
            fillPaint.setColor(0xE6301C16);
            c.drawRoundRect(rebuildRect, dp(8), dp(8), fillPaint);
            strokePaint.setColor(can ? C_GOLD : 0xFF7A5A52);
            strokePaint.setStrokeWidth(dp(1.8f));
            c.drawRoundRect(rebuildRect, dp(8), dp(8), strokePaint);
            textPaint.setTextSize(dp(12f));
            textPaint.setColor(can ? C_GOLD : 0xFFC49B90);
            c.drawText("重建市政厅 " + (int) Game.TOWN_HALL_REBUILD_COST + " 金", rebuildRect.centerX(),
                    rebuildRect.centerY() + dp(4.2f), textPaint);
        }
        textPaint.clearShadowLayer();
    }

    private void drawResourceRow(Canvas c, String icon, String label, float value, float rate, int valueColor, float rowY, boolean showRate) {
        drawIconCentered(c, icon, dp(17), rowY, dp(14), 255);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(12.5f));
        textPaint.setColor(valueColor);
        String vs = String.valueOf((int) value);
        c.drawText(vs, dp(28), rowY + dp(4.5f), textPaint);
        if (showRate) {
            float vw = textPaint.measureText(vs);
            textPaint.setTextSize(dp(8.5f));
            textPaint.setColor(C_MUTED);
            String rs = (rate >= 0 ? "+" : "") + String.format("%.1f", rate) + "/秒";
            c.drawText(rs, dp(32) + vw, rowY + dp(4.5f), textPaint);
        }
    }

    private void drawBottomBar(Canvas c) {
        fillPaint.setColor(C_PANEL);
        c.drawRect(0, mapBottom, viewW, viewH, fillPaint);
        fillPaint.setColor(0xFF394C5D);
        c.drawRect(0, mapBottom, viewW, mapBottom + Math.max(2f, dp(1.5f)), fillPaint);
        float margin = dp(8), gap = dp(6);
        float cardW = (viewW - 2 * margin - 3 * gap) / 4f;
        float cardH = dp(102);
        float top = mapBottom + dp(8);
        textPaint.setTypeface(boldFace);
        for (int i = 0; i < 4; i++) {
            RectF r = cardRects[i];
            r.set(margin + i * (cardW + gap), top, margin + i * (cardW + gap) + cardW, top + cardH);
            int type = CARD_TYPES[i];
            boolean sel = selectedCard == i;
            boolean afford = game.gold >= Game.B_COST[type];
            fillPaint.setColor(sel ? 0xFF1E3040 : C_PANEL2);
            c.drawRoundRect(r, dp(8), dp(8), fillPaint);
            strokePaint.setColor(sel ? C_GOLD : 0xFF34485B);
            strokePaint.setStrokeWidth(sel ? dp(2.4f) : dp(1.4f));
            c.drawRoundRect(r, dp(8), dp(8), strokePaint);
            drawIconCentered(c, CARD_SPRITES[i], r.centerX(), r.top + dp(29), dp(38), afford ? 255 : 110);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(12f));
            textPaint.setColor(afford ? C_TEXT : 0xFF8C9BAA);
            c.drawText(Game.B_NAMES[type], r.centerX(), r.top + dp(67), textPaint);
            float tw = textPaint.measureText(String.valueOf(Game.B_COST[type]));
            textPaint.setTextSize(dp(11.5f));
            float costW = tw + dp(15);
            drawIconCentered(c, "coin", r.centerX() - costW * 0.5f + dp(5), r.top + dp(84), dp(12), afford ? 255 : 130);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(String.valueOf(Game.B_COST[type]), r.centerX() - costW * 0.5f + dp(14), r.top + dp(88), textPaint);
        }
        String hint;
        if (creativeMode) hint = "创造模式：长按绿色地块 → 滑动选建筑（材料建造）";
        else hint = Game.ERA_NAMES[game.era] + "·" + Game.ERA_TOOLS[game.era] + " | 选卡片点空地 · 拖动平移/双指缩放";
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(C_MUTED);
        float hintY = top + cardH + dp(20);
        float maxW = viewW - dp(16);
        float ts = dp(10f);
        textPaint.setTextSize(ts);
        float tw = textPaint.measureText(hint);
        if (tw > maxW) { ts = ts * maxW / tw; textPaint.setTextSize(ts); }
        c.drawText(hint, viewW * 0.5f, hintY, textPaint);
    }

    private void drawMinimap(Canvas c) {
        float mmW = dp(106), mmH = dp(74);
        minimapRect.set(dp(8), mapBottom - dp(8) - mmH, dp(8) + mmW, mapBottom - dp(8));
        fillPaint.setColor(0xCC0B131A);
        c.drawRect(minimapRect, fillPaint);
        RectF inner = new RectF(minimapRect.left + dp(2), minimapRect.top + dp(2),
                minimapRect.right - dp(2), minimapRect.bottom - dp(2));
        if (minimapBmp != null) {
            dstRect.set(inner);
            c.drawBitmap(minimapBmp, null, dstRect, pix);
        }
        float iw = inner.width(), ih = inner.height();
        // 殖民地 / 墓地 / 船
        for (Game.Colony col : game.colonies) {
            if (!col.founded) continue;
            fillPaint.setColor(0xFFFFD76A);
            float px = inner.left + col.x / worldW * iw, py = inner.top + col.y / worldH * ih;
            c.drawRect(px - dp(2f), py - dp(2f), px + dp(2f), py + dp(2f), fillPaint);
        }
        for (int i = 0; i < game.portalCount; i++) {
            fillPaint.setColor(game.continentActive[game.portalContinent[i]] ? 0xFFC07BFF : 0x88C07BFF);
            float px = inner.left + game.portalX[i] / worldW * iw, py = inner.top + game.portalY[i] / worldH * ih;
            c.drawRect(px - dp(1.3f), py - dp(1.3f), px + dp(1.3f), py + dp(1.3f), fillPaint);
        }
        for (Game.Ship s : game.ships) {
            fillPaint.setColor(0xFFFFFFFF);
            float px = inner.left + s.x / worldW * iw, py = inner.top + s.y / worldH * ih;
            c.drawRect(px - dp(1.5f), py - dp(1.5f), px + dp(1.5f), py + dp(1.5f), fillPaint);
        }
        // 当前镜头范围
        float halfW = viewW * 0.5f / ppu, halfH = mapH * 0.5f / ppu;
        float vx0 = inner.left + clamp((camX - halfW) / worldW, 0f, 1f) * iw;
        float vy0 = inner.top + clamp((camY - halfH) / worldH, 0f, 1f) * ih;
        float vx1 = inner.left + clamp((camX + halfW) / worldW, 0f, 1f) * iw;
        float vy1 = inner.top + clamp((camY + halfH) / worldH, 0f, 1f) * ih;
        strokePaint.setColor(0xFFFFFFFF);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRect(vx0, vy0, vx1, vy1, strokePaint);
        strokePaint.setColor(0xFF4B6076);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRect(minimapRect, strokePaint);
        // 缩放/回城按钮
        float bs = dp(30);
        float by = minimapRect.top - dp(6) - bs;
        zoomOutRect.set(dp(8), by, dp(8) + bs, by + bs);
        zoomInRect.set(dp(8) + bs + dp(4), by, dp(8) + bs * 2 + dp(4), by + bs);
        homeRect.set(dp(8) + (bs + dp(4)) * 2, by, dp(8) + bs * 3 + dp(8), by + bs);
        drawSmallButton(c, zoomOutRect, "−", true);
        drawSmallButton(c, zoomInRect, "+", true);
        drawSmallButton(c, homeRect, "主城", false);
    }

    private void drawSmallButton(Canvas c, RectF r, String label, boolean large) {
        fillPaint.setColor(0xDD15212C);
        c.drawRoundRect(r, dp(6), dp(6), fillPaint);
        strokePaint.setColor(0xAA44586A);
        strokePaint.setStrokeWidth(dp(1.2f));
        c.drawRoundRect(r, dp(6), dp(6), strokePaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(large ? 15f : 9f));
        textPaint.setColor(C_TEXT);
        c.drawText(label, r.centerX(), r.centerY() + dp(large ? 5f : 3.2f), textPaint);
    }

    // ================== 创造模式轮盘 ==================
    private void openRadial() {
        pressing = false;
        if (game == null) return;
        float wxx = wxAt(gestureDownX), wyy = wyAt(gestureDownY);
        wxx = clamp(wxx, 0f, worldW - 0.01f);
        wyy = clamp(wyy, 0f, worldH - 0.01f);
        int col = (int) (wxx / Game.GRID), row = (int) (wyy / Game.GRID);
        float cxw = col * Game.GRID + Game.GRID * 0.5f;
        float cyw = row * Game.GRID + Game.GRID * 0.5f;
        if (cyw > worldH || cxw > worldW) { game.say("这里不能建造"); return; }
        if (!game.inBuildZone(cxw, cyw)) {
            game.say("超出建造范围（多建民居、增加人口可扩大范围）");
            return;
        }
        radialCol = col; radialRow = row;
        radialCellWX = cxw; radialCellWY = cyw;
        float marginX = dp(118), marginY = dp(150);
        float px = sx(cxw), py = sy(cyw);
        if (viewW < 2 * marginX) radialCx = viewW * 0.5f;
        else radialCx = clamp(px, marginX, viewW - marginX);
        if (mapH < 2 * marginY) radialCy = (mapTop + mapBottom) * 0.5f;
        else radialCy = clamp(py, mapTop + marginY, mapBottom - marginY);
        radialItemPx = dp(82);
        radialSelected = -1;
        radialOpen = true;
    }

    private void updateRadialSelection(float fx, float fy) {
        float dx = fx - radialCx, dy = fy - radialCy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < dp(18)) { radialSelected = -1; return; }
        int n = Game.SPECIAL_TYPES.length;
        double a = (Math.toDegrees(Math.atan2(dy, dx)) + 90 + 180.0 / n + 720.0) % 360.0;
        radialSelected = ((int) Math.floor(a / (360.0 / n))) % n;
    }

    private void drawRadial(Canvas c) {
        fillPaint.setColor(0x77000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        float cell = Game.GRID * ppu;
        float px = sx(radialCellWX - Game.GRID * 0.5f), py = sy(radialCellWY - Game.GRID * 0.5f);
        fillPaint.setColor(0x44FFD76A);
        c.drawRect(px, py, px + cell, py + cell, fillPaint);
        strokePaint.setColor(C_GOLD);
        strokePaint.setStrokeWidth(dp(2.5f));
        c.drawRect(px, py, px + cell, py + cell, strokePaint);
        int n = Game.SPECIAL_TYPES.length;
        float outer = dp(116);
        fillPaint.setColor(0xE60E1820);
        c.drawCircle(radialCx, radialCy, outer, fillPaint);
        strokePaint.setColor(0xAAFFD76A);
        strokePaint.setStrokeWidth(dp(2.2f));
        c.drawCircle(radialCx, radialCy, outer, strokePaint);
        fillPaint.setColor(0xCC0A1118);
        c.drawCircle(radialCx, radialCy, dp(22), fillPaint);
        textPaint.setTypeface(boldFace);
        textPaint.setShadowLayer(dp(1.3f), 0, dp(1f), 0xCC000000);
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(-90 + i * (360.0 / n));
            float ix = radialCx + (float) Math.cos(ang) * radialItemPx;
            float iy = radialCy + (float) Math.sin(ang) * radialItemPx;
            int type = Game.SPECIAL_TYPES[i];
            boolean sel = radialSelected == i;
            boolean afford = game.materials + 0.001f >= Game.B_MAT_COST[type];
            float rad = dp(25) * (sel ? 1.1f : 1f);
            fillPaint.setColor(sel ? 0xE62A5D3F : 0xDD14222E);
            c.drawCircle(ix, iy, rad, fillPaint);
            strokePaint.setColor(sel ? C_GOLD : 0xFF4A6076);
            strokePaint.setStrokeWidth(sel ? dp(2.6f) : dp(1.6f));
            c.drawCircle(ix, iy, rad, strokePaint);
            drawIconCentered(c, BUILDING_SPRITES[type], ix, iy - dp(1), dp(30), afford ? 255 : 110);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(9.5f));
            textPaint.setColor(afford ? C_TEXT : 0xFF8C9BAA);
            c.drawText(Game.B_NAMES[type], ix, iy + rad + dp(11), textPaint);
            textPaint.setTextSize(dp(8.5f));
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(Game.B_MAT_COST[type] + " 材料", ix, iy + rad + dp(22), textPaint);
        }
        textPaint.clearShadowLayer();
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(C_MUTED);
        float tipY = Math.max(mapTop + dp(22), radialCy - dp(138));
        c.drawText("按住滑动选择 · 松手建造 · 滑回中心取消", radialCx, tipY, textPaint);
    }

    // ================== 更新弹窗 ==================
    public void showToast(String s) {
        systemToast = s;
        systemToastUntil = SystemClock.uptimeMillis() + 2800L;
        invalidate();
    }

    private void drawSystemToast(Canvas c) {
        if (systemToast == null || SystemClock.uptimeMillis() > systemToastUntil) return;
        float top = mapTop + (rebuildVisible ? dp(54) : dp(12));
        if (creativeMode) top += dp(40);
        if (game.messageTime > 0f) top += dp(42);
        drawPill(c, systemToast, dp(10), top, viewW - dp(20), dp(11.5f),
                0xEE101B24, 0xCC7FD4FF, C_TEXT, 255, true);
    }

    public void onUpdateFound(UpdateInfo info) {
        this.updateInfo = info;
        updateState = UPD_AVAILABLE;
        panelHidden = false;
        updateProgress = 0;
        updateError = "";
        radialOpen = false;
        pressing = false;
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
        fillPaint.setColor(0xAA000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        primaryVisible = false;
        secondaryVisible = false;
        primaryRect.setEmpty();
        secondaryRect.setEmpty();
        float pw = Math.min(viewW - dp(28), dp(340));
        float ph = dp(258);
        float x0 = (viewW - pw) * 0.5f, y0 = (viewH - ph) * 0.5f;
        fillPaint.setColor(0xFF111C26);
        c.drawRoundRect(new RectF(x0, y0, x0 + pw, y0 + ph), dp(12), dp(12), fillPaint);
        strokePaint.setColor(0xFF4B6076);
        strokePaint.setStrokeWidth(dp(1.8f));
        c.drawRoundRect(new RectF(x0, y0, x0 + pw, y0 + ph), dp(12), dp(12), strokePaint);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(C_TEXT);
        textPaint.setTextSize(dp(17f));
        String title;
        if (updateState == UPD_AVAILABLE) title = "发现新版本 v" + (updateInfo != null ? updateInfo.version : "");
        else if (updateState == UPD_DOWNLOADING) title = "正在下载更新…";
        else if (updateState == UPD_READY) title = "下载完成，可以安装";
        else title = "更新失败";
        c.drawText(title, x0 + pw * 0.5f, y0 + dp(34), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(12f));
        textPaint.setColor(0xFFCFD8E3);
        String body;
        if (updateState == UPD_AVAILABLE) {
            body = updateInfo != null && updateInfo.notes != null && updateInfo.notes.length() > 0
                    ? updateInfo.notes : "点击“立即更新”下载新版安装包。";
        } else if (updateState == UPD_DOWNLOADING) {
            body = updateProgress >= 0 ? ("正在下载… " + updateProgress + "%" + (updateNote.length() > 0 ? " · " + updateNote : ""))
                    : ("正在下载… " + updateNote);
        } else if (updateState == UPD_READY) {
            body = "点击“安装”，系统会弹出确认框。允许“安装未知应用”后按提示点安装即可。";
        } else {
            body = updateError + "\n可点“重试下载”重新下载。";
        }
        ArrayList<String> lines = wrapText(body, (int) (pw - dp(40)));
        float ly = y0 + dp(60);
        for (int i = 0; i < lines.size() && i < 5; i++) {
            c.drawText(lines.get(i), x0 + dp(20), ly, textPaint);
            ly += dp(17f);
        }
        if (updateState == UPD_DOWNLOADING) {
            float bx = x0 + dp(20), by = y0 + ph - dp(84);
            float bw = pw - dp(40), bh = dp(12);
            fillPaint.setColor(0xFF22313F);
            c.drawRect(bx, by, bx + bw, by + bh, fillPaint);
            fillPaint.setColor(0xFF62D86B);
            float frac = clamp(updateProgress / 100f, 0f, 1f);
            c.drawRect(bx, by, bx + bw * frac, by + bh, fillPaint);
            strokePaint.setColor(0xFF4B6076);
            strokePaint.setStrokeWidth(dp(1.2f));
            c.drawRect(bx, by, bx + bw, by + bh, strokePaint);
        }
        float btnY = y0 + ph - dp(52);
        float btnW = (pw - dp(40) - dp(10)) * 0.5f;
        float btnH = dp(40);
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
        primaryRect.set(x0 + dp(20), btnY, x0 + dp(20) + btnW, btnY + btnH);
        secondaryRect.set(primaryRect.right + dp(10), btnY, primaryRect.right + dp(10) + btnW, btnY + btnH);
        boolean primaryActive = updateState != UPD_DOWNLOADING;
        if (primaryActive) primaryVisible = true;
        fillPaint.setColor(primaryActive ? 0xFF2D6A46 : 0xFF22303B);
        c.drawRoundRect(primaryRect, dp(9), dp(9), fillPaint);
        strokePaint.setColor(primaryActive ? C_GOLD : 0xFF44586A);
        strokePaint.setStrokeWidth(dp(1.5f));
        c.drawRoundRect(primaryRect, dp(9), dp(9), strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(13.5f));
        textPaint.setColor(primaryActive ? C_TEXT : C_MUTED);
        c.drawText(primaryLabel, primaryRect.centerX(), primaryRect.centerY() + dp(5), textPaint);
        secondaryVisible = true;
        fillPaint.setColor(0xFF1B2B3A);
        c.drawRoundRect(secondaryRect, dp(9), dp(9), fillPaint);
        strokePaint.setColor(0xFF4A6379);
        strokePaint.setStrokeWidth(dp(1.5f));
        c.drawRoundRect(secondaryRect, dp(9), dp(9), strokePaint);
        textPaint.setColor(C_TEXT);
        c.drawText(secondaryLabel, secondaryRect.centerX(), secondaryRect.centerY() + dp(5), textPaint);
    }

    private void handleUpdateTouch(float x, float y) {
        if (primaryVisible && primaryRect.contains(x, y)) {
            if (updateState == UPD_AVAILABLE || updateState == UPD_ERROR) {
                updateState = UPD_DOWNLOADING;
                updateProgress = 0;
                updateNote = "";
                updateError = "";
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
        selectedCard = -1;
        pressing = false;
        radialOpen = false;
        mapDown = false;
        panning = false;
        if (creativeMode) {
            game.say("创造模式：长按绿色范围内的地块，滑动选择建筑（可建牧场、猎人小屋、码头等）");
            game.messageTime = 3.2f;
        } else {
            game.say("退出创造模式");
        }
    }

    private void selectCard(int i) {
        if (selectedCard == i) selectedCard = -1;
        else {
            selectedCard = i;
            creativeMode = false;
            pressing = false;
            radialOpen = false;
            game.say("已选择" + Game.B_NAMES[CARD_TYPES[i]] + "：点空地放置");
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
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                if (updateBtnRect.contains(x, y)) { if (host != null) host.checkUpdate(true); return true; }
                if (rebuildVisible && rebuildRect.contains(x, y)) { game.rebuildTownHall(); return true; }
                if (expeditionVisible && expeditionRect.contains(x, y)) { game.startExpedition(); return true; }
                if (modeRect.contains(x, y)) { toggleCreative(); return true; }
                boolean onCard = false;
                for (int i = 0; i < 4; i++) {
                    if (cardRects[i].contains(x, y)) { selectCard(i); onCard = true; break; }
                }
                if (onCard) return true;
                if (minimapRect.contains(x, y)) { jumpFromMinimap(x, y); return true; }
                if (zoomInRect.contains(x, y)) { setZoom(zoom * 1.25f); return true; }
                if (zoomOutRect.contains(x, y)) { setZoom(zoom / 1.25f); return true; }
                if (homeRect.contains(x, y)) {
                    camX = game.townHallX; camY = game.townHallY; clampCamera(); return true;
                }
                if (y >= mapTop && y < mapBottom) {
                    gestureDownX = x; gestureDownY = y; lastX = x; lastY = y;
                    gestureMoved = false; panning = false; mapDown = true;
                    if (creativeMode) { pressing = true; pressStartNs = System.nanoTime(); radialOpen = false; }
                }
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
                    camY = pinchAnchorWY - (my - (mapTop + mapH * 0.5f)) / ppu;
                    clampCamera();
                    return true;
                }
                if (radialOpen) { updateRadialSelection(x, y); return true; }
                if (pressing) {
                    if (Math.hypot(x - gestureDownX, y - gestureDownY) > dp(12)) {
                        pressing = false; panning = true; gestureMoved = true;
                    }
                }
                if (!panning && mapDown) {
                    if (Math.hypot(x - gestureDownX, y - gestureDownY) > dp(10)) {
                        panning = true; gestureMoved = true;
                    }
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
                if (pinchActive) {
                    pinchActive = false; mapDown = false; panning = false; pressing = false; gestureMoved = true;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (pinchActive) { pinchActive = false; mapDown = false; panning = false; pressing = false; return true; }
                if (radialOpen) {
                    updateRadialSelection(x, y);
                    int sel = radialSelected;
                    float wxx = radialCellWX, wyy = radialCellWY;
                    radialOpen = false; pressing = false; mapDown = false;
                    if (sel >= 0) game.tryPlaceSpecial(Game.SPECIAL_TYPES[sel], wxx, wyy);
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
