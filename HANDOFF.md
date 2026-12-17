# 交接文档 —《僵尸与帝国》（给新会话的 AI）

## 一句话
安卓原生 Java 像素风横屏大世界半塔防游戏。玩家在海洋包围的多块大陆上经营人类文明，抵御僵尸潮，砍树建屋、种树、采浆果、畜牧打猎、航海远征殖民。**没有任何会导致游戏失败的机制**（市政厅被毁可用木材重建）。

## 关键路径与权限
- 项目目录：`/root/workspace/zombies-empire`（git 仓库，分支 `main`，已推送）
- GitHub 仓库：`https://github.com/zqy520150/-`（仓库名就是一个减号 `-`）
- GitHub token：`/root/.dsh/secrets/gh502`（细粒度 PAT，已对 `zqy520150/-` 开 Contents + Releases 读写；**不要把 token 打印出来**）
  - 推送：`TOK=$(cat /root/.dsh/secrets/gh502); git push "https://x-access-token:${TOK}@github.com/zqy520150/-.git" main`
  - 若 git 协议网络超时，可用 GitHub API（之前用过 git/trees+blobs+commits 更新 refs/heads/main）。
  - 注意：v0.7.0/v0.8.0 是通过 GitHub API 更新远程 main 的；本地 HEAD 可能是旧提交但树内容一致。下次提交前先 fetch/同步远程 main（或继续用 git/trees+blobs+commits API），避免 non-fast-forward。
- 签名：`/root/.dsh/secrets/zombie-empire.jks`，别名 `zombieempire`，密码在 `/root/.dsh/secrets/ze-ks-pass`；也可用环境变量 `ZE_KEYSTORE`/`ZE_KS_PASS`/`ZE_KS_ALIAS`。
- 打包：`bash build.sh <versionName> <versionCode>` → `dist/ZombiesAndEmpire-<ver>.apk`（会改写 AndroidManifest 的版本号）。
- 发布：`bash publish.sh <versionName> <versionCode> "更新说明"` → 自动打包并创建 GitHub Release、上传 APK。
- 安装包同时复制到手机：`/sdcard/Download/僵尸与帝国-v<ver>.apk` 和 `/sdcard/Download/DSH-Go/僵尸与帝国-v<ver>.apk`（用户直接点开安装）。
- 最新已发布：**v0.13.0 / versionCode 20**（高分辨率生物建模与建筑重做，实体贴图双线性过滤）。测试 228 项全过。

## v0.13.0 已实现（生物建模 + 建筑重做）
- 新增 `tools/art_hi.py`：高分辨率像素美术生成器（不再用旧的低分辨率字符矩阵 1px/字符）。`C` 画布类 + 通用 `building()`（比例化布局：地基/墙砖缝木纹/屋檐阴影/三角坡顶或茅草顶/瓦片线/门/窗/烟囱）+ 通用人形 `_humanoid()`（腿/躯干/手臂/头/头发/眼睛/帽子/武器）+ `_zombie()`（前伸手臂/破衣/眼/血伤口/露骨）+ 动物。`make_ruins()` 从新建筑压暗去色、锯齿塌顶、裂缝、瓦砾生成废墟。
- 建筑宽高严格取 `B_SPRITE_W×B_SPRITE_H` 的 2 倍，保持碰撞/贴图宽高比一致（townhall 192×192、tower 112×168 … academy 116×116）。
- 生物：村民 4 变体×2 帧（48×64）、士兵 5 装备档（stone/spear×2/bronze/iron）×4 变体×2 帧、科研人员 4 时代×2 帧、猎人、僵尸 walker/runner 各 3 变体×2 帧 + brute/spitter 各 3 变体、6 种动物、尸体。
- GameView：新增 `spritePix`（filterBitmap=true），`drawSpriteH` 的实体绘制（建筑/人类/僵尸/动物/船/树/装饰/墓地/图腾）改用 `spritePix` 平滑缩放；命中闪白 `flashPix` 与砍树白 `whiteTreePix` 保持不变。
- `make_art.py` 末尾调用 `art_hi.main()`（生成生物/建筑/废墟，覆盖同名 PNG）。素材仍 313 张，体积约 7.4MB。
- 测试 228 项全过。

## v0.12.1 已实现（修复缩放卡顿）
- **问题**：v0.12.0 缩放时 `drawMap` 在 `usingLowLod` 切换时整批 `chunkCache.clear()/lowChunkCache.clear()`，跨 6px/20px 阈值每次都要重建全部可见分块，导致「每次缩放都卡一下」。
- **改法（增加基础内存，不做逐帧重算）**：删掉 `lowChunkCache`/`usingLowLod`/`lowChunkBitmap`；新增 `buildMidMap()` 在 `buildWorldCaches()` 里把整张地图一次性预渲染成 `midMapBmp`（12px/格，ARGB_8888，海面透明，约 37MB），中等缩放（6px ≤ 每格 < 20px）直接整图缩放绘制一次；远景仍用 8px 概览；近景（每格 ≥20px）仍用 48px 分块（LRU 提高到 256，且不再被清空）。`smoothTerrain` 泛化为 `smoothTerrainStrip`（按 32 行一条带烘焙海岸/河道，控制峰值内存），供 48px 分块与整图陆地层共用。河流动画 `drawRiverFlow` 仅在近景（每格 ≥20px）逐格绘制，中景用烘焙好的河水底纹。
- 测试 228 项全过；APK 约 6.6MB（素材未变，逻辑更省每帧重建）。

