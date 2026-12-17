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
- 最新已发布：**v0.7.0 / versionCode 13**（开始界面+自动存档、全图缩放/「全」按钮、科技带领时代、每时代危机、自动模拟平衡优化）。APK 约 216KB。

## ★ 下一轮待做需求（v0.7.0 之后，已和用户确认，尚未实现）
> 上一个会话讨论的完整结论都在这里；下一个会话直接按这份清单做，不用重新问。改完打新版本（建议 v0.8.0 / versionCode 14）。

### 一、内容与体验
1. **取消集结点**：删掉点地面设集结点（`Game.setRally()` / `hasRally` / rally 坐标）、红旗与"集结点"文字、底部"点地面集结士兵"提示；士兵不再受集结点指挥（`updateSoldier()` 里 `hasRally` 分支删掉），只在兵营/市政厅附近巡逻守备。相关测试与 `observer` 文本同步。
2. **僵尸重做（不是单纯"分散"）**：用户明确不要只靠随机分散降密度，要**有智商、认聚落的僵尸 AI**：
   - 僵尸能"看见"并记住自己的聚落（home/nest），以聚落为据点活动；
   - **等级越高智力越高**：Lv1-2 附近游荡+本能追击；Lv3-4 巡逻、发现敌人回巢报信、简单绕障碍；Lv5-6 组队夜袭、优先攻击箭塔/兵营等威胁、受伤撤退、聚落被攻击时回防；
   - 按角色/分工站位和移动，减少互相重叠/挤成一团/等级字糊在一起（不是靠拉大随机出生点糊弄）；
   - 僵尸聚落建筑要有明确分工（出怪/守卫/升级等）并可以侦察、攻打、清理；人类建筑分工也要清晰。
3. **观察者模式 bug（截图指出的）**：面板右上写"点空白取消"，但点旁边草地后并没有收起面板，反而回到"点击建筑·人类·僵尸查看详情"的教程文字。要求：点空白立即**清除选中并收起面板**；教程只在首次进入观察模式时短暂出现，不要常驻。相关 `GameView.pickObserve()` / `drawObserver()` / 底部提示。
4. **山体改造（截图指出的）**：现在 ROCK 是正方形瓦片拼成的灰墙，边缘台阶状、不像山。要求改成**崎岖不平、轮廓不规则、有层次感的群山/岩壁**（山脊、前坡、阴影、锯齿边缘，别正方格），仍然不可通行、建筑不能建。涉及 `World.ROCK` 渲染（GameView 分块/概览/可能 auto-tile 或多层绘制）与 `tools/make_art.py` 的 `tile_rock_*`。
5. **种子满地（截图指出的）**：砍树掉 1-2 颗种子，村民没及时捡导致满地种子图标。要求减少掉落、种子有过期/上限（或自动处理/更快拾取），地面别满屏种子。涉及 `finishFellTree()`、`seeds`、村民拾取逻辑与渲染。
6. **树木生长太快**：`TREE_GROW_TIME=26f` 太快；先按约 **60 秒**量级，再结合木材收益和维护费调成健康值（树苗绘制高度按 44*(0.28+0.72*frac) 同步）。`Game.TREE_GROW_TIME`、`drawTree()`、相关测试。
7. **木材收入降低**：目前 30 分钟自动模拟能堆 7000+ 木材太多。暂定 `woodPerTree()` 基础 6→约 4、伐木场每座 +2→+1（最多 2 座），具体取"不爆仓、也不卡死"的健康值；配合下面的维护费一起调。
8. **重做开始界面**：用户觉得现在开始界面太简陋、像临时演示页。要做成正式游戏氛围（更好构图、光影、层次、动效、精致按钮）。**删掉底部半透明开发者小字** `v0.7.0 · 自动存档 · 每 24 分钟一个昼夜 · 旧石器→铁器`；版本号/公告/存档说明收进"设置/关于"。相关 `GameView.drawStartScreen()` 底部 drawText。
9. **整体视觉/UI 打磨**：HUD、按钮、角色/僵尸表现统一提升，别像临时拼的。

