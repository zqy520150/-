# 交接文档 —《僵尸与帝国》（给新会话的 AI）

## 一句话
安卓原生 Java 像素风横屏大世界半塔防游戏。玩家在海洋包围的多块大陆上经营人类文明，抵御僵尸潮，砍树建屋、种树、采浆果、畜牧打猎、航海远征殖民。**没有任何会导致游戏失败的机制**（市政厅被毁可用木材重建）。

## 关键路径与权限
- 项目目录：`/root/workspace/zombies-empire`（git 仓库，分支 `main`，已推送）
- GitHub 仓库：`https://github.com/zqy520150/-`（仓库名就是一个减号 `-`）
- GitHub token：`/root/.dsh/secrets/gh502`（细粒度 PAT，已对 `zqy520150/-` 开 Contents + Releases 读写；**不要把 token 打印出来**）
  - 推送：`TOK=$(cat /root/.dsh/secrets/gh502); git push "https://x-access-token:${TOK}@github.com/zqy520150/-.git" main`
  - 若 git 协议网络超时，可用 GitHub API（之前用过 git/trees+blobs+commits 更新 refs/heads/main）。
- 签名：`/root/.dsh/secrets/zombie-empire.jks`，别名 `zombieempire`，密码在 `/root/.dsh/secrets/ze-ks-pass`；也可用环境变量 `ZE_KEYSTORE`/`ZE_KS_PASS`/`ZE_KS_ALIAS`。
- 打包：`bash build.sh <versionName> <versionCode>` → `dist/ZombiesAndEmpire-<ver>.apk`（会改写 AndroidManifest 的版本号）。
- 发布：`bash publish.sh <versionName> <versionCode> "更新说明"` → 自动打包并创建 GitHub Release、上传 APK。
- 安装包同时复制到手机：`/sdcard/Download/僵尸与帝国-v<ver>.apk` 和 `/sdcard/Download/DSH-Go/僵尸与帝国-v<ver>.apk`（用户直接点开安装）。
- 最新已发布：**v0.5.0 / versionCode 10**（观察者模式、时代装备、士兵巡逻、岩石地形、48 大陆大沙盒）。APK 约 190KB。

## 测试
```bash
cd /root/workspace/zombies-empire
mkdir -p tests/out
javac -d tests/out src/com/zqy/zombieempire/World.java src/com/zqy/zombieempire/Game.java src/com/zqy/zombieempire/VersionUtil.java tests/GameTest.java
java -cp tests/out com.zqy.zombieempire.GameTest
```
当前 **149 项全部通过**。`tests/WorldDebug.java`、`tests/WorldRender.java` 可生成世界生成检查图（`tools/preview/world_tiles.png` 等）。