## v0.12.0 已实现（真实海/河/山素材与画面）
- **海面**：删除旧 water8 重复水块。`tools/nature/sea.py` 生成 8 帧 640×640 无缝透明波浪大图 `sea_wave_0..7`；GameView 用 4px/格 水深/海岸底色图（`seaBaseBmp`，浅水青绿→深海蓝平滑渐变）打底，再用双层 `BitmapShader`（不同缩放/旋转/流向/帧偏移）叠加波浪、波光与浪峰；整屏仅 2 次着色器绘制，不再逐格贴水。
- **海岸/岛**：`buildSeaAndCoastCaches()` 生成 `landField`（陆地覆盖度+噪声，4 采样/格）和 `fieldColor`；分块烘焙时用平滑场重画海岸线，带沙滩过渡与半透明岸边浪花圈，海岸/岛屿轮廓为自然曲线；纯海分块不缓存。
- **河流（水循环）**：`World.generateHydrology()` 用 `coastDist`+分形噪声生成高程，Priority-Flood 填洼得到流向大海的排水树；在远离海岸的内陆挖 1~2 个湖盆形成 `LAKE`（新地形类型 10，`isOceanTerrain`/不可行走/渲染按水处理）；按汇水累积阈值生成树枝状河网，河宽随汇水量增大并存 `riverWidth`（下游更宽）；`riverFlowDir` 记录每格下游方向。旧版固定 14 条 `flowRiver` 已不再调用（保留函数兼容），旧存档 `riverFlowDir/riverWidth/mountainRanges` 为 null 时有降级。
- **河道渲染**：新增 `river_water.png` 384×384 无缝河水底纹与 `riverflow.png` 4×2 帧（每帧 384×384）流动贴图；`buildRiverDistanceField()` 从源头沿排水树取折线，Chaikin 两次切角平滑后栅格化中心线，再做 6 采样/格的 chamfer 距离变换 → 河道等宽、转弯圆滑、拐角/斜向不断流；渲染时用 `riverHalfWidthAt()` 取下游宽度，水边/泥岸按距离场抗锯齿，只画在不透明陆地像素上（入海口不拖河岸进海），动态流纹按格旋转到下游方向。
- **山脉**：`tools/nature/mountains.py` 2× 超采样生成 5 张 512×384 透明底连绵山体 `mountain_range_hi_0..4`（主峰+支脉+雪线+岩层+松林，左右和山脚 alpha 羽化，松林限制在实体山体内）；`tools/nature/gen_masks.py` 从 alpha 生成 `MountainMasks.java`（10×8 格、8 子格/格掩码）。`World.placeMountainRanges()` 只放 **一条大山脉链**（6 张重叠、行抖动≤2、避开海/河道中心），消除多座孤立小山；`World.isWalkable/isBuildable` 与 `Game.canStand` 使用精细掩码，ROCK 格中心被覆盖并写入 terrain（BFS/殖民点/墓地避让），殖民点周围 9×9 检查山体精细边缘，资源/树/果丛不能生成在山体上。山体在 GameView 以整张高清贴图按世界坐标绘制（6 次 draw/frame，不拆格）。
- **LOD**：`FAR_TILE_PX=6`（旧 9）才用概览；每格 <20px 用新增 `lowChunkCache` 32×32 格 @12px 低精度分块（仍带地形/海岸/河流/山体细节），每格 ≥20px 用 8×8 格 @48px；两个分块缓存各 LRU 128，切换时清掉另一档；概览底色也使用平滑水深色。
- **保留修复**：BFS 绕障、村民到达守卫/兵营/市政厅才报警、士兵目标稳定、村民分离与目标占用、卡障碍推出、性能优化全部保留；测试 228 项全过（修了 `GameTest` 种树计数被其他村民砍树掩盖的测试脆弱点，断言改为检查新增树对象）。
- **素材生成**：`tools/make_art.py` 仍生成人物/建筑/地形/旧 mnt 自动拼块；新增 `tools/make_nature_art.py` 一键生成新海/河/山素材并调用 `gen_masks.py` 更新 `MountainMasks.java`。已删除不再使用的旧水块/旧大山水素材与 256 张河道瓦片以减小体积。

## v0.11.0 已实现（寻路 / 报警时序 / LOD / 海与山）
- **寻路**：`Game.findPath()` 网格 BFS；`clearLine()` 带身体半径检测；`moveHumanToward()` 直线可走直走、被山/水挡住按路径点绕行。村民报警逃跑、士兵查看警报/追击僵尸均使用；目标占用与行动不再抽搐。
- **报警时序**：`Human.reporting/reported/guardX/guardY/alertTimer/dangerX/dangerY/path`；村民发现僵尸先跑去最近的士兵哨位/兵营/市政厅，**到达后才 `raiseAlarm()`**，士兵才响应；威胁消失计时结束恢复干活。`humanStatus()` 同步显示。
- **士兵抽搐修复**：`updateSoldier()` 有有效目标时不再每 0.35s 清空重选；警报查看点到达后原地戒备不离开；使用 `moveHumanToward()` 绕障。
- **村民不重叠/不同步**：`separateHumans()` 保持身体间距；`isReserved()` 让同一棵树/种子/果丛/农田只被一个村民选择；`updateHumans()` 每帧把卡进障碍的角色螺旋推出。
- **动态海面升级**：384px 8 帧无缝水波 `water8_{deep,ocean,shallow,river}_0_0..7`；按 8×8 同类型水域合并绘制，混合海岸从同张大图裁剪 48px 格；river 用横向细密流纹（与海洋起伏浪明显区分）；`drawAnimatedWater()` 在近景/中景绘制，远景 LOD 跳过。
- **LOD 延后**：`isFarView()` 阈值从 15 → 9（屏幕每格像素）；分块缩略判断 >56 → >120；`chunkCache` LRU 48 → 128，尽量保留细节，只有更远才切干净色块概览；远景隐藏小物件/粒子/飘字。
- **山体更自然**：`World.shapeMountainsIfNeeded()` 在生成/读旧档时给每个岩石柱顶做 0~3 格不规则隆起（避开殖民点/墓地），新增格也是 ROCK，碰撞一致；`mnt_*` 自动拼块外侧切透明斜坡角；草/林地贴图分离（`tile_forest_hi` 改为深绿草地+草叶+少量落叶，不再叶片满屏）。
- 测试 228 项全部通过。

