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

/** 游戏画面、HUD、触控、创造模式轮盘、更新弹窗。 */
public class GameView extends View {

    // ===== HUD 状态 =====
    public static final int UPD_NONE = 0, UPD_AVAILABLE = 1, UPD_DOWNLOADING = 2,
            UPD_READY = 3, UPD_ERROR = 4;

    public interface Host {
        void checkUpdate(boolean manual);
        void downloadUpdate(UpdateInfo info);
        void installUpdate();
    }

    private Host host;
    private Game game;
    private long gameSeed = 1;

    // 画面尺寸
    private int viewW, viewH;
    private int insetTop, insetBottom;
    private int topBarH, bottomBarH, mapTop, mapBottom, mapH;
    private float scale = 1f;
    private float worldH = 1000f;

    private Bitmap bg;
    private Bitmap roadLayer;
    private final HashMap<String, Bitmap> sprites = new HashMap<String, Bitmap>();
    private Bitmap shadowBmp;

    // 画笔
    private final Paint pix = new Paint();
    private final Paint flashPix = new Paint();
    private final Paint iconPaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface boldFace = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD);
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();

    // 状态
    private boolean active = false;
    private boolean frameScheduled = false;
    private long lastFrameNs = 0;
    private float timeSec = 0f;

    // 底部卡片 & 按钮区域（px）
    private final RectF[] cardRects = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF updateBtnRect = new RectF();
    private final RectF rebuildRect = new RectF();
    private boolean rebuildVisible = false;
    private final RectF modeRect = new RectF();
    private final RectF primaryRect = new RectF();
    private final RectF secondaryRect = new RectF();
    private boolean primaryVisible = false, secondaryVisible = false;

    // 选中的金币建筑卡片（0..3 → TOWER..FARM；-1 无）
    private int selectedCard = -1;
    private boolean mapDown = false;
    private float downX, downY;
    private boolean mapMoved = false;

    // 创造模式
    private boolean creativeMode = false;
    private boolean pressing = false;
    private long pressStartNs = 0;
    private boolean radialOpen = false;
    private int radialCol, radialRow;
    private float radialCellWX, radialCellWY;
    private float radialCx, radialCy;
    private float radialItemPx;
    private int radialSelected = -1;
    private static final int[] SPECIAL_TYPES = {Game.LUMBER_CAMP, Game.QUARRY, Game.BARRICADE, Game.BRAZIER};

    // 更新状态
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
        int kind; // 0 decor, 1 portal, 2 building, 3 human, 4 zombie
        int type;
        Object ref;
        float y;
        public int compareTo(SortItem o) {
            return y < o.y ? -1 : (y > o.y ? 1 : 0);
        }
    }
    private final ArrayList<SortItem> sortList = new ArrayList<SortItem>();
    private int sortCount = 0;

    private static final String[] BUILDING_SPRITES = {
            "townhall", "tower", "barracks", "house", "farm",
            "lumber_camp", "quarry", "barricade", "brazier"};
    private static final String[] RUIN_SPRITES = {
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier"};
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
            "ruin_townhall", "ruin_tower", "ruin_barracks", "ruin_house", "ruin_farm",
            "ruin_lumber", "ruin_quarry", "ruin_barricade", "ruin_brazier",
            "tree_big", "tree_small", "bush", "rock", "stump", "bones",
            "arrow", "acid_a", "acid_b", "flag", "blood_red", "blood_green", "smoke", "spark",
            "tile_grass_0", "tile_grass_1", "tile_grass_2", "tile_grass_3", "tile_grass_4"};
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

    // ===== 颜色 =====
    private static final int C_TEXT = 0xFFF2F6FA;
    private static final int C_MUTED = 0xFF9FB2C5;
    private static final int C_GOLD = 0xFFFFD76A;
    private static final int C_BAD = 0xFFFF7A6E;
    private static final int C_GOOD = 0xFF6FE08A;
    private static final int C_PANEL = 0xE60E151C;
    private static final int C_PANEL2 = 0xFF141F29;
    private static final int C_BORDER = 0xFF3A4D5E;

    // 地形颜色
    private static final int W0 = 0xFF6FC0CF, W1 = 0xFF56ACC2, W2 = 0xFF3F92AE, W3 = 0xFF286C89;
    private static final int SAND0 = 0xFF8C7B5A, SAND1 = 0xFFA8926A, SAND2 = 0xFFBEAA80, WET = 0xFF7A6C50;
    private static final int DIRT0 = 0xFF96784F, DIRT1 = 0xFF846A46, DIRT2 = 0xFFA98A5C, DIRT3 = 0xFFBC9F73;
    private static final int STONE0 = 0xFF8C9088, STONE1 = 0xFF787C76, STONE2 = 0xFFA0A49A, MORTAR = 0xFF686C66;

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
                if (b != null) {
                    sprites.put(n, b);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public void setHost(Host h) { this.host = h; }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // ================== 尺寸与生命周期 ==================
    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int t = insets.getSystemWindowInsetTop();
        int b = insets.getSystemWindowInsetBottom();
        if (t != insetTop || b != insetBottom) {
            insetTop = t;
            insetBottom = b;
            if (viewW > 0 && viewH > 0) layoutAndCreate();
        }
        return insets;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w;
        viewH = h;
        layoutAndCreate();
    }

    private void layoutAndCreate() {
        if (viewW <= 0 || viewH <= 0) return;
        topBarH = (int) dp(56) + insetTop;
        bottomBarH = (int) dp(150) + insetBottom;
        mapTop = topBarH;
        mapBottom = viewH - bottomBarH;
        mapH = mapBottom - mapTop;
        if (mapH < 120) return;
        scale = viewW / Game.WORLD_W;
        float wh = mapH / scale;
        gameSeed++;
        game = new Game(wh, System.nanoTime() + gameSeed * 7919L);
        worldH = game.worldH;
        selectedCard = -1;
        creativeMode = false;
        radialOpen = false;
        pressing = false;
        mapDown = false;
        updateState = UPD_NONE;
        panelHidden = false;
        roadLayer = Bitmap.createBitmap(viewW, mapH, Bitmap.Config.ARGB_8888);
        buildBackground();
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
    protected void onDetachedFromWindow() {
        active = false;
        super.onDetachedFromWindow();
    }

    public void onAppPause() {
        active = false;
    }

    public void onAppResume() {
        active = true;
        lastFrameNs = System.nanoTime();
        scheduleFrame();
    }

    private void scheduleFrame() {
        if (!frameScheduled && active) {
            frameScheduled = true;
            postOnAnimation(frame);
        }
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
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
        }
        if (pressing && !radialOpen) {
            if (now - pressStartNs > 330000000L) openRadial();
        }
    }

    private boolean isGamePaused() {
        if (game == null) return true;
        if (updateState != UPD_NONE && !panelHidden) return true;
        if (radialOpen) return true;
        return false;
    }

    private void drainRoadEvents() {
        if (game == null || roadLayer == null) return;
        while (!game.roadEvents.isEmpty()) {
            int[] rc = game.roadEvents.remove(0);
            paintRoadCell(roadLayer, rc[0], rc[1]);
        }
    }

    // ================== 地形背景 ==================
    private static int lerpColor(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private static float hash01(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        n = n ^ (n >>> 16);
        return (n & 0xFFFF) / 65535f;
    }

    private static int dirtColor(float wx, float wy, float edge) {
        float v = hash01((int) (wx / 2) + 3, (int) (wy / 2) + 1);
        int col;
        if (v < 0.55f) col = DIRT0;
        else if (v < 0.78f) col = DIRT1;
        else if (v < 0.93f) col = DIRT2;
        else col = DIRT3;
        if (edge < 1.5f && hash01((int) (wx * 3f) + 1, (int) (wy * 3f) + 2) < 0.4f) col = 0xFF78603F;
        return col;
    }

    private void buildBackground() {
        if (mapWBit() <= 0 || mapH <= 0) return;
        int w = viewW, h = mapH;
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(bg);
        // 1. 草地瓦片
        float tilePx = 32f * scale;
        int cols = (int) Math.ceil(Game.WORLD_W / 32f);
        int rows = (int) Math.ceil(worldH / 32f);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int v = (int) (hash01(c * 7 + 3, r * 13 + 5) * 5f) % 5;
                Bitmap tb = sprites.get("tile_grass_" + v);
                if (tb == null) tb = sprites.get("tile_grass_0");
                if (tb == null) continue;
                dstRect.set(c * tilePx, r * tilePx, (c + 1) * tilePx, (r + 1) * tilePx);
                bc.drawBitmap(tb, null, dstRect, pix);
            }
        }
        int[] px = new int[w * h];
        bg.getPixels(px, 0, w, 0, 0, w, h);

        // 2. 土路主径
        int py0 = (int) (worldH * 0.30f * scale);
        for (int py = Math.max(0, py0); py < h; py++) {
            float wy = py / scale;
            float cx = Game.pathX(wy);
            float half = 24f + 5f * (float) Math.sin(wy * 0.04f);
            int x0 = Math.max(0, (int) ((cx - half - 3f) * scale));
            int x1 = Math.min(w - 1, (int) ((cx + half + 3f) * scale));
            for (int pxx = x0; pxx <= x1; pxx++) {
                float wx = pxx / scale;
                float edge = half - Math.abs(wx - cx);
                if (edge < -2f + 3f * hash01((int) (wx / 3f) + 5, (int) (wy / 3f) + 9)) continue;
                px[py * w + pxx] = dirtColor(wx, wy, edge);
            }
        }
        // 分岔到左右墓地
        float baseY = worldH - 140f;
        for (int i = 0; i < 2; i++) {
            float ex = i == 0 ? game.portalX[0] : game.portalX[2];
            float ey = i == 0 ? game.portalY[0] : game.portalY[2];
            float ctrlX = (300f + ex) * 0.5f + (ex > 300f ? 60f : -60f);
            float ctrlY = (baseY + ey) * 0.5f;
            int n = (int) (Math.abs(ey - baseY) * 1.2f);
            for (int s = 0; s < Math.max(1, n); s++) {
                float t = s / (float) Math.max(1, n);
                float mt = 1f - t;
                float x = mt * mt * 300f + 2f * mt * t * ctrlX + t * t * ex;
                float y = mt * mt * baseY + 2f * mt * t * ctrlY + t * t * ey;
                for (int dy = -9; dy <= 9; dy++) {
                    for (int dx = -9; dx <= 9; dx++) {
                        if (dx * dx + dy * dy > 81) continue;
                        float wx = x + dx, wy = y + dy;
                        int pxx = (int) (wx * scale), pyy = (int) (wy * scale);
                        if (pxx < 0 || pyy < 0 || pxx >= w || pyy >= h) continue;
                        if (hash01(pxx / 2, pyy / 2) < 0.92f) {
                            px[pyy * w + pxx] = hash01(pxx + 3, pyy + 5) < 0.6f ? DIRT0 : DIRT1;
                        }
                    }
                }
            }
        }
        // 3. 广场（石砖）
        float tx = game.townHallX, ty = game.townHallY;
        int px0 = Math.max(0, (int) ((tx - 112f) * scale)), px1 = Math.min(w - 1, (int) ((tx + 112f) * scale));
        int pyA = Math.max(0, (int) ((ty - 82f) * scale)), pyB = Math.min(h - 1, (int) ((ty + 54f) * scale));
        for (int py = pyA; py <= pyB; py++) {
            float wy = py / scale;
            for (int pxx = px0; pxx <= px1; pxx++) {
                float wx = pxx / scale;
                float ddx = (wx - tx) / 100f;
                float ddy = (wy - (ty - 18f)) / 62f;
                float d = ddx * ddx + ddy * ddy;
                if (d > 1f + 0.08f * hash01((int) (wx / 4f), (int) (wy / 4f))) continue;
                int row = (int) (wy / 8f);
                int off = (row % 2) * 8;
                int col;
                if (((int) wy) % 8 == 0 || (((int) wx + off) % 16) == 0) {
                    col = MORTAR;
                } else {
                    float v = hash01((int) (wx / 3f), (int) (wy / 3f));
                    col = v < 0.6f ? STONE0 : (v < 0.82f ? STONE1 : STONE2);
                }
                px[py * w + pxx] = col;
            }
        }
        // 4. 墓地泥土（较小、偏自然的暗土）
        for (int i = 0; i < 3; i++) {
            float gx = game.portalX[i], gy = game.portalY[i];
            int ax0 = Math.max(0, (int) ((gx - 50f) * scale)), ax1 = Math.min(w - 1, (int) ((gx + 50f) * scale));
            int ay0 = Math.max(0, (int) ((gy - 40f) * scale)), ay1 = Math.min(h - 1, (int) ((gy + 18f) * scale));
            for (int py = ay0; py <= ay1; py++) {
                float wy = py / scale;
                for (int pxx = ax0; pxx <= ax1; pxx++) {
                    float wx = pxx / scale;
                    float ddx = (wx - gx) / 44f;
                    float ddy = (wy - (gy - 12f)) / 24f;
                    if (ddx * ddx + ddy * ddy > 1f + 0.14f * hash01((int) (wx / 3f), (int) (wy / 3f))) continue;
                    float v = hash01((int) (wx / 2f) + 1, (int) (wy / 2f) + 2);
                    int col;
                    if (v < 0.55f) col = 0xFF3A342C;
                    else if (v < 0.82f) col = 0xFF2E2A24;
                    else col = 0xFF4E4538;
                    px[py * w + pxx] = col;
                }
            }
        }
        // 5. 自然蜿蜒河流 + 沙岸
        for (int py = 0; py < h; py++) {
            float wy = py / scale;
            float wr = Game.waterRight(wy);
            int maxX = Math.min(w - 1, (int) ((wr + Game.BANK_WIDTH + 4f) * scale));
            for (int pxx = 0; pxx <= maxX; pxx++) {
                float wx = pxx / scale;
                int col;
                if (wx < wr) {
                    float depth = wr - wx;
                    float t = clamp(depth / 46f, 0f, 1f);
                    float wob = 0.06f * (float) Math.sin(wx * 0.07f + wy * 0.05f)
                            + 0.04f * (float) Math.sin(wy * 0.11f - wx * 0.03f);
                    t = clamp(t + wob, 0f, 1f);
                    if (t < 0.333f) col = lerpColor(W0, W1, t * 3f);
                    else if (t < 0.666f) col = lerpColor(W1, W2, (t - 0.333f) * 3f);
                    else col = lerpColor(W2, W3, (t - 0.666f) * 3f);
                    if (depth < 1.6f && hash01(pxx, py / 2) < 0.8f) col = 0xFFD6F0F0;
                    else if (depth < 3.2f) col = 0xFF96D2DB;
                } else {
                    float edge = wx - wr;
                    float wob = 1.2f * (float) Math.sin(wy * 0.09f + 1f) + 0.8f * (float) Math.sin(wy * 0.23f);
                    if (edge > Game.BANK_WIDTH + wob) continue;
                    if (edge < 2.2f) col = WET;
                    else if (edge < 6f) col = hash01(pxx, py / 2) < 0.7f ? SAND0 : 0xFF9E8A64;
                    else if (edge < 11f) col = hash01(pxx / 2, py / 2) < 0.65f ? SAND1 : SAND2;
                    else {
                        float v = hash01(pxx / 2 + 7, py / 2 + 3);
                        col = v < 0.45f ? 0xFF867656 : (v < 0.8f ? 0xFF648C42 : 0xFFA6946C);
                    }
                    if (edge > 3f && edge < 14f && hash01(pxx / 4 + 9, py / 4 + 2) < 0.12f) {
                        col = hash01(pxx, py) < 0.5f ? 0xFF908C82 : 0xFF6C6A62;
                    }
                }
                px[py * w + pxx] = col;
            }
        }
        // 5b. 右侧蜿蜒河流 + 沙岸（与左河相向弯曲）
        for (int py = 0; py < h; py++) {
            float wy = py / scale;
            float re = Game.riverRightEdge(wy);
            int minX = Math.max(0, (int) ((re - Game.BANK_WIDTH - 4f) * scale));
            for (int pxx = minX; pxx < w; pxx++) {
                float wx = pxx / scale;
                int col;
                if (wx > re) {
                    float depth = wx - re;
                    float t = clamp(depth / 46f, 0f, 1f);
                    float wob = 0.06f * (float) Math.sin(wx * 0.07f - wy * 0.05f + 1.3f)
                            + 0.04f * (float) Math.sin(wy * 0.11f + wx * 0.03f);
                    t = clamp(t + wob, 0f, 1f);
                    if (t < 0.333f) col = lerpColor(W0, W1, t * 3f);
                    else if (t < 0.666f) col = lerpColor(W1, W2, (t - 0.333f) * 3f);
                    else col = lerpColor(W2, W3, (t - 0.666f) * 3f);
                    if (depth < 1.6f && hash01(pxx, py / 2) < 0.8f) col = 0xFFD6F0F0;
                    else if (depth < 3.2f) col = 0xFF96D2DB;
                } else {
                    float edge = re - wx;
                    float wob = 1.2f * (float) Math.sin(wy * 0.11f + 2.1f) + 0.8f * (float) Math.sin(wy * 0.27f + 0.6f);
                    if (edge > Game.BANK_WIDTH + wob) continue;
                    if (edge < 2.2f) col = WET;
                    else if (edge < 6f) col = hash01(pxx, py / 2) < 0.7f ? SAND0 : 0xFF9E8A64;
                    else if (edge < 11f) col = hash01(pxx / 2, py / 2) < 0.65f ? SAND1 : SAND2;
                    else {
                        float vv = hash01(pxx / 2 + 17, py / 2 + 13);
                        col = vv < 0.45f ? 0xFF867656 : (vv < 0.8f ? 0xFF648C42 : 0xFFA6946C);
                    }
                    if (edge > 3f && edge < 14f && hash01(pxx / 4 + 19, py / 4 + 12) < 0.12f) {
                        col = hash01(pxx, py) < 0.5f ? 0xFF908C82 : 0xFF6C6A62;
                    }
                }
                px[py * w + pxx] = col;
            }
        }
        bg.setPixels(px, 0, w, 0, 0, w, h);
    }

    private int mapWBit() { return viewW; }

    private int[] roadBuf = null;

    private void paintRoadCell(Bitmap layer, int col, int row) {
        if (layer == null) return;
        float cxw = col * Game.ROAD_CELL + Game.ROAD_CELL * 0.5f;
        float cyw = row * Game.ROAD_CELL + Game.ROAD_CELL * 0.5f;
        int cpx = (int) (cxw * scale), cpy = (int) (cyw * scale);
        int radiusPx = (int) ((15f) * scale) + 2;
        int x0 = Math.max(0, cpx - radiusPx), x1 = Math.min(viewW - 1, cpx + radiusPx);
        int y0 = Math.max(0, cpy - radiusPx), y1 = Math.min(mapH - 1, cpy + radiusPx);
        if (x1 < x0 || y1 < y0) return;
        int bw = x1 - x0 + 1, bh = y1 - y0 + 1;
        if (roadBuf == null || roadBuf.length < bw * bh) roadBuf = new int[bw * bh];
        layer.getPixels(roadBuf, 0, bw, x0, y0, bw, bh);
        for (int yy = 0; yy < bh; yy++) {
            float wy = (y0 + yy) / scale;
            for (int xx = 0; xx < bw; xx++) {
                float wx = (x0 + xx) / scale;
                float dx = wx - cxw, dy = wy - cyw;
                float rr = 13.5f + 2.2f * (float) Math.sin(wx * 0.35f + wy * 0.2f)
                        + 1.5f * hash01((int) (wx / 2f) + 11, (int) (wy / 2f) + 17);
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > rr) continue;
                roadBuf[yy * bw + xx] = dirtColor(wx, wy, rr - dist);
            }
        }
        layer.setPixels(roadBuf, 0, bw, x0, y0, bw, bh);
    }

    // ================== 绘制 ==================
    @Override
    protected void onDraw(Canvas c) {
        if (game == null || bg == null) {
            c.drawColor(0xFF0A1016);
            return;
        }
        c.drawColor(0xFF0A1016);
        drawMap(c);
        drawHud(c);
        if (radialOpen) drawRadial(c);
        if (updateState != UPD_NONE && !panelHidden) drawUpdateOverlay(c);
        drawSystemToast(c);
    }

    private void drawMap(Canvas c) {
        c.save();
        c.clipRect(0, mapTop, viewW, mapBottom);
        c.drawBitmap(bg, 0, mapTop, null);
        if (roadLayer != null) c.drawBitmap(roadLayer, 0, mapTop, null);
        drawWaterShimmer(c);
        drawCreativeZone(c);
        drawDecals(c);
        drawEntities(c);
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
        for (int k = 0; k < 26; k++) {
            float wy = (k * 0.173f * worldH + timeSec * (5f + (k % 4) * 2f)) % (worldH - 20f) + 10f;
            float wr = Game.waterRight(wy);
            if (wr < 26f) continue;
            float wx = 4f + hash01(k * 13 + 1, 7) * (wr - 22f);
            float alpha = 0.35f + 0.25f * (float) Math.sin(timeSec * 1.8f + k * 1.3f);
            int a = (int) (clamp(alpha, 0f, 0.8f) * 255);
            fillPaint.setColor((a << 24) | 0xBFE9F2);
            float sx = wx * scale, sy = mapTop + wy * scale;
            c.drawRect(sx, sy, sx + 10f * scale, sy + Math.max(2f, 1.6f * scale), fillPaint);
        }
    }

    private void drawCreativeZone(Canvas c) {
        if (!creativeMode) return;
        float cellPx = Game.GRID * scale;
        int rows = (int) Math.ceil(worldH / Game.GRID);
        int cols = (int) Math.ceil(Game.WORLD_W / Game.GRID);
        strokePaint.setStrokeWidth(Math.max(1f, dp(0.8f)));
        for (int r = 0; r * Game.GRID < worldH; r++) {
            float cy = r * Game.GRID + Game.GRID * 0.5f;
            for (int col = 0; col < cols; col++) {
                float cx = col * Game.GRID + Game.GRID * 0.5f;
                if (cx < Game.landMinX(cy) + 4f || cx > Game.landMaxX(cy) - 4f) continue;
                if (!game.inBuildZone(cx, cy)) continue;
                float sx = col * Game.GRID * scale;
                float sy = mapTop + r * Game.GRID * scale;
                fillPaint.setColor(0x1B5BE07A);
                c.drawRect(sx, sy, sx + cellPx, sy + cellPx, fillPaint);
                strokePaint.setColor(0x5546D469);
                c.drawRect(sx + 1, sy + 1, sx + cellPx - 1, sy + cellPx - 1, strokePaint);
            }
        }
        // 范围信息标签
        String info = "建造范围 R=" + (int) game.zoneRadius()
                + " · 房屋 " + game.houseCount() + " · 人口 " + game.population()
                + " · 材料 " + (int) game.materials;
        drawPill(c, info, dp(8), mapTop + (rebuildVisible ? dp(100) : dp(56)), viewW - dp(16), dp(10.5f),
                0xCC0E1820, 0x885BE07A, C_TEXT, 255, false);
    }

    private void drawShadow(Canvas c, float wx, float wy, float widthWorld) {
        float w = widthWorld * scale;
        float sx = wx * scale;
        float sy = mapTop + wy * scale;
        dstRect.set(sx - w * 0.5f, sy - w * 0.14f, sx + w * 0.5f, sy + w * 0.12f);
        c.drawBitmap(shadowBmp, null, dstRect, pix);
    }

    private void drawSpriteW(Canvas c, String name, float wx, float wyBottom, float wWorld, int facing, Paint paint) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float wPx = wWorld * scale;
        float hPx = wPx * b.getHeight() / b.getWidth();
        drawBitmapAt(c, b, wx * scale, mapTop + wyBottom * scale, wPx, hPx, facing, paint);
    }

    private void drawSpriteH(Canvas c, String name, float wx, float wyBottom, float hWorld, int facing, Paint paint) {
        Bitmap b = sprites.get(name);
        if (b == null) return;
        float hPx = hWorld * scale;
        float wPx = hPx * b.getWidth() / b.getHeight();
        drawBitmapAt(c, b, wx * scale, mapTop + wyBottom * scale, wPx, hPx, facing, paint);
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
        for (int i = 0; i < 3; i++) {
            if (game.portalY[i] < worldH - 1f) obtainItem(1, null, i, game.portalY[i]);
        }
        for (int i = 0; i < game.decor.size(); i++) {
            Game.Decor d = game.decor.get(i);
            obtainItem(0, d, d.type, d.y);
        }
        for (int i = 0; i < game.buildings.size(); i++) {
            Game.Building b = game.buildings.get(i);
            obtainItem(2, b, b.type, b.y);
        }
        for (int i = 0; i < game.humans.size(); i++) {
            Game.Human h = game.humans.get(i);
            obtainItem(3, h, h.type, h.y);
        }
        for (int i = 0; i < game.zombies.size(); i++) {
            Game.Zombie z = game.zombies.get(i);
            obtainItem(4, z, z.type, z.y);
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
            }
        }
    }

    private void drawPortal(Canvas c, int idx) {
        float px = game.portalX[idx], py = game.portalY[idx];
        drawShadow(c, px, py, 66f);
        drawSpriteH(c, "graveyard", px, py, 70f, 1, pix);
        // 幽绿光晕
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.2f + idx);
        fillPaint.setColor(((int) (20 + pulse * 24) << 24) | 0x9CFF6A);
        c.drawCircle(px * scale, mapTop + (py - 22f) * scale, 30f * scale * (0.9f + pulse * 0.15f), fillPaint);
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
            c.drawCircle(b.x * scale, mapTop + (b.y - 24f) * scale, 26f * scale, fillPaint);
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
        int hv = h.variant % 4;
        if (hv < 0) hv = 0;
        if (h.type == Game.H_SOLDIER) name = "soldier_" + hv + (frame == 0 ? "_a" : "_b");
        else name = "villager_" + hv + (frame == 0 ? "_a" : "_b");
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

    private void drawHealthBar(Canvas c, float wx, float wyTop, float widthWorld, float frac) {
        float w = widthWorld * scale;
        float h = Math.max(dp(3.5f), 3.2f * scale * 0.55f);
        float x = wx * scale - w * 0.5f;
        float y = mapTop + wyTop * scale;
        fillPaint.setColor(0xCC000000);
        c.drawRect(x - 1, y - 1, x + w + 1, y + h + 1, fillPaint);
        fillPaint.setColor(frac > 0.5f ? 0xFF62D86B : (frac > 0.25f ? 0xFFE8C24A : 0xFFE45A4F));
        c.drawRect(x, y, x + w * clamp(frac, 0f, 1f), y + h, fillPaint);
    }

    private void drawDecals(Canvas c) {
        for (int i = 0; i < game.decals.size(); i++) {
            Game.Decal d = game.decals.get(i);
            float sx = d.x * scale, sy = mapTop + d.y * scale;
            int alpha = 255;
            if (d.life >= 0f && d.life < 2f) alpha = (int) (255 * clamp(d.life / 2f, 0f, 1f));
            if (alpha <= 0) continue;
            if (d.kind == Game.DECAL_BLOOD_RED || d.kind == Game.DECAL_BLOOD_GREEN) {
                String name = d.kind == Game.DECAL_BLOOD_RED ? "blood_red" : "blood_green";
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                c.save();
                c.rotate((float) Math.toDegrees(d.rotation), sx, sy);
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wPx = 26f * scale;
                float hPx = wPx * b.getHeight() / b.getWidth();
                dstRect.set(sx - wPx * 0.5f, sy - hPx * 0.5f, sx + wPx * 0.5f, sy + hPx * 0.5f);
                c.drawBitmap(b, null, dstRect, p);
                c.restore();
            } else if (d.kind == Game.DECAL_CORPSE_HUMAN || d.kind == Game.DECAL_CORPSE_ZOMBIE) {
                String name = d.kind == Game.DECAL_CORPSE_HUMAN ? "corpse_human" : "corpse_zombie";
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                c.save();
                c.rotate((float) Math.toDegrees(d.rotation), sx, sy);
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wPx = 26f * scale;
                float hPx = wPx * b.getHeight() / b.getWidth();
                dstRect.set(sx - wPx * 0.5f, sy - hPx * 0.6f, sx + wPx * 0.5f, sy + hPx * 0.4f);
                c.drawBitmap(b, null, dstRect, p);
                c.restore();
            } else if (d.kind == Game.DECAL_RUIN) {
                String name = RUIN_SPRITES[d.ruinType];
                Bitmap b = sprites.get(name);
                if (b == null) continue;
                Paint p = new Paint(pix);
                p.setAlpha(alpha);
                float wWorld = Game.B_SPRITE_W[d.ruinType] * 1.05f;
                float hPx = wWorld * scale * b.getHeight() / b.getWidth();
                dstRect.set(sx - wWorld * scale * 0.5f, sy - hPx, sx + wWorld * scale * 0.5f, sy);
                c.drawBitmap(b, null, dstRect, p);
            }
        }
    }

    private void drawProjectiles(Canvas c) {
        for (int i = 0; i < game.projectiles.size(); i++) {
            Game.Projectile p = game.projectiles.get(i);
            float sx = p.x * scale, sy = mapTop + p.y * scale;
            if (p.kind == Game.PROJ_ARROW) {
                Bitmap b = sprites.get("arrow");
                if (b == null) continue;
                float wPx = 22f * scale;
                float hPx = wPx * b.getHeight() / b.getWidth();
                c.save();
                c.translate(sx, sy);
                c.rotate((float) Math.toDegrees(p.angle));
                dstRect.set(-wPx * 0.5f, -hPx * 0.5f, wPx * 0.5f, hPx * 0.5f);
                c.drawBitmap(b, null, dstRect, pix);
                c.restore();
            } else {
                String name = (((int) (timeSec * 9f)) & 1) == 0 ? "acid_a" : "acid_b";
                drawIconCentered(c, name, sx, sy, 18f * scale, 255);
            }
        }
    }

    private void drawParticles(Canvas c) {
        for (int i = 0; i < game.particles.size(); i++) {
            Game.Particle p = game.particles.get(i);
            float alpha = clamp(p.life / p.maxLife, 0f, 1f);
            float sx = p.x * scale, sy = mapTop + p.y * scale;
            if (p.kind == Game.PART_DUST) {
                drawIconCentered(c, "smoke", sx, sy, 16f * p.size * scale, (int) (alpha * 190));
            } else if (p.kind == Game.PART_SPARK) {
                drawIconCentered(c, "spark", sx, sy, 14f * scale, (int) (alpha * 255));
            } else {
                int col = p.kind == Game.PART_ICHOR ? 0xFF9ACB4A : 0xFFFFB24A;
                fillPaint.setColor((((int) (alpha * 255)) << 24) | (col & 0xFFFFFF));
                float sz = 3.2f * scale;
                c.drawRect(sx - sz * 0.5f, sy - sz * 0.5f, sx + sz * 0.5f, sy + sz * 0.5f, fillPaint);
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
            int col = t.style == 0 ? C_GOLD : C_BAD;
            textPaint.setColor((alpha << 24) | (col & 0xFFFFFF));
            c.drawText(t.text, t.x * scale, mapTop + t.y * scale, textPaint);
            textPaint.clearShadowLayer();
        }
    }

    private void drawMessageBanner(Canvas c) {
        if (game.messageTime <= 0f || game.message == null || game.message.length() == 0) return;
        int alpha = 255;
        if (game.messageTime < 0.4f) alpha = (int) (255 * clamp(game.messageTime / 0.4f, 0f, 1f));
        float top = mapTop + (rebuildVisible ? dp(54) : dp(10));
        drawPill(c, game.message, dp(10), top, viewW - dp(20), dp(12f),
                0xDD0F171F, 0xDDFFD76A, C_TEXT, alpha, true);
    }

    /** 画一个自适应换行的圆角提示条，返回占用高度。 */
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
        // 模式按钮
        float bw = dp(66), bh = dp(64);
        modeRect.set(viewW - dp(8) - bw, mapBottom - dp(8) - bh, viewW - dp(8), mapBottom - dp(8));
        fillPaint.setColor(0xE615212C);
        c.drawRoundRect(modeRect, dp(8), dp(8), fillPaint);
        strokePaint.setColor(creativeMode ? C_GOLD : 0xAA44586A);
        strokePaint.setStrokeWidth(creativeMode ? dp(2.2f) : dp(1.4f));
        c.drawRoundRect(modeRect, dp(8), dp(8), strokePaint);
        drawIconCentered(c, "hammer", modeRect.centerX(), modeRect.top + dp(24), dp(28), 255);
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(10f));
        textPaint.setColor(creativeMode ? C_GOLD : C_TEXT);
        c.drawText(creativeMode ? "创造中" : "建造模式", modeRect.centerX(), modeRect.bottom - dp(8), textPaint);
    }

    private void drawTopBar(Canvas c) {
        fillPaint.setColor(C_PANEL);
        c.drawRect(0, 0, viewW, topBarH, fillPaint);
        fillPaint.setColor(0xFF394C5D);
        c.drawRect(0, topBarH - Math.max(2f, dp(1.5f)), viewW, topBarH, fillPaint);

        float contentTop = insetTop;
        float midY = contentTop + (topBarH - insetTop) * 0.5f;
        textPaint.setTypeface(boldFace);
        textPaint.setShadowLayer(dp(1.2f), 0, dp(1f), 0xAA000000);

        // 左：金币 / 材料
        drawIconCentered(c, "coin", dp(20), midY - dp(12), dp(19), 255);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(15f));
        textPaint.setColor(C_GOLD);
        String gs = String.valueOf((int) game.gold);
        c.drawText(gs, dp(33), midY - dp(6), textPaint);
        float gw = textPaint.measureText(gs);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(C_MUTED);
        c.drawText("+" + String.format("%.1f", game.incomePerSec()) + "/秒", dp(36) + gw, midY - dp(6), textPaint);

        drawIconCentered(c, "wood", dp(20), midY + dp(12), dp(19), 255);
        textPaint.setTextSize(dp(15f));
        textPaint.setColor(0xFFE8D3A8);
        String ms = String.valueOf((int) game.materials);
        c.drawText(ms, dp(33), midY + dp(18), textPaint);
        float mw = textPaint.measureText(ms);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(C_MUTED);
        c.drawText("+" + String.format("%.1f", game.materialIncomePerSec()) + "/秒", dp(36) + mw, midY + dp(18), textPaint);

        // 中：波次与倒计时
        float cx = viewW * 0.5f;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(14.5f));
        textPaint.setColor(C_TEXT);
        if (game.wave == 0) c.drawText("准备迎战", cx, midY - dp(4), textPaint);
        else c.drawText("第 " + game.wave + " 波", cx, midY - dp(4), textPaint);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(game.isWaveSpawning() ? C_BAD : C_MUTED);
        String sub = game.isWaveSpawning() ? "僵尸来袭中"
                : (game.wave == 0 ? "首波 " + (int) Math.ceil(game.nextWaveIn) + "s"
                : "下一波 " + (int) Math.ceil(Math.max(0, game.nextWaveIn)) + "s");
        c.drawText(sub, cx, midY + dp(13), textPaint);

        // 右：更新按钮
        float uw = dp(56), uh = dp(34);
        updateBtnRect.set(viewW - dp(10) - uw, midY - uh * 0.5f, viewW - dp(10), midY + uh * 0.5f);
        fillPaint.setColor(0xFF1B2B3A);
        c.drawRoundRect(updateBtnRect, dp(6), dp(6), fillPaint);
        strokePaint.setColor(0xFF4A6379);
        strokePaint.setStrokeWidth(dp(1.3f));
        c.drawRoundRect(updateBtnRect, dp(6), dp(6), strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(C_TEXT);
        c.drawText("更新", updateBtnRect.centerX(), updateBtnRect.centerY() + dp(4), textPaint);

        // 重建市政厅按钮
        rebuildVisible = game.townHallDestroyed;
        if (rebuildVisible) {
            float rw = dp(178), rh = dp(36);
            rebuildRect.set(cx - rw * 0.5f, mapTop + dp(8), cx + rw * 0.5f, mapTop + dp(8) + rh);
            boolean can = game.gold >= Game.TOWN_HALL_REBUILD_COST;
            fillPaint.setColor(0xE6301C16);
            c.drawRoundRect(rebuildRect, dp(8), dp(8), fillPaint);
            strokePaint.setColor(can ? C_GOLD : 0xFF7A5A52);
            strokePaint.setStrokeWidth(dp(1.8f));
            c.drawRoundRect(rebuildRect, dp(8), dp(8), strokePaint);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(can ? C_GOLD : 0xFFC49B90);
            c.drawText("重建市政厅 " + (int) Game.TOWN_HALL_REBUILD_COST + " 金", rebuildRect.centerX(),
                    rebuildRect.centerY() + dp(4.5f), textPaint);
        }
        textPaint.clearShadowLayer();
    }

    private void drawBottomBar(Canvas c) {
        fillPaint.setColor(C_PANEL);
        c.drawRect(0, mapBottom, viewW, viewH, fillPaint);
        fillPaint.setColor(0xFF394C5D);
        c.drawRect(0, mapBottom, viewW, mapBottom + Math.max(2f, dp(1.5f)), fillPaint);

        float margin = dp(8), gap = dp(6);
        float cardW = (viewW - 2 * margin - 3 * gap) / 4f;
        float cardH = dp(104);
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
            drawIconCentered(c, CARD_SPRITES[i], r.centerX(), r.top + dp(30), dp(40), afford ? 255 : 110);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(afford ? C_TEXT : 0xFF8C9BAA);
            c.drawText(Game.B_NAMES[type], r.centerX(), r.top + dp(69), textPaint);
            float tw = textPaint.measureText(String.valueOf(Game.B_COST[type]));
            textPaint.setTextSize(dp(12f));
            float costW = tw + dp(16);
            drawIconCentered(c, "coin", r.centerX() - costW * 0.5f + dp(6), r.top + dp(86), dp(13), afford ? 255 : 130);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(String.valueOf(Game.B_COST[type]), r.centerX() - costW * 0.5f + dp(15), r.top + dp(90), textPaint);
        }

        // 底部提示（含时代与工具）
        String hint;
        if (creativeMode) hint = "创造模式：长按绿色地块 → 滑动选择建造（材料建造）";
        else hint = Game.ERA_NAMES[game.era] + "·" + Game.ERA_TOOLS[game.era] + "  |  选卡片点空地 · 点地面设士兵集结点";
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(C_MUTED);
        float hintY = top + cardH + dp(20);
        float maxW = viewW - dp(16);
        float ts = dp(10.5f);
        textPaint.setTextSize(ts);
        float tw = textPaint.measureText(hint);
        if (tw > maxW) {
            ts = ts * maxW / tw;
            textPaint.setTextSize(ts);
        }
        c.drawText(hint, viewW * 0.5f, hintY, textPaint);
    }

    // ================== 创造模式轮盘 ==================
    private void openRadial() {
        pressing = false;
        if (game == null) return;
        float wx = downX / scale;
        float wy = (downY - mapTop) / scale;
        wx = clamp(wx, 0f, Game.WORLD_W);
        wy = clamp(wy, 0f, worldH - 0.01f);
        int col = (int) (wx / Game.GRID);
        int row = (int) (wy / Game.GRID);
        float cxw = col * Game.GRID + Game.GRID * 0.5f;
        float cyw = row * Game.GRID + Game.GRID * 0.5f;
        if (cyw > worldH || cxw > Game.WORLD_W || cxw < Game.landMinX(cyw) + 4f
                || cxw > Game.landMaxX(cyw) - 4f) {
            game.say("这里不能建造");
            return;
        }
        if (!game.inBuildZone(cxw, cyw)) {
            game.say("超出建造范围（多建民居、增加人口可扩大范围）");
            return;
        }
        radialCol = col;
        radialRow = row;
        radialCellWX = cxw;
        radialCellWY = cyw;
        float marginX = dp(110);
        float marginY = dp(146);
        float px = cxw * scale;
        float py = mapTop + cyw * scale;
        if (viewW < 2 * marginX) radialCx = viewW * 0.5f;
        else radialCx = clamp(px, marginX, viewW - marginX);
        if (mapH < 2 * marginY) radialCy = (mapTop + mapBottom) * 0.5f;
        else radialCy = clamp(py, mapTop + marginY, mapBottom - marginY);
        radialItemPx = dp(72);
        radialSelected = -1;
        radialOpen = true;
    }

    private void updateRadialSelection(float fx, float fy) {
        float dx = fx - radialCx, dy = fy - radialCy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < dp(18)) { radialSelected = -1; return; }
        double deg = Math.toDegrees(Math.atan2(dy, dx));
        double a = (deg + 90 + 360) % 360;
        radialSelected = ((int) Math.floor((a + 45) / 90)) % 4;
    }

    private void drawRadial(Canvas c) {
        fillPaint.setColor(0x77000000);
        c.drawRect(0, 0, viewW, viewH, fillPaint);
        // 高亮地块
        float sx = radialCol * Game.GRID * scale;
        float sy = mapTop + radialRow * Game.GRID * scale;
        float cell = Game.GRID * scale;
        fillPaint.setColor(0x44FFD76A);
        c.drawRect(sx, sy, sx + cell, sy + cell, fillPaint);
        strokePaint.setColor(C_GOLD);
        strokePaint.setStrokeWidth(dp(2.5f));
        c.drawRect(sx, sy, sx + cell, sy + cell, strokePaint);

        // 环形底
        fillPaint.setColor(0xE60E1820);
        c.drawCircle(radialCx, radialCy, dp(108), fillPaint);
        strokePaint.setColor(0xAAFFD76A);
        strokePaint.setStrokeWidth(dp(2.2f));
        c.drawCircle(radialCx, radialCy, dp(108), strokePaint);
        fillPaint.setColor(0xCC0A1118);
        c.drawCircle(radialCx, radialCy, dp(26), fillPaint);

        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(-90 + i * 90);
            float ix = radialCx + (float) Math.cos(ang) * radialItemPx;
            float iy = radialCy + (float) Math.sin(ang) * radialItemPx;
            int type = SPECIAL_TYPES[i];
            boolean sel = radialSelected == i;
            boolean afford = game.materials + 0.001f >= Game.B_MAT_COST[type];
            float rad = dp(30) * (sel ? 1.1f : 1f);
            fillPaint.setColor(sel ? 0xE62A5D3F : 0xDD14222E);
            c.drawCircle(ix, iy, rad, fillPaint);
            strokePaint.setColor(sel ? C_GOLD : 0xFF4A6076);
            strokePaint.setStrokeWidth(sel ? dp(2.8f) : dp(1.8f));
            c.drawCircle(ix, iy, rad, strokePaint);
            drawIconCentered(c, BUILDING_SPRITES[type], ix, iy - dp(2), dp(36), afford ? 255 : 110);
            textPaint.setTypeface(boldFace);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setShadowLayer(dp(1.3f), 0, dp(1f), 0xCC000000);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(afford ? C_TEXT : 0xFF8C9BAA);
            c.drawText(Game.B_NAMES[type], ix, iy + rad + dp(12), textPaint);
            String cost = Game.B_MAT_COST[type] + " 材料";
            textPaint.setTextSize(dp(9.5f));
            textPaint.setColor(afford ? C_GOLD : C_BAD);
            c.drawText(cost, ix, iy + rad + dp(25), textPaint);
            textPaint.clearShadowLayer();
        }
        // 顶部提示
        textPaint.setTypeface(boldFace);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11f));
        textPaint.setColor(C_MUTED);
        float tipY = Math.max(mapTop + dp(24), radialCy - dp(130));
        c.drawText("按住并滑动选择 · 松手建造 · 滑回中心取消", radialCx, tipY, textPaint);
    }

    // ================== 更新相关 ==================
    public void showToast(String s) {
        systemToast = s;
        systemToastUntil = SystemClock.uptimeMillis() + 2800L;
        invalidate();
    }

    private void drawSystemToast(Canvas c) {
        if (systemToast == null || SystemClock.uptimeMillis() > systemToastUntil) return;
        drawPill(c, systemToast, dp(10), mapTop + dp(10), viewW - dp(20), dp(12f),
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

    public void onUpdateNone(boolean manual) {
        if (manual) showToast("已是最新版本");
    }

    public void onUpdateCheckError(String msg, boolean manual) {
        if (manual) showToast("检查更新失败：" + msg);
    }

    public void onUpdateProgress(int pct, String note) {
        updateState = UPD_DOWNLOADING;
        if (pct >= 0) updateProgress = pct;
        if (note != null && note.length() > 0) updateNote = note;
        invalidate();
    }

    public void onUpdateDownloaded() {
        updateState = UPD_READY;
        panelHidden = false;
        updateProgress = 100;
        invalidate();
    }

    public void onUpdateError(String msg) {
        updateState = UPD_ERROR;
        panelHidden = false;
        updateError = msg == null ? "未知错误" : msg;
        invalidate();
    }

    public void onUpdateInstalling() {
        updateState = UPD_NONE;
        panelHidden = false;
        showToast("已拉起系统安装器，请按提示完成安装");
    }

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
        int maxLines = 5;
        for (int i = 0; i < lines.size() && i < maxLines; i++) {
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
        // 主按钮
        String primaryLabel = null;
        if (updateState == UPD_AVAILABLE) primaryLabel = "立即更新";
        else if (updateState == UPD_READY) primaryLabel = "安装";
        else if (updateState == UPD_ERROR) primaryLabel = "重试下载";
        if (updateState == UPD_DOWNLOADING) primaryLabel = "下载中…";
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
        if (creativeMode) {
            game.say("创造模式：长按范围内的地块，滑动选择特殊建筑");
            game.messageTime = 2.8f;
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
            case MotionEvent.ACTION_DOWN:
                if (updateBtnRect.contains(x, y)) {
                    if (host != null) host.checkUpdate(true);
                    return true;
                }
                if (rebuildVisible && rebuildRect.contains(x, y)) {
                    game.rebuildTownHall();
                    return true;
                }
                if (modeRect.contains(x, y)) {
                    toggleCreative();
                    return true;
                }
                for (int i = 0; i < 4; i++) {
                    if (cardRects[i].contains(x, y)) {
                        selectCard(i);
                        return true;
                    }
                }
                if (y >= mapTop && y < mapBottom) {
                    downX = x; downY = y;
                    if (creativeMode) {
                        pressing = true;
                        pressStartNs = System.nanoTime();
                        radialOpen = false;
                    } else {
                        mapDown = true;
                        mapMoved = false;
                    }
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (radialOpen) {
                    updateRadialSelection(x, y);
                } else if (pressing) {
                    float dx = x - downX, dy = y - downY;
                    if (dx * dx + dy * dy > dp(12) * dp(12)) pressing = false;
                } else if (mapDown) {
                    float dx = x - downX, dy = y - downY;
                    if (dx * dx + dy * dy > dp(12) * dp(12)) mapMoved = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (radialOpen) {
                    updateRadialSelection(x, y);
                    int sel = radialSelected;
                    float wx = radialCellWX, wy = radialCellWY;
                    radialOpen = false;
                    pressing = false;
                    if (sel >= 0) {
                        game.tryPlaceSpecial(SPECIAL_TYPES[sel], wx, wy);
                    }
                    return true;
                }
                if (pressing) {
                    pressing = false;
                    return true;
                }
                if (mapDown) {
                    mapDown = false;
                    if (!mapMoved) {
                        float wx = x / scale;
                        float wy = (y - mapTop) / scale;
                        if (selectedCard >= 0) {
                            game.tryPlace(CARD_TYPES[selectedCard], wx, wy);
                        } else {
                            game.setRally(wx, wy);
                        }
                    }
                    return true;
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressing = false;
                radialOpen = false;
                mapDown = false;
                return true;
        }
        return super.onTouchEvent(e);
    }
}