## 架构
- 纯 Java 引擎（不依赖 Android，便于测试）：
  - `World.java`：大世界生成。**v0.5：448×264 格**，每格 24 世界单位（10752×6336）。**48 块大陆**（`CONTINENTS=48`，8×6 网格程序化：主椭圆+小陆块+warp 噪声）；外圈海洋；`landCells[ci]` 存每块大陆陆地格列表（河流/殖民点/墓地播种都基于它）。地形 byte：DEEP/OCEAN/SHALLOW/RIVER/BEACH/GRASS/FOREST/ROCK/GRAVE/BRIDGE。河流每大陆 2 条（每 4 块 3 条）从内陆高处按 coastDist BFS 流回海洋；清理孤立浅海 + `removeTinyIslands(24)` 清 <24 格碎岛；海面小岛 `continent=-1`。每大陆 2 个墓地、1 个推荐殖民点。种子可复现；`new World` 约 100ms（桌面）、`new Game` 约 50ms。
  - `Game.java`：全部玩法。
    - **开局**：`awaitingMain=true`，木材 0、食物 30、无任何建筑/人类；玩家必须先调 `tryPlaceMain(x,y)` 免费放主建筑（故土大陆草地/森林），之后出现 3 村民+1 士兵，`nextWaveIn=30`；此前不刷僵尸、不消耗食物。
    - **资源**：只有木材 `materials` 和食物 `food`，没有金币、没有每秒被动收入。所有建筑价格在 `B_COST`（基础建筑草木）与 `B_MAT_COST`（特殊建筑）；`materials` 唯一来源是村民砍树（`woodPerTree()` = 6 + 2×伐木场(最多2) 再乘时代工具系数，四舍五入）；`food` 来源：村民采浆果 +2、农田收获 +4、牧场收获 +3、猎人打猎（A_FOOD_YIELD × 工具系数，浮点）；人口每秒消耗 `population*0.06` 食物，食物 <5 时民居/兵营停添人（不饿死、不失败）。
    - **村民状态机** `jobState`：0 找活、1→2 砍树、3→4 捡种子/种树、5→6 去农田/牧场收获、7→8 采浆果；有僵尸靠近(88)会打断工作逃跑。**找活优先级（v0.4.2）**：饿(食物<28)先去最近的浆果/食物建筑 → **先砍最近的成材树(460)** → 附近种子 → 食物来源 → 远处种子 → 闲逛（原先是种子优先，种子越掉越多会导致只种树不砍树）。**防卡死（v0.4.2）**：没有寻路，走向目标时 1.4 秒内位移 <5 就放弃目标并把该目标 `avoidUntil = gameTime+25s` 拉黑（Tree/Seed/Berry/Building 都有 `avoidUntil` 字段），去干别的；选目标前用 `walkableLine()` 过滤隔海目标；种树点按 12~92 单位环形搜索最近的直线可达草地点；`moveHuman()` 卡在水边是原来的“村民不砍树”根因。
    - **树/种子/浆果**：`trees`（Tree：x,y,grow,big,alive,chops,shake,falling,fallT,hurtFlash）、`seeds`、`berries`（regen 冷却 26s）。砍 3 下倒树，每砍一下树身白光，砍满后先旋转倒下 0.55s 再消失，必掉 1–2 颗种子；**v0.5 不再每棵留树桩**（`finishFellTree` 不再 add stump，`seedDecor` 160 个装饰只有灌丛/石头/骨头，开局无树桩）；种下树苗 26 秒长成。树绘制高度 big 64 / small 44 世界单位。
    - **轮盘建筑**（建造模式 `SPECIAL_TYPES` 共 10 个）：四种基础建筑 `HOUSE`(15木)、`FARM`(18木)、`TOWER`(25木)、`BARRACKS`(35木) + 六种特殊建筑 `LUMBER_CAMP`(20木，砍树每棵 +2)、`RANCH`(25木，定期养牲畜)、`HUNTER_LODGE`(20木，出猎人自动猎野生动物)、`DOCK`(25木，必须建在已殖民大陆海边)、`BARRICADE`(10木，高血路障)、`BRAZIER`(15木，灼烧附近僵尸)。`wheelCost(type)` 统一取价；`wheelPlacementError()/tryPlaceWheel()` 统一入口。`QUARRY` 仍在建筑枚举里但不在轮盘中，未使用。
    - **基础建筑**：箭塔 25 木（射程 200 世界单位，0.9s 一发 13×工具系数）、兵营 35 木（食物≥5 每 11s 出士兵至每营 2 名）、民居 15 木（食物≥5 每 13s 添村民，每户 2 名上限16）、农田 18 木（食物来源）。所有建造只能在**已殖民大陆**（`continentActive[]`）；主建筑以外不能直接建市政厅。
    - **时代**：旧石器→新石器→青铜→铁器，条件 `ERA_POP_REQ`/`ERA_HOUSE_REQ`；`ERA_TOOL_MUL` 提高砍树/采集/战绩。`houseCount()` 计入 HOUSE/LUMBER/QUARRY/RANCH/HUNTER_LODGE。
    - **建造范围**：`zoneRadius() = 95 + 房屋数×12 + 人口×2.5`（上限200）；锚点=存活的市政厅和房屋类建筑。`inBuildZone(x,y)`。
    - **僵尸（v0.4 无波次）**：4 种（行尸/疾行者/巨尸/喷吐者）+ `level` Lv.1–6（每级 +16% 血、+12% 伤害）。没有波次/倒计时；已殖民大陆的僵尸聚落（`nestLevel[portal]`，每约 80 秒 +1 级，≤6）按 `nestSpawnTimer` 一个个慢慢出怪（Lv.2+ 出疾行者、Lv.3+ 巨尸、Lv.4+ 喷吐者；出怪间隔 16s 起随等级缩短到约 4.5s）。同屏上限 64。僵尸只会从已殖民大陆的墓地刷出、只追同大陆目标、不会下海。被咬死的村民 35% 1.6s 后爬起成行尸；感染者不计击杀。**v0.4.2 索敌范围**：每只僵尸有 `homeX/homeY`（出生点=聚落），只在 `ZOMBIE_SIGHT=230` 内索敌、目标离 home 超过 `ZOMBIE_LEASH=320` 或离自己超过 230×1.7 就放弃；没目标时回聚落 55 单位内待着（不再全图追杀村民）。玩家的集结点/新建筑放到聚落附近、或僵尸在殖民地旁生成/感染时才会打起来。
    - **士兵（v0.4.2 + v0.5 巡逻）**：哨位 = 玩家点的集结点（同大陆）否则兵营/市政厅；只在哨位 `SOLDIER_SIGHT=250` 内找僵尸、追击不超过 `SOLDIER_LEASH=190`，不再跨图冲向僵尸；僵尸逼近哨位时会就地迎战。**v0.5**：没目标时 `updateSoldierPatrol()` 在哨位周围 40~115 随机巡逻点慢速走动（0.42×速度），不再原地站桩。猎人只自卫（100 内僵尸）+ 打猎（360 内野生动物）。
    - **观察者模式数据（v0.5）**：`Game.buildingSummary(Building)`（按类型返回真实数值：耐久/造价/作用/周期/射程/每分钟伤害/范围/上限/当前计数/重建价等）、`humanSummary(Human)`（生命/速度/工具/武器/伤害/攻击间隔/守备/归属/`humanStatus`）、`zombieSummary(Zombie)`（种类/等级/生命/速度/攻击/间隔/武器/`zombieStatus`/离出生点）。`ERA_SOLDIER_GEAR = {"石矛 · 兽皮衣","磨制石矛 · 麻布衣","青铜剑 · 青铜甲","铁剑 · 铁甲"}` 与士兵贴图一致；`H_NAMES`/`Z_NAMES`/`Z_WEAPONS`。
    - **墓地远离**：`relocatePortalsAway(cx,cy,continent)` 在主建筑落成/新殖民地建立时把该大陆墓地挪到离殖民地尽可能远处（目标≥520，受大陆大小限制）。
    - **动物**：鹿/野猪/野兔（野生，会逃跑）、牛/羊/鸡（牧场家畜）。`faceHold` 0.3s 朝向保持 + 逃跑滞回（68 进入、118 退出 + 200 硬退出）防鬼畜抖动。
    - **航海远征**：有 DOCK 且仍有未殖民大陆时右侧出现“远征”按钮；消耗 50 木材+30 食物；`ships` 从最近码头直线驶向 `world.site[c]`，到达后 `foundColony` 建一座市政厅 + 3 村民 + 1 士兵（不预建其它），并把该大陆墓地挪远；`focusPending` 会让镜头移过去。
    - **土路**：开局随主建筑 `initRoads()` 只在市政厅附近修十字小径（v0.4.1 起不再铺一条通往僵尸墓地的长路）；村民每 2.4–3.8s 免费朝最近的人类建筑延长土路（`MAX_ROAD_CELLS=280`；**v0.4.2 起不再扣木材**，这是之前“木材莫名减少”的原因）；人类在 road 格上移速 ×1.4（`humanSpeedMul`）；跨河 road 格变 BRIDGE（绘制 tile_bridge）。