### 二、要加的难度（只保留这三项）
1. **定时夜袭 / 尸潮**：每隔一段时间从最近的僵尸聚落派出（智能）队伍扑向殖民地，提前倒计时/预警；规模和强度随聚落等级和时代增长；平时仍不是全图乱追。配合上面的僵尸 AI（组队、选目标、撤退/回防）。
2. **资源维护费**：士兵/猎人/学者持续消耗食物，建筑受损需要木材维修，人口越多食物消耗越大；让木材/食物不能无限囤积。仍不永久失败（建筑毁可重建）。
3. **危机动真格 + 必须有视觉特效**（不能只有数值效果）：
   - 寒潮：飘雪、冷蓝结霜屏幕、冻伤/行动变慢、耗粮增加；
   - 洪水：暴雨、水位上涨/泥泞、农田和土路受损、减产与行动变慢；
   - 旱灾：热浪泛黄、土地龟裂、浆果停止结果/收获大减；
   - 尸潮：红色警报、更多智能僵尸扑来；
   - 没防住会被拆建筑、感染村民（仍可重建，不永久失败）；撑过去才拿奖励。
   - 现有危机逻辑在 `Game.CRISIS_*` / `updateCrisis()`，视觉在 `GameView.drawTimeWeather()`，需增强危机专属特效。

### 三、明确不做 / 已取消
- **不做三档难度选择**（悠闲/普通/残酷取消）
- **不做**"夜晚僵尸更强 / 聚落放任自动加速"这条可选内容
- 不再把"单纯分散僵尸"作为降密度方案（改为上面有智慧的聚落 AI）
- **自动模拟与平衡优化是给 AI 的开发规则，不是游戏功能**：不要做进游戏 UI、不要当卖点；用户说过"无作弊不用跑"，按需用内部模拟/测试调数值即可

## 测试
```bash
cd /root/workspace/zombies-empire
mkdir -p tests/out
javac -d tests/out src/com/zqy/zombieempire/World.java src/com/zqy/zombieempire/Game.java src/com/zqy/zombieempire/VersionUtil.java tests/GameTest.java
java -cp tests/out com.zqy.zombieempire.GameTest
```
当前 **209 项全部通过**（含 30 分钟无作弊机器人自动模拟）。`tests/WorldDebug.java`、`tests/WorldRender.java` 可生成世界生成检查图（`tools/preview/world_tiles.png` 等）。