## v0.10.0 已实现（动态海面 / LOD / 碰撞 / 报信）
- **动态海面**：`tools/make_art.py` 生成 `water2_{deep,ocean,shallow,river}_0_0..7` 共 32 张 96px 无缝 8 帧水波素材；`GameView.drawAnimatedWater()` 按 2×2 同类型水域合并绘制，混合海岸用同一张 96px 帧的象限裁剪保证接缝连续；6fps 循环，远景跳过。静态 chunk 水底仍在，动画覆盖其上。
- **远景 LOD**：`isFarView()`（`ppu*World.TILE<15`）时 `drawMap` 用干净概括色块的 `overviewBmp`（不再把高密度瓦片硬缩成噪点）；`drawEntities` 远景隐藏花草/树/种子/浆果/动物、僵尸等级字，只保留建筑/人类/僵尸/聚落；不画波光/水波/粒子/飘字。
- **山体自动拼块**：`mnt_{mask}_{variant}` 48px × 16 邻居掩码 × 4 变体；`rockAutotileBitmap()` 根据上下左右岩石格选素材（顶边山脊/雪线、内部岩体、底边松林），视觉严格贴合 `ROCK` 碰撞格，不再用跨格大山素材盖到可走地面；`chunkBitmap()` 直接画入缓存；`paintRoadTile()` 同步。
- **防卡山**：`Game.canStand(x,y,r)` 检查身体半径 8 方向地形；`moveHuman()` 带半径碰撞；`updateHumans()` 每帧对卡进障碍的角色执行 `unstuckHuman()` 螺旋推出；村民报警逃跑用 `steerHuman()` 绕障，避免抖。
- **村民报信**：`Human.reporting/alertTimer/guardX/guardY/guardTimer`；`updateVillager()` 发现僵尸(120)不再原地左右抽搐，而是固定跑去最近士兵哨位/兵营/市政厅的安全点；`raiseAlarm()` 写 `alarmTime/alarmX/alarmY/alarmContinent`；`updateSoldier()` 收到警报会在哨位拴绳范围内前往查看迎战；`humanStatus()` 显示“发现僵尸，跑去向士兵报信”。威胁消失后计时结束恢复干活。
- 测试 227 项全部通过（新增报警、报信移动、山体身体半径阻挡等检查）。

## v0.9.0 已实现（高清素材与性能）
- **不再主要靠代码画细节**：`tools/make_art.py` 离线生成 248 张 PNG 素材（约 1.2MB）：48px 高清地形瓦片 `tile_*_hi_*`、预渲染大山 `mountain_range_0..3`/`mountain_massif_0..5`/`mountain_ridge_0..3`、天气/危机特效可平铺贴图 `fx_rain/snow/fog/wind/heat/flood/crack/ember` 与暗角 `fx_frost/fx_horde`、开始界面整幅插画 `start_bg`、按钮底图 `ui_btn_gold/ui_btn_dark`。
- **性能优化**：删除 `GameView.drawMountains()` 每帧程序化山体绘制；山体素材只在 `chunkBitmap()` 生成分块时烘焙进缓存（`drawMountainOverlays()`，跨块锚点保证完整）；`BG_TILE_PX=48`、`chunkCache` LRU 48；天气/危机每帧从几百次 drawLine/drawCircle 改为少量 `drawTiledOverlay()` 贴图滚动；`drawWaterShimmer` 远景直接跳过；开始界面改为 1 张预渲染背景 + 2 层贴图叠加。
- **群山**：素材改为连续的大山脉（高度场逐像素生成、前后两层、山脊明暗、雪线、岩层、山脚松林），不再每格一个小锥体。山岩照样不可行走、不可建造；山岩格底层用林地底色，避免灰方格。
- **开始界面**：1600×900 预渲染夜景（星空/极光/星月/层叠山脉/海面/主城/僵尸/营火/火星）+ 动态雾/火星贴图；底部开发者小字已删；版本与说明在设置/关于。
- **素材透明修复**：地形/山体/按钮素材生成时不再用半透明像素覆盖本体（避免出现透明洞）；`start_bg` 为完全不透明 RGB。
- 测试仍 **223 项全部通过**；玩法逻辑未改。

## v0.8.0 已实现（本轮）
- **取消集结点**：删除 `Game.hasRally/rallyX/rallyY/setRally()`、红旗与“集结点”文字、点地面集结逻辑；士兵固定守自己的兵营/市政厅并在附近巡逻。
- **僵尸 AI**：`Zombie.nest/slot/raiding/raidTime/reporting/retreating`；`zombieSight()/zombieLeash()` 按等级 1-2 游荡追近 / 3-4 巡逻+回巢报信+绕障 / 5-6 组队夜袭+优先拆箭塔兵营+重伤撤退+聚落遇袭回防；`steerToward()` 简单绕障；按槽位分散站位。聚落建筑实体 `NestPart`：墓地(出怪)/骨塔(守卫)/图腾(升级)，可被箭塔/士兵攻打、摧毁后墓地停止出怪；聚落遇袭 `nestAlert[]` 触发回防。
- **定时尸潮夜袭**：`RAID_FIRST_DELAY=180s`、`RAID_INTERVAL=300s`、`RAID_WARN_TIME=12s`，提前 12 秒 HUD 倒计时预警；规模随聚落等级+时代增长；聚落太远时队伍在预警结束时已行军到殖民地外围；`Zombie.raiding` 可越出聚落拴绳，受伤/时间到撤回聚落。
- **观察者模式修复**：`pickObserve()` 点空白清空选中并收起面板；`drawObserver()` 无选中直接 return；教程 `observeHintTime` 只在进入时短暂显示。
- **群山重画**：`GameView.drawMountains()` 近景程序化跨格山峰（不规则山脊/后山/明暗坡面/雪顶/岩层裂缝/山脚松林），ROCK 仍不可走；`tile_rock_0..3` 改成透明底崎岖山体贴图，用于远景概览。
- **种子/树木/木材**：`TREE_GROW_TIME=60s`；种子每棵最多 1 颗、`MAX_SEEDS=18`、`SEED_LIFE=45s` 过期淡出；`woodPerTree() = round((4 + 1×min(2,伐木场))×工具系数)`；伐木场面板同步 +1/座。
- **维护费**：`foodConsumptionPerSec()` 在人口×0.06 基础上士兵/猎人/学者每人额外 +0.02；`updateMaintenance()` 每座建筑 0.003 木材/秒维护，受损建筑按 10 耐久/木材自动维修（只从现有木材扣，不会负数）；仍不永久失败。
- **危机真实效果+视觉**：`applyCrisisDamage()` 寒潮冻伤/减速、洪水毁农田与冲毁土路、旱灾毁农田/浆果近乎停止结果、尸潮持续增援；`crisisStartLost` 记录危机期间损失，撑过（无建筑损毁）才 +1 研究点，否则只提示可重建；`drawCrisisVisuals()` 寒潮飘雪结霜、洪水暴雨涨水、旱灾热浪龟裂、尸潮红色警报；尸潮危机感染概率 60%。
- **开始界面重做**：夜空白昼层次、极光、星月、多层远山、海面反光、前景山坡、主城/士兵/僵尸剪影、火星飘散、渐变按钮；**已删除底部版本/自动存档/24分钟昼夜小字**，版本与说明放进设置/关于。
- **整体 UI 打磨**：资源胶囊/设置/建造/观察/小地图描边；观察面板收起逻辑；僵尸等级字只在高阶显示避免糊成一团。
- **不做**：三档难度、夜晚僵尸强化/聚落自动加速；自动模拟仅开发测试，不进 UI。