- `GameView.java`（约 1300 行）：
  - 全屏地图、无 HUD 长条大黑框。镜头：`camX/camY` 世界中心、`zoom` 0.35–2.6、`ppu = (viewW/1000)*zoom`；单指拖动平移、双指捏合缩放。
  - 世界底图（v0.5 分块）：不再整张烘焙；`chunkCache`（LRU 96 块）按 **8×8 格一块**懒生成 256×256 RGB_565（`chunkBitmap(cx,cy)`，`BG_TILE_PX=32`），`drawMap` 只画可见块；生成块时若 `game.onRoadCell` 为真直接画 dirt/bridge 瓦片（缓存淘汰后土路也不会丢）；土路事件 `drainRoadEvents()` 仍会即时 `paintRoadTile()` 改对应块。小地图 `minimapBmp` 为 448×264 ARGB（约 0.47MB），由 World.terrainColor 生成。
  - 极简 HUD：左上木材/食物胶囊 + 时代/人口小字（v0.4 资源从底部上移）；顶部中间只在有事件时显示消息胶囊（无波次胶囊/倒计时）；右上“设置”按钮、下方小地图（可点跳转）以及 `− + 城` 小按钮；右下“建造/退出”按钮 + 左侧 **“观察”按钮**（v0.5，`observeRect`，眼睛图标），有码头时其上是“远征”按钮；底部中间轻量提示文字。**底部四个建造卡片已删除**（v0.4），全部建筑都在轮盘里。
  - **观察者模式（v0.5）**：`observeMode`/`toggleObserve()`/`pickObserve()`/`drawObserver()`；和建造模式互斥、游戏不暂停；单指点击建筑/人类/僵尸选中（`obsBuilding/obsHuman/obsZombie`），点空白取消，拖动仍平移、双指缩放；左上浮动面板（`observePanelRect` 挡住点击）标题“观察者模式”，实时显示 `game.buildingSummary/humanSummary/zombieSummary` 并自动换行/截断。士兵贴图按 `game.era` 选 `soldier_e{0..3}_v{0..3}_{a,b}`（`HUMAN_SPRITES` 加载 42 个名字）。
  - **六边形建造范围**：`Game.HEX_R=27`，尖顶 axial 坐标系（`worldToHex`/`hexCenterX/Y`），进入建造模式才绘制，按 `inBuildZone` 且 `world.isBuildable` 过滤；**长按 330ms** 触发 `openRadialAt()`，取六边形中心并弹出 **10 项轮盘**（每个图标下方显示木材价；`ACTION_MOVE` 选扇区，`ACTION_UP` 调 `game.tryPlaceWheel(Game.SPECIAL_TYPES[sel], hx, hy)`；滑回中心取消；轻点不弹轮盘，拖动仍平移）。`step()` 里检查 `pressing` 计时。
  - **设置/关于**：`settingsOpen/aboutOpen`，设置里有“检查更新”（调 `host.checkUpdate(true)`，应用内网络检查）、“关于我们”（版本、简介、仓库）、关闭；关于页从 PackageManager 取 versionName。
  - **更新弹窗**：`UpdateInfo`/`Updater` 走 GitHub API（repo `zqy520150/-`）；三种镜像前缀 `ghfast.top`/`gh-proxy.com`/`ghproxy.net` + 直连，写入 cache 后校验 zip，`PackageInstaller` 安装（`InstallActivity` 回调），需要用户系统确认/未知来源权限，**不会跳浏览器**。