## 架构
- 纯 Java 引擎（不依赖 Android，便于测试）：
  - `World.java`：**v0.6 类地球单大陆生成**。320×200 格，每格 24 世界单位（7680×4800）。`CONTINENTS=1`，一整块大陆（7 个椭圆陆块 + warp 噪声）被海洋包围，内陆发源 14 条河流入海；`landCells[0]` 存陆地格。地形 byte：DEEP/OCEAN/SHALLOW/RIVER/BEACH/GRASS/FOREST/ROCK/GRAVE/BRIDGE。**ROCK（山岩/悬崖）v0.6 起 `isWalkable=false`**（生物不能走、建筑不能建，用来当竖向障碍）；河流/森林可走只是减速；清理孤立浅海 + `removeTinyIslands(24)` 清碎岛；海面小岛 `continent=-1`。大陆上 2 个墓地、1 个推荐殖民点。种子可复现；`new World` 约 50~100ms（桌面）、`new Game` 约 50ms。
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
    - **僵尸游荡（v0.6.1）**：僵尸有 `wanderTimer/wanderX/wanderY`；没目标时在 `homeX/homeY` 周围随机挑 24~112 单位的可达目标点慢慢走（0.34×速度），到点稍停 0.8s 再换点；离聚落超过 `ZOMBIE_LEASH-40` 会回巢；仍然全图拴绳在聚落附近，不会冲向远处殖民地。**v0.6.1 动画修复**：`drawZombie()` 只有 `z.vx/z.vy` 非零（真的在走）才切换两帧行走图，否则固定第 0 帧；`updateHumans()` 也只在坐标真的变化时累加 `animT`，避免站桩/工作/僵尸原地切换帧造成“抽搐”。
    - **士兵（v0.4.2 + v0.5 巡逻）**：哨位 = 玩家点的集结点（同大陆）否则兵营/市政厅；只在哨位 `SOLDIER_SIGHT=250` 内找僵尸、追击不超过 `SOLDIER_LEASH=190`，不再跨图冲向僵尸；僵尸逼近哨位时会就地迎战。**v0.5**：没目标时 `updateSoldierPatrol()` 在哨位周围 40~115 随机巡逻点慢速走动（0.42×速度），不再原地站桩。猎人只自卫（100 内僵尸）+ 打猎（360 内野生动物）。
    - **观察者模式数据（v0.5/v0.6）**：`Game.buildingSummary(Building)`（真实数值：耐久/造价/作用/周期/射程/每分钟伤害/范围/上限/当前计数/重建价/研究点等）、`humanSummary(Human)`（生命/速度/状态/物品与武器护甲/研究产出/归属）、`zombieSummary(Zombie)`。**v0.6 士兵武器/护甲不再写死按时代，而是按科技树**：`soldierGearTier()` 0..4、`soldierWeaponItem()`、`soldierArmorItem()`；贴图由 `GameView.humanSpriteName()` 按 tier 选 `soldier_e0_stone_v*`/`soldier_e0_v*`（木柄矛）/`soldier_e1_v*`（石制长矛）/`soldier_e2_v*`（青铜）/`soldier_e3_v*`（铁甲）。
    - **文明科技树（v0.6/v0.7）**：常量 `TECH_STONE_BLADE=0…TECH_IRON=8`、`TECH_NAMES/ERA/PREREQ/AUTO_TIME/RESEARCH_COST/DESC`；状态 `techUnlocked[]/techProgress[]/researchPoints`。线性链：尖锐石块(初始)→火种(55s)→木柄长矛(75s)→磨制石器(95s，需时代0；同时是进入新石器的科技门槛)→农耕(90s，需时代1；农田/牧场每次收获+1)→结绳记事(100s，需时代1；解锁 ACADEMY 建造)→青铜冶炼(24 研究点，需时代1；同时是进入青铜的门槛)→文字(18 研究点，研究效率+25%，需时代2)→铁器冶炼(36 研究点，需时代2；同时是进入铁器的门槛)。`TECH_ERA={0,0,0,0,1,1,1,2,2}`、`ERA_TECH_REQ={-1,3,6,8}`；**时代推进 `checkEraAdvance()` 需要人口/房屋+对应科技**。`updateTech(dt)` 一次推进一项；早期 `AUTO_TIME>0` 靠时间自动领悟，后期消耗研究点。**科研人员**：`H_SCHOLAR=3`，`ACADEMY=12`（轮盘建筑 40 木，每 20s 出 1 名，上限 1/座），学者存活时 `researchPoints += 0.25×研究效率×dt`；各时代名称 `ERA_RESEARCHER_NAMES={"长老","巫祝","史官","学者"}`，研究建筑 `ERA_ACADEMY_NAMES={"长老棚","祭坛","学宫","书院"}`；`researcherName()/academyName()/academyStudyTool()/buildingTypeName()/humanDisplayName()`。观察者面板点左上角科技进度可打开 `drawTechTree()`。
    - **时代危机（v0.7）**：常量 `CRISIS_NONE/COLD/FLOOD/DROUGHT/HORDE`、`CRISIS_NAMES={"平静","寒潮","洪水","旱灾","尸潮"}`、`CRISIS_FIRST_DELAY=90s`、`CRISIS_INTERVAL=210s`、`CRISIS_DURATION=40s`；状态 `crisisKind/crisisTime/crisisCooldown/crisisCount/crisisSurvived`。`crisisKindForEra(era)`：旧石器寒潮、新石器洪水、青铜旱灾、铁器尸潮；`startCrisis()/endCrisis()/updateCrisis(dt)/spawnHordeCrisis()`。效果：`crisisFoodMul()`（寒潮1.5/洪水1.12/旱灾1.22）、`crisisHarvestMul()`（寒潮0.85/洪水0.5/旱灾0.72）、`crisisMoveMul()`（洪水0.85）、`crisisBerryRegenMul()`（寒潮/旱灾0.55）；尸潮在殖民地 130~200 距离生成 6 只僵尸（1 巨尸+2 疾行者+3 行尸，Lv2）；危机结束 `researchPoints += 1`、`crisisCooldown=210~270s`；进入新时代若平静则 `crisisCooldown=min(…,10s)` 确保新时代遇到自己的危机。HUD 左上在危机时显示红色“危机：名称 剩余秒 · 说明”。`ERA_POP_REQ={0,12,18,24}`、`ERA_HOUSE_REQ={0,4,7,10}`。
    - **自动模拟规则（v0.7）**：`tests/GameTest.autoBalanceTests()`（无作弊机器人，30 分钟，20tick/s）是开发前必须跑的检测；`botPlaceMain/botBuild` 围绕所有房屋锚点找合法轮盘位置，按优先级建造；输出到达各时代秒数、科技、人口/建筑/僵尸峰值、危机次数、资源；当前基准：[0,225,465,557]s、9/9 科技、人口峰值25、建筑峰值26、危机8(度过8)、木7252食35。据此调过科技时间/研究点成本/研究速率/时代门槛。规则是给开发者的，不要做进游戏 UI。
    - **时间/昼夜/自然现象（v0.6）**：`DAY_LENGTH=1440s`（现实 24 分钟=游戏 24 小时），`START_HOUR=8`；`hourOfDay()` 每 60 秒现实=1 游戏小时；`dayPhase()`：4~7 凌晨、7~17 白天、17~20 黄昏、其余黑夜；`clockText()`。天气：`decideWeather(roll)` 危险雷暴 4%、普通（小雨/薄雾/微风）18%、其余晴朗；每游戏日 roll 一次，`weatherKind/weatherTime/weatherOrdinaryCount/weatherDangerCount`，自然现象持续 40~90s。渲染在 `GameView.drawTimeWeather()`（夜晚蓝黑暗化、星空+月亮、黄昏/凌晨暖黄光晕、雨线/闪电/雾/风线）。
    - **墓地远离**：`relocatePortalsAway(cx,cy,continent)` 在主建筑落成/新殖民地建立时把该大陆墓地挪到离殖民地尽可能远处（目标≥520，受大陆大小限制）。
    - **动物**：鹿/野猪/野兔（野生，会逃跑）、牛/羊/鸡（牧场家畜）。`faceHold` 0.3s 朝向保持 + 逃跑滞回（68 进入、118 退出 + 200 硬退出）防鬼畜抖动。
    - **航海远征**：有 DOCK 且仍有未殖民大陆时右侧出现“远征”按钮；消耗 50 木材+30 食物；`ships` 从最近码头直线驶向 `world.site[c]`，到达后 `foundColony` 建一座市政厅 + 3 村民 + 1 士兵（不预建其它），并把该大陆墓地挪远；`focusPending` 会让镜头移过去。
    - **土路**：开局随主建筑 `initRoads()` 只在市政厅附近修十字小径（v0.4.1 起不再铺一条通往僵尸墓地的长路）；村民每 2.4–3.8s 免费朝最近的人类建筑延长土路（`MAX_ROAD_CELLS=280`；**v0.4.2 起不再扣木材**，这是之前“木材莫名减少”的原因）；人类在 road 格上移速 ×1.4（`humanSpeedMul`）；跨河 road 格变 BRIDGE（绘制 tile_bridge）。