## 测试
```bash
cd /root/workspace/zombies-empire
mkdir -p tests/out
javac -d tests/out src/com/zqy/zombieempire/World.java src/com/zqy/zombieempire/Game.java src/com/zqy/zombieempire/VersionUtil.java tests/GameTest.java
java -cp tests/out com.zqy.zombieempire.GameTest
```
当前 **228 项全部通过**（含 30 分钟无作弊机器人自动模拟）。`tests/WorldDebug.java`、`tests/WorldRender.java` 可生成世界生成检查图（`tools/preview/world_tiles.png` 等）。

## 架构
- 纯 Java 引擎（不依赖 Android，便于测试）：
  - `World.java`：**v0.6 类地球单大陆生成**。320×200 格，每格 24 世界单位（7680×4800）。`CONTINENTS=1`，一整块大陆（7 个椭圆陆块 + warp 噪声）被海洋包围，内陆发源 14 条河流入海；`landCells[0]` 存陆地格。地形 byte：DEEP/OCEAN/SHALLOW/RIVER/BEACH/GRASS/FOREST/ROCK/GRAVE/BRIDGE。**ROCK（山岩/悬崖）v0.6 起 `isWalkable=false`**（生物不能走、建筑不能建，用来当竖向障碍）；河流/森林可走只是减速；清理孤立浅海 + `removeTinyIslands(24)` 清碎岛；海面小岛 `continent=-1`。大陆上 2 个墓地、1 个推荐殖民点。种子可复现；`new World` 约 50~100ms（桌面）、`new Game` 约 50ms。
  - `Game.java`：全部玩法。
    - **开局**：`awaitingMain=true`，木材 0、食物 30、无任何建筑/人类；玩家必须先调 `tryPlaceMain(x,y)` 免费放主建筑（故土大陆草地/森林），之后出现 3 村民+1 士兵，`nextWaveIn=30`；此前不刷僵尸、不消耗食物。
    - **资源**：只有木材 `materials` 和食物 `food`，没有金币、没有每秒被动收入。所有建筑价格在 `B_COST`（基础建筑草木）与 `B_MAT_COST`（特殊建筑）；`materials` 唯一来源是村民砍树（`woodPerTree()` = 4 + 1×伐木场(最多计2) 再乘时代工具系数，四舍五入）；`food` 来源：村民采浆果 +2、农田收获 +4、牧场收获 +3、猎人打猎（A_FOOD_YIELD × 工具系数，浮点）；口粮 `foodConsumptionPerSec()` = 人口×0.06 + 士兵/猎人/学者额外每人 0.02，再乘危机耗粮倍率；食物 <5 时民居/兵营停添人（不饿死、不失败）。v0.8 起 `updateMaintenance()` 有建筑维护与受损自动木材维修。
    - **村民状态机** `jobState`：0 找活、1→2 砍树、3→4 捡种子/种树、5→6 去农田/牧场收获、7→8 采浆果；有僵尸靠近(88)会打断工作逃跑。**找活优先级（v0.4.2）**：饿(食物<28)先去最近的浆果/食物建筑 → **先砍最近的成材树(460)** → 附近种子 → 食物来源 → 远处种子 → 闲逛（原先是种子优先，种子越掉越多会导致只种树不砍树）。**防卡死（v0.4.2）**：没有寻路，走向目标时 1.4 秒内位移 <5 就放弃目标并把该目标 `avoidUntil = gameTime+25s` 拉黑（Tree/Seed/Berry/Building 都有 `avoidUntil` 字段），去干别的；选目标前用 `walkableLine()` 过滤隔海目标；种树点按 12~92 单位环形搜索最近的直线可达草地点；`moveHuman()` 卡在水边是原来的“村民不砍树”根因。
    - **树/种子/浆果**：`trees`（Tree：x,y,grow,big,alive,chops,shake,falling,fallT,hurtFlash）、`seeds`、`berries`（regen 冷却 26s）。砍 3 下倒树，每砍一下树身白光，砍满后先旋转倒下 0.55s 再消失；**v0.8** 种子最多 1 颗/棵、总量 `MAX_SEEDS=18`、`SEED_LIFE=45s` 过期并淡出；**v0.5 不再每棵留树桩**（`seedDecor` 160 个装饰只有灌丛/石头/骨头，开局无树桩）；种下树苗 `TREE_GROW_TIME=60s` 长成。树绘制高度 big 64 / small 44 世界单位。
    - **轮盘建筑**（建造模式 `SPECIAL_TYPES` 共 10 个）：四种基础建筑 `HOUSE`(15木)、`FARM`(18木)、`TOWER`(25木)、`BARRACKS`(35木) + 六种特殊建筑 `LUMBER_CAMP`(20木，砍树每棵 +1，最多计 2 座)、`RANCH`(25木，定期养牲畜)、`HUNTER_LODGE`(20木，出猎人自动猎野生动物)、`DOCK`(25木，必须建在已殖民大陆海边)、`BARRICADE`(10木，高血路障)、`BRAZIER`(15木，灼烧附近僵尸)。`wheelCost(type)` 统一取价；`wheelPlacementError()/tryPlaceWheel()` 统一入口。`QUARRY` 仍在建筑枚举里但不在轮盘中，未使用。
    - **基础建筑**：箭塔 25 木（射程 200 世界单位，0.9s 一发 13×工具系数）、兵营 35 木（食物≥5 每 11s 出士兵至每营 2 名）、民居 15 木（食物≥5 每 13s 添村民，每户 2 名上限16）、农田 18 木（食物来源）。所有建造只能在**已殖民大陆**（`continentActive[]`）；主建筑以外不能直接建市政厅。
    - **时代**：旧石器→新石器→青铜→铁器，条件 `ERA_POP_REQ`/`ERA_HOUSE_REQ`；`ERA_TOOL_MUL` 提高砍树/采集/战绩。`houseCount()` 计入 HOUSE/LUMBER/QUARRY/RANCH/HUNTER_LODGE。
    - **建造范围**：`zoneRadius() = 95 + 房屋数×12 + 人口×2.5`（上限200）；锚点=存活的市政厅和房屋类建筑。`inBuildZone(x,y)`。
    - **僵尸（v0.8 聚落 AI）**：4 种（行尸/疾行者/巨尸/喷吐者）+ `level` Lv.1–6（每级 +16% 血、+12% 伤害）。没有波次；已殖民大陆的僵尸聚落（`nestLevel[portal]`，每约 80 秒 +1 级，≤6）按 `nestSpawnTimer` 慢慢出怪，同屏上限 64（夜袭/危机生成也会检查上限）。每只僵尸 `nest` 认自己的聚落（`homeX/homeY`），按槽位 `slot` 分散站位；Lv1-2 附近游荡+本能追击；Lv3-4 巡逻/绕障（`steerToward`）/发现远处敌人回巢报信（`nestAlert`）；Lv5-6 夜袭/优先拆箭塔兵营/重伤撤退/聚落遇袭回防；`Zombie.raiding` 可越出拴绳；被咬死的村民/猎人 35%（尸潮危机 60%）1.6s 后爬起成行尸。`NestPart` 聚落建筑：墓地(出怪)/骨塔(守卫)/图腾(升级)，可被箭塔/士兵攻打，墓地被毁后停止出怪并触发聚落警戒回防。
    - **僵尸游荡/动画修复（v0.6.1 + v0.8）**：没目标时在聚落附近按等级巡逻/游荡，槽位角度分散不扎堆；`wander` 仍用可达点；`drawZombie()` 只有真的在走才切换两帧行走图；`updateHumans()` 只在坐标变化时累加 `animT`。`zombieStatus()/zombieSummary()` 已显示智力分工、所属聚落/墓地/骨塔/图腾状态。
    - **士兵（v0.8）**：集结点已取消；哨位固定为兵营/市政厅；只在哨位 `SOLDIER_SIGHT=250` 内找僵尸或聚落建筑，追击不超过 `SOLDIER_LEASH=190`；没目标时在哨位周围 40~115 巡逻慢走（0.42×速度）。猎人只自卫（100 内僵尸）+ 打猎（360 内野生动物）。
    - **观察者模式数据（v0.5/v0.6）**：`Game.buildingSummary(Building)`（真实数值：耐久/造价/作用/周期/射程/每分钟伤害/范围/上限/当前计数/重建价/研究点等）、`humanSummary(Human)`（生命/速度/状态/物品与武器护甲/研究产出/归属）、`zombieSummary(Zombie)`。**v0.6 士兵武器/护甲不再写死按时代，而是按科技树**：`soldierGearTier()` 0..4、`soldierWeaponItem()`、`soldierArmorItem()`；贴图由 `GameView.humanSpriteName()` 按 tier 选 `soldier_e0_stone_v*`/`soldier_e0_v*`（木柄矛）/`soldier_e1_v*`（石制长矛）/`soldier_e2_v*`（青铜）/`soldier_e3_v*`（铁甲）。
    - **文明科技树（v0.6/v0.7）**：常量 `TECH_STONE_BLADE=0…TECH_IRON=8`、`TECH_NAMES/ERA/PREREQ/AUTO_TIME/RESEARCH_COST/DESC`；状态 `techUnlocked[]/techProgress[]/researchPoints`。线性链：尖锐石块(初始)→火种(55s)→木柄长矛(75s)→磨制石器(95s，需时代0；同时是进入新石器的科技门槛)→农耕(90s，需时代1；农田/牧场每次收获+1)→结绳记事(100s，需时代1；解锁 ACADEMY 建造)→青铜冶炼(24 研究点，需时代1；同时是进入青铜的门槛)→文字(18 研究点，研究效率+25%，需时代2)→铁器冶炼(36 研究点，需时代2；同时是进入铁器的门槛)。`TECH_ERA={0,0,0,0,1,1,1,2,2}`、`ERA_TECH_REQ={-1,3,6,8}`；**时代推进 `checkEraAdvance()` 需要人口/房屋+对应科技**。`updateTech(dt)` 一次推进一项；早期 `AUTO_TIME>0` 靠时间自动领悟，后期消耗研究点。**科研人员**：`H_SCHOLAR=3`，`ACADEMY=12`（轮盘建筑 40 木，每 20s 出 1 名，上限 1/座），学者存活时 `researchPoints += 0.25×研究效率×dt`；各时代名称 `ERA_RESEARCHER_NAMES={"长老","巫祝","史官","学者"}`，研究建筑 `ERA_ACADEMY_NAMES={"长老棚","祭坛","学宫","书院"}`；`researcherName()/academyName()/academyStudyTool()/buildingTypeName()/humanDisplayName()`。观察者面板点左上角科技进度可打开 `drawTechTree()`。
    - **时代危机（v0.7 + v0.8 动真格）**：常量 `CRISIS_NONE/COLD/FLOOD/DROUGHT/HORDE`、`CRISIS_NAMES={"平静","寒潮","洪水","旱灾","尸潮"}`、`CRISIS_FIRST_DELAY=90s`、`CRISIS_INTERVAL=210s`、`CRISIS_DURATION=40s`；状态 `crisisKind/crisisTime/crisisCooldown/crisisCount/crisisSurvived/crisisStartLost/crisisDamageTimer`。效果：`crisisFoodMul()`（寒潮1.5/洪水1.12/旱灾1.22）、`crisisHarvestMul()`（寒潮0.85/洪水0.5/旱灾0.72）、`crisisMoveMul()`（洪水0.82/寒潮0.92）、`crisisBerryRegenMul()`（旱灾0.28/寒潮0.55）；`applyCrisisDamage()` 每 4 秒：寒潮冻伤村民/猎人/学者、洪水毁农田牧场并冲毁土路、旱灾毁农田并拖慢浆果恢复、尸潮增援（尸潮生成 6+时代+人口队伍，规模/等级随时代）；`crisisStartLost` 对比损失，**撑过且无建筑损失才 +1 研究点**，否则只提示重建；危机结束 `crisisCooldown=210~270s`；进入新时代若平静则 `crisisCooldown=min(…,10s)`。视觉在 `GameView.drawCrisisVisuals()`：寒潮飘雪结霜、洪水暴雨涨水、旱灾热浪龟裂、尸潮红色警报；HUD 左上红色危机行。`ERA_POP_REQ={0,12,18,24}`、`ERA_HOUSE_REQ={0,4,7,10}`。
    - **自动模拟规则（v0.7）**：`tests/GameTest.autoBalanceTests()`（无作弊机器人，30 分钟，20tick/s）是开发前必须跑的检测；`botPlaceMain/botBuild` 围绕所有房屋锚点找合法轮盘位置，按优先级建造；输出到达各时代秒数、科技、人口/建筑/僵尸峰值、危机次数、资源；当前基准（v0.8.0）：[0,225,597,721]s、9/9 科技、人口峰值25、建筑峰值26、僵尸峰值64、危机8(度过8)、木722食19188。据此调过科技时间/研究点成本/研究速率/时代门槛。规则是给开发者的，不要做进游戏 UI。
    - **时间/昼夜/自然现象（v0.6）**：`DAY_LENGTH=1440s`（现实 24 分钟=游戏 24 小时），`START_HOUR=8`；`hourOfDay()` 每 60 秒现实=1 游戏小时；`dayPhase()`：4~7 凌晨、7~17 白天、17~20 黄昏、其余黑夜；`clockText()`。天气：`decideWeather(roll)` 危险雷暴 4%、普通（小雨/薄雾/微风）18%、其余晴朗；每游戏日 roll 一次，`weatherKind/weatherTime/weatherOrdinaryCount/weatherDangerCount`，自然现象持续 40~90s。渲染在 `GameView.drawTimeWeather()`（夜晚蓝黑暗化、星空+月亮、黄昏/凌晨暖黄光晕、雨线/闪电/雾/风线）。
    - **墓地远离**：`relocatePortalsAway(cx,cy,continent)` 在主建筑落成/新殖民地建立时把该大陆墓地挪到离殖民地尽可能远处（目标≥520；实测单大陆最近聚落也可能在 5000+ 外）；重建 `rebuildNestParts()` 同步聚落建筑。
    - **定时尸潮夜袭（v0.8）**：`updateRaids(dt)/startRaid()`；`RAID_FIRST_DELAY=180s`、`RAID_INTERVAL=300s`、`RAID_WARN_TIME=12s`；提前 HUD 显示“尸潮夜袭倒计时”；从最近僵尸聚落派队伍（距离>420 时预警结束时已在殖民地外围生成），规模随聚落等级+时代，`raiding` 可越出拴绳，重伤/时间到撤回。
    - **维护费（v0.8）**：`updateMaintenance(dt)` 每座建筑 0.003 木材/秒维护；受损建筑每 10 耐久花 1 木材自动维修（只从现有木材扣）。
    - **动物**：鹿/野猪/野兔（野生，会逃跑）、牛/羊/鸡（牧场家畜）。`faceHold` 0.3s 朝向保持 + 逃跑滞回（68 进入、118 退出 + 200 硬退出）防鬼畜抖动。
    - **航海远征**：有 DOCK 且仍有未殖民大陆时右侧出现“远征”按钮；消耗 50 木材+30 食物；`ships` 从最近码头直线驶向 `world.site[c]`，到达后 `foundColony` 建一座市政厅 + 3 村民 + 1 士兵（不预建其它），并把该大陆墓地挪远；`focusPending` 会让镜头移过去。
    - **土路**：开局随主建筑 `initRoads()` 只在市政厅附近修十字小径（v0.4.1 起不再铺一条通往僵尸墓地的长路）；村民每 2.4–3.8s 免费朝最近的人类建筑延长土路（`MAX_ROAD_CELLS=280`；**v0.4.2 起不再扣木材**，这是之前“木材莫名减少”的原因）；人类在 road 格上移速 ×1.4（`humanSpeedMul`）；跨河 road 格变 BRIDGE（绘制 tile_bridge）。