- 所有精灵由 `loadSprites()` 读 `assets/sprites/<name>.png`；**新增素材必须加入 `ALL_SPRITES`**（或 HUMAN_SPRITES）否则运行时拿不到位图。v0.5 新增：时代士兵 `soldier_e{0..3}_v{0..3}_{a,b}`（32 张，由 `make_soldier_era(frame, era)` + `make_variants()` 生成），岩石瓦片 `tile_rock_0/1` 由 `make_rock_tile(seed)` 生成（深色石缝+岩块高光阴影+裂纹+苔藓）。
  - 海面波光 `drawWaterShimmer()` 固定在世界 96 单位网格上缓慢明暗（不再按秒随机跳位置）；`World` 生成时 `removeTinyIslands(24)` 清掉 <24 格碎岛，海面小岛 `continent=-1`（不再占用 3/4 越界编号）；`MainActivity` 通过反射设置 `layoutInDisplayCutoutMode`（SHORT_EDGES/ALWAYS）铺满刘海屏；`onApplyWindowInsets()` 变化只更新安全边距并重绘，**不再调用 `layoutWorld()` 重置世界**。
- `MainActivity.java`：全屏沉浸、`setContentView(GameView)`、1.8s 后静默检查更新、onPause/onResume 通知 view；其余更新逻辑同旧版。
- `AndroidManifest.xml`：`package="com.zqy.zombieempire"`，minSdk 23、targetSdk 30，`android:screenOrientation="landscape"`，权限 INTERNET / ACCESS_NETWORK_STATE / REQUEST_INSTALL_PACKAGES；label 僵尸与帝国；versionName 当前 `0.5.0` versionCode `10`。
- 素材：`tools/make_art.py`（全部手写像素矩阵/调色板生成 PNG；包含 4 套人类外观、3 套僵尸肤色变体、**4 个时代的士兵造型**、动物、建筑、地形瓦片、图标等；`make_variants()` 生成变体后缀 `_v0/_v1/_v2`、`villager_0..3_a/b`、`soldier_0..3_a/b`、`soldier_e{0..3}_v{0..3}_a/b`）。改素材后 `python3 tools/make_art.py`。`assets/sprites/` 目前约 172 张 PNG。
- 预览图在 `tools/preview/`（不是游戏运行画面，仅调试/预览）。