- `GameView.java`（约 1300 行）：
  - 全屏地图、无 HUD 长条大黑框。镜头：`camX/camY` 世界中心、`zoom` minZoom–2.6、`ppu = (viewW/1000)*zoom`；单指拖动平移、双指捏合缩放。**v0.7 全图缩放**：`minZoom` 按视图/世界尺寸动态算出（整张 320×200 能装下，约 0.095）；小地图下 `全` 按钮（`fullMapRect`）一键缩到 `minZoom` 并居中；`− + 城` 变 `全 − + 城`；可见分块 >56 时 `drawMap` 改用 `overviewBmp`（8px/格 整图概览 2560×1600 RGB_565 ≈8MB）避免分块缓存爆炸。
  - **开始界面 + 存档（v0.7）**：`startScreen` 默认 true；`layoutWorld()` 在无 world 时不创建世界（只设开始界面），`drawStartScreen()`（星空/月亮/城镇与僵尸剪影/标题/继续或开始按钮/版本）；点 `startContinueRect` → `continueGame()` 读 `files/savegame.bin`（GZIP+ObjectInputStream，`Game`/`World` 及全部嵌套实体类 `implements Serializable`）；点 `startNewRect` → `startNewWorld()` 新随机种子并立即 `saveGame()`。`saveGame()` 用 GZIP+ObjectOutputStream 写 `files/savegame.tmp` 后 rename；`step()` 每 10s 自动存、`onAppPause()/onDetachedFromWindow()` 都存；`setupGame()` 统一重置 UI、构建缓存、镜头。`GameView.onTouchEvent`/`onDraw` 在 `startScreen || game==null` 时只画/处理开始界面（更新弹窗仍可覆盖）。存档序列化往返有测试。
  - 世界底图（v0.5 分块）：不再整张烘焙；`chunkCache`（LRU 96 块）按 **8×8 格一块**懒生成 256×256 RGB_565（`chunkBitmap(cx,cy)`，`BG_TILE_PX=32`），`drawMap` 只画可见块；生成块时若 `game.onRoadCell` 为真直接画 dirt/bridge 瓦片（缓存淘汰后土路也不会丢）；土路事件 `drainRoadEvents()` 仍会即时 `paintRoadTile()` 改对应块。小地图 `minimapBmp` 为 320×200 ARGB（约 0.25MB），由 World.terrainColor 生成。
  - 极简 HUD：左上木材/食物胶囊 + 时代/人口 + 时钟/天气 + “当前科技进度 ▸科技树”（v0.6，`techInfoRect` 可点开科技树面板）；**v0.7 危机时在左上再显示红字“危机：名称 剩余秒 · 说明”**；顶部中间只在有事件时显示消息胶囊；右上“设置”按钮、小地图与 `全 − + 城`；右下“建造/退出”+ 左侧 **“观察”按钮**（眼睛图标），有码头时其上是“远征”按钮（单大陆无目标时不会出现）；底部中间轻量提示文字。**底部四个建造卡片已删除**（v0.4），全部建筑都在轮盘里。
  - **观察者模式（v0.5 + v0.6 立绘）**：`observeMode`/`toggleObserve()`/`pickObserve()`/`drawObserver()`；和建造模式互斥、游戏不暂停；点击建筑/人类/僵尸选中，点空白取消；左上浮动面板（`observePanelRect` 挡住点击）标题“观察者模式”，**左侧画所选对象立绘**（`drawPortraitSprite()`，人类/僵尸会随动画换帧，士兵按科技树 tier 换贴图），右侧显示物品/武器/护甲/工具/研究产出/状态；没有选中时显示提示。
  - **科技树面板（v0.6）**：`techOpen`，`drawTechTree()` 全屏遮罩 + 9 个节点列表（时代分组、✓已领悟/▸当前/·未解锁、领悟进度或研究点、底部说明）；暂停游戏，点关闭/点面板外关闭。
  - **设置/公告（v0.6）**：设置里“检查更新/公告/关于我们/关闭”；`announceOpen` + `ANNOUNCEMENT` 文本（v0.6 更新内容），公告页可关闭返回设置。
  - **六边形建造范围**：`Game.HEX_R=27`，尖顶 axial 坐标系（`worldToHex`/`hexCenterX/Y`），进入建造模式才绘制，按 `inBuildZone` 且 `world.isBuildable` 过滤；**长按 330ms** 触发 `openRadialAt()`，取六边形中心并弹出 **10 项轮盘**（每个图标下方显示木材价；`ACTION_MOVE` 选扇区，`ACTION_UP` 调 `game.tryPlaceWheel(Game.SPECIAL_TYPES[sel], hx, hy)`；滑回中心取消；轻点不弹轮盘，拖动仍平移）。`step()` 里检查 `pressing` 计时。
  - **设置/关于**：`settingsOpen/aboutOpen`，设置里有“检查更新”（调 `host.checkUpdate(true)`，应用内网络检查）、“关于我们”（版本、简介、仓库）、关闭；关于页从 PackageManager 取 versionName。
  - **更新弹窗**：`UpdateInfo`/`Updater` 走 GitHub API（repo `zqy520150/-`）；三种镜像前缀 `ghfast.top`/`gh-proxy.com`/`ghproxy.net` + 直连，写入 cache 后校验 zip，`PackageInstaller` 安装（`InstallActivity` 回调），需要用户系统确认/未知来源权限，**不会跳浏览器**。