- `GameView.java`（约 1300 行）：
  - 全屏地图、无 HUD 长条大黑框。镜头：`camX/camY` 世界中心、`zoom` minZoom–2.6、`ppu = (viewW/1000)*zoom`；单指拖动平移、双指捏合缩放。**v0.7 全图缩放**：`minZoom` 按视图/世界尺寸动态算出（整张 320×200 能装下，约 0.095）；小地图下 `全` 按钮（`fullMapRect`）一键缩到 `minZoom` 并居中；`− + 城` 变 `全 − + 城`；可见分块 >56 时 `drawMap` 改用 `overviewBmp`（8px/格 整图概览 2560×1600 RGB_565 ≈8MB）避免分块缓存爆炸。
  - **开始界面 + 存档（v0.7）**：`startScreen` 默认 true；`layoutWorld()` 在无 world 时不创建世界（只设开始界面），`drawStartScreen()`（v0.8 夜空渐变/极光/星月/多层远山/海面反光/前景山坡/主城/士兵/僵尸剪影/火星/渐变按钮；无底部开发者小字）；点 `startContinueRect` → `continueGame()` 读 `files/savegame.bin`（GZIP+ObjectInputStream，`Game`/`World` 及全部嵌套实体类 `implements Serializable`）；点 `startNewRect` → `startNewWorld()` 新随机种子并立即 `saveGame()`。`saveGame()` 用 GZIP+ObjectOutputStream 写 `files/savegame.tmp` 后 rename；`step()` 每 10s 自动存、`onAppPause()/onDetachedFromWindow()` 都存；`setupGame()` 统一重置 UI、构建缓存、镜头。`GameView.onTouchEvent`/`onDraw` 在 `startScreen || game==null` 时只画/处理开始界面（更新弹窗仍可覆盖）。存档序列化往返有测试。
  - 世界底图（v0.5 分块）：不再整张烘焙；`chunkCache`（LRU 128 块）按 **8×8 格一块**懒生成 384×384 RGB_565（`chunkBitmap(cx,cy)`，`BG_TILE_PX=48`）；生成块时用 48px 山体自动拼块 `rockAutotileBitmap()` 按岩石邻居绘制（视觉与碰撞格严格一致），`drawMap` 只画可见块；生成块时若 `game.onRoadCell` 为真直接画 dirt/bridge 瓦片（缓存淘汰后土路也不会丢）；土路事件 `drainRoadEvents()` 仍会即时 `paintRoadTile()` 改对应块。小地图 `minimapBmp` 为 320×200 ARGB（约 0.25MB），由 World.terrainColor 生成。
  - 极简 HUD：左上木材/食物胶囊 + 时代/人口 + 时钟/天气 + “当前科技进度 ▸科技树”（v0.6，`techInfoRect` 可点开科技树面板）；**v0.7 危机时在左上再显示红字“危机：名称 剩余秒 · 说明”**；顶部中间只在有事件时显示消息胶囊；右上“设置”按钮、小地图与 `全 − + 城`；右下“建造/退出”+ 左侧 **“观察”按钮**（眼睛图标），有码头时其上是“远征”按钮（单大陆无目标时不会出现）；底部中间轻量提示文字。**底部四个建造卡片已删除**（v0.4），全部建筑都在轮盘里。
  - **观察者模式（v0.8 修复）**：`observeMode`/`toggleObserve()`/`pickObserve()`/`drawObserver()`；和建造模式互斥、游戏不暂停；点击建筑/人类/僵尸选中；**点空白立即清空选中并收起面板**；仅首次进入时用 `observeHintTime=3.2s` 显示短暂教程提示，不再常驻；选中时左上浮动面板（`observePanelRect` 挡住点击）标题“观察者模式”，左侧立绘（`drawPortraitSprite()`），右侧显示物品/武器/护甲/工具/研究产出/状态。
  - **科技树面板（v0.6）**：`techOpen`，`drawTechTree()` 全屏遮罩 + 9 个节点列表（时代分组、✓已领悟/▸当前/·未解锁、领悟进度或研究点、底部说明）；暂停游戏，点关闭/点面板外关闭。
  - **设置/公告（v0.6）**：设置里“检查更新/公告/关于我们/关闭”；`announceOpen` + `ANNOUNCEMENT` 文本（v0.6 更新内容），公告页可关闭返回设置。
  - **六边形建造范围**：`Game.HEX_R=27`，尖顶 axial 坐标系（`worldToHex`/`hexCenterX/Y`），进入建造模式才绘制，按 `inBuildZone` 且 `world.isBuildable` 过滤；**长按 330ms** 触发 `openRadialAt()`，取六边形中心并弹出 **10 项轮盘**（每个图标下方显示木材价；`ACTION_MOVE` 选扇区，`ACTION_UP` 调 `game.tryPlaceWheel(Game.SPECIAL_TYPES[sel], hx, hy)`；滑回中心取消；轻点不弹轮盘，拖动仍平移）。`step()` 里检查 `pressing` 计时。
  - **设置/关于**：`settingsOpen/aboutOpen`，设置里有“检查更新”（调 `host.checkUpdate(true)`，应用内网络检查）、“关于我们”（版本、简介、仓库）、关闭；关于页从 PackageManager 取 versionName。
  - **更新弹窗**：`UpdateInfo`/`Updater` 走 GitHub API（repo `zqy520150/-`）；三种镜像前缀 `ghfast.top`/`gh-proxy.com`/`ghproxy.net` + 直连，写入 cache 后校验 zip，`PackageInstaller` 安装（`InstallActivity` 回调），需要用户系统确认/未知来源权限，**不会跳浏览器**。