## 最近用户要求（v0.3.0 / v0.4.x / v0.5.0 已做）
- 横屏、去掉大黑框、简约 HUD
- 六边形显示建造范围，长按六边形弹出轮盘选择建筑
- 去掉每秒自动加钱；改成村民砍树、捡种子种树、采浆果；用木材建屋
- 开局 0 木材，只有一座免费主建筑（点草地放）；岛上开局有树、浆果、动物
- 僵尸离人类居住地远；僵尸能扩建聚落（目前每 4 波骨堆扩建 + 等级提升，没有独立聚落实体/可摧毁建筑）；僵尸有等级体系（Lv1–6）
- 修复鹿（动物）行走左右鬼畜抖动
- 右上角“设置”：检查更新（应用内下载不跳浏览器）+ 关于我们
- **v0.4.0**：删除底部四个建造卡片，全部建筑走六边形轮盘；取消波次与波次倒计时，僵尸从聚落慢慢持续出怪、随聚落等级变强；砍树白光 + 倒下动画；资源上移到左上。
- **v0.4.1**：修复截图中的画面问题：刘海屏左侧黑边（全屏铺满）；海面零散 2~5 格碎岛清理；海面波光不再乱跳；树木尺寸调正常；修复 insets 变化重置世界/进度；土路不再通往僵尸墓地；建造模式恢复为长按六边形弹出轮盘，轮盘内 10 个建筑都直接显示木材价；删除底部建造按钮。
- **v0.4.2**：村民后期不砍树（无寻路卡在走不到的目标上）→ 卡住 1.4s 放弃+黑名单 25s、目标直线可达过滤、种植点就近可达、砍树优先于捡种子；木材偶尔减少 → 修路不再扣木材；士兵不再跨图冲锋（守哨位/集结点）；僵尸不再从任意距离冲向村民（守聚落、回巢）。
- **v0.5.0**：右下角建造旁新增“观察”（观察者模式）——点建筑看真实数据（作用/耐久/造价/周期/产量/范围），点人类/僵尸看武器/生命/状态/归属；士兵按时代换装（旧石器石矛兽皮→新石器石矛麻布→青铜→铁器）；士兵空闲在哨位附近巡逻不再站桩；岩石地形重画成可辨认岩块；砍树不再满地图留树桩；世界扩成 448×264 格 / 48 块大陆并可继续远征殖民，底图改分块懒生成。