- 所有精灵由 `loadSprites()` 读 `assets/sprites/<name>.png`；**新增素材必须加入 `ALL_SPRITES`**（或 HUMAN_SPRITES）否则运行时拿不到位图。v0.5 新增时代士兵 `soldier_e{0..3}_v{0..3}_{a,b}`；**v0.6 新增** `soldier_e0_stone_v{0..3}_{a,b}`（初始尖锐石块）、`scholar_e{0..3}_{a,b}`（4 个时代科研人员）、`academy`/`ruin_academy`；`tile_rock_0/1` 改为竖向岩壁（顶部亮脊/竖向条纹/底部阴影/裂隙/苔藓），`make_rock_tile(seed)`。
  - 海面波光 `drawWaterShimmer()` 固定在世界 96 单位网格上缓慢明暗（不再按秒随机跳位置）；`World` 生成时 `removeTinyIslands(24)` 清掉 <24 格碎岛，海面小岛 `continent=-1`（不再占用 3/4 越界编号）；`MainActivity` 通过反射设置 `layoutInDisplayCutoutMode`（SHORT_EDGES/ALWAYS）铺满刘海屏；`onApplyWindowInsets()` 变化只更新安全边距并重绘，**不再调用 `layoutWorld()` 重置世界**。
- `MainActivity.java`：全屏沉浸、`setContentView(GameView)`、1.8s 后静默检查更新、onPause/onResume 通知 view；其余更新逻辑同旧版。
- `AndroidManifest.xml`：`package="com.zqy.zombieempire"`，minSdk 23、targetSdk 30，`android:screenOrientation="landscape"`，权限 INTERNET / ACCESS_NETWORK_STATE / REQUEST_INSTALL_PACKAGES；label 僵尸与帝国；versionName 当前 `0.7.0` versionCode `13`。
- 素材：`tools/make_art.py`（全部手写像素矩阵/调色板生成 PNG；包含 4 套人类外观、3 套僵尸肤色变体、时代士兵/初始石片士兵/学者、动物、建筑、地形瓦片、图标等；`make_variants()` 生成 `villager_0..3_a/b`、`soldier_e{0..3}_v{0..3}_a/b`、`soldier_e0_stone_v{0..3}_a/b`）。改素材后 `python3 tools/make_art.py`。`assets/sprites/` 目前 192 张 PNG。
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
- 数值平衡由 `tests/GameTest.autoBalanceTests()` 无作弊机器人 30 分钟自动模拟检测并已据此优化：基准 [0,225,465,557]s 进入旧石器/新石器/青铜/铁器，9/9 科技，人口峰值25、建筑峰值26，8 次危机全部度过，四种危机都出现；测试约束“新石器不早于150s、青铜需比新石器晚120s以上、铁器不晚于900s”。后续改数值先跑该模拟。僵尸仍只守聚落（尸潮危机除外）。
- 僵尸聚落扩建只是 `nestLevel[]` + 墓周 `zombie_totem` 贴图 + 更高等级僵尸；没有可进攻/摧毁的僵尸建筑或僵尸主动建新聚落。
- 动物/僵尸/人类寻路仍是直线+滑步，没有完整寻路；村民用 `walkableLine()` 过滤隔海目标 + 1.4 秒卡住超时/25 秒黑名单防卡死；帆船直线航行可能穿过陆地。
- 拥堵上限：同屏 64 僵尸时聚落会暂停出怪直到僵尸死亡（无波次）。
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
- **v0.7.0（当前）**：开始界面+自动存档（GZIP 序列化/继续或新世界/每10s+onPause保存）、全图缩放（动态 minZoom/`全`按钮/8px概览底图）、时代由科技带领（TECH_GRIND_STONE→BRONZE→IRON）、每时代危机（寒潮/洪水/旱灾/尸潮）、按无作弊自动模拟优化节奏（225/465/557s、9/9科技）、设置公告更新

## 新会话快速开场建议
直接说：“继续做《僵尸与帝国》，先读 `/root/workspace/zombies-empire/HANDOFF.md`，项目在 `/root/workspace/zombies-empire`，token/签名路径见文档。当前 v0.7.0 已发布，下一步按我新需求改。自动模拟/平衡优化是给你的开发规则，不是游戏功能。”