- 所有精灵由 `loadSprites()` 读 `assets/sprites/<name>.png`；**新增素材必须加入 `ALL_SPRITES`**（或 HUMAN_SPRITES）否则运行时拿不到位图。v0.5 新增时代士兵 `soldier_e{0..3}_v{0..3}_{a,b}`；**v0.6 新增** `soldier_e0_stone_v{0..3}_{a,b}`（初始尖锐石块）、`scholar_e{0..3}_{a,b}`（4 个时代科研人员）、`academy`/`ruin_academy`；`tile_rock_0..3` 为透明底崎岖山体贴图（`make_rock_tile(seed)`），近景山体由 `GameView.drawMountains()` 跨格程序化绘制（不规则山峰/后山/明暗坡面/雪顶/岩层裂缝/松林），ROCK 仍不可走不可建。
  - 海面波光 `drawWaterShimmer()` 固定在世界 96 单位网格上缓慢明暗（不再按秒随机跳位置）；`World` 生成时 `removeTinyIslands(24)` 清掉 <24 格碎岛，海面小岛 `continent=-1`（不再占用 3/4 越界编号）；`MainActivity` 通过反射设置 `layoutInDisplayCutoutMode`（SHORT_EDGES/ALWAYS）铺满刘海屏；`onApplyWindowInsets()` 变化只更新安全边距并重绘，**不再调用 `layoutWorld()` 重置世界**。