## 已知问题 / 待改进（未做）
- 游戏**无存档**：每次启动新世界。可以在 Game/World 上做序列化或 SharedPreferences 存种子+状态。（v0.4.1 已修掉 insets 变化导致的意外重置）
- 无音效/背景音乐。
- 数值平衡未细调：v0.4.2 后僵尸只守聚落，挂机时主建筑不会自己沦陷；玩家把集结点放到聚落附近（tap 地图）可让士兵主动进攻，或把塔/建筑建到聚落 300 范围内才有战斗。没有完整寻路。
- 僵尸聚落扩建只是 `nestLevel[]` + 墓周 `zombie_totem` 贴图 + 更高等级僵尸；没有可进攻/摧毁的僵尸建筑或僵尸主动建新聚落。
- 动物/僵尸/人类寻路仍是直线+滑步，没有完整寻路；村民用 `walkableLine()` 过滤隔海目标 + 1.4 秒卡住超时/25 秒黑名单防卡死；帆船直线航行可能穿过陆地。
- 拥堵上限：同屏 64 僵尸时聚落会暂停出怪直到僵尸死亡（无波次）。
- Windows/视觉：新 HUD 在真机上的排版、六边形轮盘/设置面板可点区域还需真机验证；截图反馈前用户装的是 0.2.x，0.3.0 尚未收到用户实测反馈。
- `WorldRender.java` 预览仍画所有大陆的推荐点/主城标记吗？已改成只画主大陆一座；但预览非实时画面。
- 用户曾抱怨“大黑框”“反应慢”；交互要尽量简洁，别在聊天里贴太长；改完打包发给手机 `/sdcard/Download/` 并发布 Release。
- 海面小岛现在只是风景（continent=-1），不可殖民/建造。
- 大地图是**有限 448×264 格 / 48 块大陆**的大沙盒（并非真正无限随机区块）；要“字面无限”需把 World 改成按需区块流式生成，Game 的 colonies/portal/nest 数组与地图渲染也要随之动态化（当前 arrays 已按 CONTINENTS 动态）。
- 观察者面板在真机上的点击选中区域/文字换行、新岩石瓦片与时代士兵贴图需真机确认。

## 版本记录
- v0.1.0 基础半塔防（Android Java 原生）
- v0.2.0 大世界（多大陆/海洋/河流/地貌/动物/食物/畜牧/码头帆船远征/缩放与小地图）
- v0.2.1 世界底图 2 倍分辨率
- v0.2.2 修复海面孤立浅海斑块
- v0.2.3 初始只一座主城；远征新殖民地只带市政厅+3村民+1士兵
- **v0.3.0**：横屏极简 HUD、0 木材+免费主建筑、劳作经济、六边形范围+轮盘、僵尸等级与聚落扩建、动物防抖、设置/关于/应用内更新
- **v0.4.0**：取消波次与底部建造卡片；僵尸聚落缓慢持续出怪与升级；砍树白光+倒下动画；六边形轮盘统管全部建筑；资源上移
- **v0.4.1**：刘海屏全屏无黑边、清理碎岛、波光稳定、树木尺寸、insets 不重置世界、土路不连墓地、恢复长按六边形轮盘并在轮盘内显示全部 10 种建筑与木材价
- **v0.4.2**：村民卡死修复（卡住超时/黑名单/直线可达过滤/就近种植点；砍树优先于捡种子）；修路免费不再扣木材；士兵只守哨位；僵尸只守聚落、无目标回巢
- **v0.5.0（当前）**：观察者模式（建筑/人类/僵尸真实数据面板）、时代士兵贴图与武器、士兵巡逻、岩石地形重画、少树桩、448×264 格 48 大陆大沙盒与分块底图

## 新会话快速开场建议
直接说：“继续做《僵尸与帝国》，先读 `/root/workspace/zombies-empire/HANDOFF.md`，项目在 `/root/workspace/zombies-empire`，token/签名路径见文档。当前 v0.5.0 已发布，下一步按我新需求改。”