- `MainActivity.java`：全屏沉浸、`setContentView(GameView)`、1.8s 后静默检查更新、onPause/onResume 通知 view；其余更新逻辑同旧版。
- `AndroidManifest.xml`：`package="com.zqy.zombieempire"`，minSdk 23、targetSdk 30，`android:screenOrientation="landscape"`，权限 INTERNET / ACCESS_NETWORK_STATE / REQUEST_INSTALL_PACKAGES；label 僵尸与帝国；versionName 当前 `0.11.0` versionCode `17`。
- 素材：`tools/make_art.py`（全部手写像素矩阵/调色板生成 PNG；包含 4 套人类外观、3 套僵尸肤色变体、时代士兵/初始石片士兵/学者、动物、建筑、地形瓦片、图标等；`make_variants()` 生成 `villager_0..3_a/b`、`soldier_e{0..3}_v{0..3}_a/b`、`soldier_e0_stone_v{0..3}_a/b`）。改素材后 `python3 tools/make_art.py`。`assets/sprites/` 现在包含 48px hi 地形、64 张旧山体自动拼块（旧存档兼容）、5 张 512×384 新山脉、8 张 640px 海面波浪帧、`riverflow.png`、`river_water.png`、天气/危机特效、开始界面插画、按钮素材等；新增素材约 10MB 级，APK 体积可增大。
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
- **v0.6.0**：世界改回**类地球单大陆**（320×200，四周海+内陆 14 条河，不再平行岛）；**山岩/悬崖竖向且不可行走**；**文明科技树**（早期随时间领悟，青铜/铁器需研究建筑+各时代科研人员：长老/巫祝/史官/学者，研究建筑：长老棚/祭坛/学宫/书院；士兵武器护甲按科技树解锁，旧石器初始只有尖锐石块）；观察者面板点角色弹出**立绘+物品栏**；**昼夜与自然现象**（24 分钟=24 小时、白天/黑夜/黄昏/凌晨、星空/月亮/暖黄阳光、小雨/薄雾/微风 18%、雷暴 4%）；设置新增**公告**。
- **v0.6.1**：僵尸没目标时在聚落附近**自己游荡**（不再站桩）；僵尸/人类只在移动时切换行走帧（不再原地抽搐）；集结点旗帜改成**红色三角旗 + “集结点”文字**（之前绿色圆环旗容易被误看成第一个士兵发绿光）。

## 已知问题 / 待改进（未做）
- ~~游戏无存档~~ **v0.7 已加存档**（GZIP 对象序列化到 `files/savegame.bin`；每 10s/onPause/onDetached 自动存；开始界面继续/新世界）。注意：更新版本若改实体字段要保留 `serialVersionUID=1` 或做兼容；旧版无存档文件。
- 无音效/背景音乐。
- 数值平衡由 `tests/GameTest.autoBalanceTests()` 无作弊机器人 30 分钟自动模拟检测并已据此优化（v0.8.0 基准）：[0,225,597,721]s 进入旧石器/新石器/青铜/铁器，9/9 科技，人口峰值25、建筑峰值26、僵尸峰值64，8 次危机全部度过，四种危机都出现；测试约束“新石器不早于150s、青铜需比新石器晚120s以上、铁器不晚于900s”。后续改数值先跑该模拟。
- 僵尸聚落建筑 `NestPart` 现在可被箭塔/士兵攻打并拆除，但聚落仍不会主动新建聚落；单块大陆下聚落与殖民地可能相距 5000+，夜袭队伍会在预警结束时于殖民地外围生成（不是完整步行 5000 单位）。
- 村民/士兵用 BFS 绕障寻路（v0.11）；僵尸 Lv3+ 仍主要用 `steerToward()` 简单绕障，没有完整 BFS；帆船直线航行可能穿过陆地。
- 拥堵上限：同屏 64 僵尸；聚落出怪、夜袭与危机生成都会检查上限。
- Windows/视觉：新 HUD 在真机上的排版、六边形轮盘/设置面板可点区域还需真机验证；截图反馈前用户装的是 0.2.x，0.3.0 尚未收到用户实测反馈。
- `WorldRender.java` 预览仍画所有大陆的推荐点/主城标记吗？已改成只画主大陆一座；但预览非实时画面。
- 用户曾抱怨“大黑框”“反应慢”；交互要尽量简洁，别在聊天里贴太长；改完打包发给手机 `/sdcard/Download/` 并发布 Release。
- 海面小岛现在只是风景（continent=-1），不可殖民/建造。
- 世界是**有限 320×200 格类地球单大陆**（`CONTINENTS=1`）；远征按钮因 `uncolonizedContinents()==0` 不再出现，码头(DOCK)仍在轮盘但无其他大陆可殖民（以后若要多大陆可再把 CONTINENTS 调大或做无限区块）。
- 祖先的“真正无限沙盒”尚未做；当前是一整块 320×200 格大陆 + 外海 + 河流。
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
- **v0.5.0**：观察者模式（建筑/人类/僵尸真实数据面板）、时代士兵贴图与武器、士兵巡逻、岩石地形重画、少树桩、448×264 格 48 大陆大沙盒与分块底图
- **v0.6.0**：类地球单大陆（320×200+14 河）、山岩竖向不可走、文明科技树（9 节点/研究建筑/各时代科研人员/武器随科技解锁）、观察者立绘+物品栏、昼夜与天气（24 分钟=24 小时/星空/暖黄晨昏/自然现象概率）、设置公告
- **v0.6.1**：僵尸在聚落附近游荡、静止不切换行走帧（不抽搐）、集结点红旗+文字标注
- **v0.7.0**：开始界面+自动存档（GZIP 序列化/继续或新世界/每10s+onPause保存）、全图缩放（动态 minZoom/`全`按钮/8px概览底图）、时代由科技带领（TECH_GRIND_STONE→BRONZE→IRON）、每时代危机（寒潮/洪水/旱灾/尸潮）、按无作弊自动模拟优化节奏（225/465/557s、9/9科技）、设置公告更新
- **v0.8.0**：取消集结点、士兵固定守兵营/市政厅；僵尸聚落 AI 重做（等级智力、绕障/报信/组队夜袭/撤退/回防、墓地/骨塔/图腾可攻打）；观察者点空白收起面板与短教程；群山改为跨格程序化不规则山峰；种子减量+上限+过期、树 60s 长成、木材基础4/伐木场+1；定时尸潮夜袭预警、维护费（额外口粮+建筑维护+受损维修）；危机真实效果与专属视觉、没防住可拆建筑/感染但可重建；开始界面重做删底部小字；整体 UI 打磨；测试 223 项全过
- **v0.9.0**：高清素材化（48px 地形瓦片/预渲染连绵大山/天气危机特效贴图/开始界面整幅插画/按钮素材）；移除每帧程序化山体与天气粒子循环，山体烘焙进分块缓存；山改为整座连绵大山脉素材；素材透明漏洞修复；APK 约 800KB，测试 223 项全过
- **v0.10.0**：动态海面 8 帧无缝水波（2×2 合并+象限裁剪）、远景 LOD 干净色块概览并隐藏细小物件、山体改为 48px 自动拼块与碰撞格一致、人物身体半径碰撞+卡山自动推出、村民发现僵尸跑去向士兵/兵营报信并触发士兵查看（不再原地抽搐）；测试 227 项全过，APK 约 1.3MB
- **v0.11.0**：384px 大范围动态海面与河流独立流纹；LOD 延后；山体柱顶不规则山峰+斜坡边；草地去掉树叶纹；村民/士兵 BFS 绕障寻路；村民到达守卫后才报警；士兵目标不抽搐；村民分离与目标占用；测试 228 项全过
- **v0.12.0**：真实海面（640px 8 帧双层波浪着色器+平滑水深渐变+岸边浪花）、水循环河流与湖泊（高程 Priority-Flood 汇水、树枝状水系、平滑距离场连续弯曲河道、上游细下游宽、流纹沿流向、入海无河岸残留）、整图一条连绵大山脉（512×384 高清山体素材链+羽化边缘+山脚松林+8 子格/格精细碰撞）、低精度分块 LOD 延后到每格 6px 才概览；测试 228 项全过
- **v0.12.1**：修复缩放卡顿（中等缩放改为预渲染整图陆地层常驻内存，取消分块缓存切换时的清空重建，`smoothTerrainStrip` 分带烘焙、LRU 256、河流动画只在近景逐格绘制）；测试 228 项全过
- **v0.13.0**：高分辨率生物建模与建筑重做（tools/art_hi.py 比例化建筑/通用人形/僵尸/动物/废墟，实体贴图双线性过滤，建筑宽高比与碰撞一致）；测试 228 项全过

## 新会话快速开场建议
直接说：“继续做《僵尸与帝国》，先读 `/root/workspace/zombies-empire/HANDOFF.md`，项目在 `/root/workspace/zombies-empire`，token/签名路径见文档。当前 v0.13.0 已发布，下一步按我新需求改。自动模拟/平衡优化是给你的开发规则，不是游戏功能。”
