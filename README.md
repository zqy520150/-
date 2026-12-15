# 僵尸与帝国

安卓原生 Java 像素风游戏：上帝视角经营人类帝国，抵御从墓地涌出的无尽僵尸潮。
半塔防玩法——有箭塔、兵营、拒马和火盆，但核心是建造与经营；**任何建筑（包括市政厅）被摧毁都不会导致游戏失败**，攒够资源重建后继续即可。

## 玩法

- **金币建筑**（底部卡片 → 点空地建造）：箭塔（自动放箭）、兵营（训练士兵）、民居（增加人口与金币）、农田（金币收入）。
- **士兵**：自动迎击附近僵尸；点地面可设集结点，没敌人时士兵会去那里集合。
- **创造模式**（右下“建造模式”按钮）：村民不断收集**材料**，进入后地图显示绿色**建造范围**（半径由房屋数与人口决定：`R = 72 + 房屋×12 + 人口×2.5`）。在范围里**长按某个方格**会弹出环形菜单，按住滑动选择，松手建造：
  - 伐木场（25 材料）：提高材料收入
  - 采石场（30 材料）：提高材料收入
  - 拒马（10 材料）：高血量路障，吸引僵尸攻击
  - 火盆（20 材料）：持续灼烧附近僵尸
- **土路**：村民会自动用材料把土路一段段修出去（消耗 1 材料/段）；人类（村民、士兵）走在土路上移动速度 ×1.4。
- **时代**：人口与房屋达标后人类自动演进：旧石器时代（打制石器）→ 新石器时代（磨制石器）→ 青铜时代（青铜器）→ 铁器时代（铁器），工具越好，战斗与采集效率越高（×1.0 / 1.15 / 1.32 / 1.52）。
- **无尽波次**：第 3 波出现疾行者、第 5 波巨尸、第 7 波喷吐者（远程吐酸）；同屏僵尸到 64 只时下一波会暂停，清掉一部分后继续。被咬死的村民有概率爬起变成行尸。
- **无失败**：没有 Game Over；市政厅被拆后可在原址花 120 金重建。记录最高波次。
- **自动更新**：启动时静默检查 GitHub Release，有新版本会在游戏内提示，应用内下载（带加速镜像）后拉起系统安装器（安卓要求用户确认安装）；右上角“更新”可手动检查。

## 画面

全部生物、建筑、工具、地形都是手写像素矩阵（`tools/make_art.py` 生成 PNG，无占位方块/圆点）。
- 左岸是一条弯曲的河：逐像素柔和岸线、由浅到深的水色、泡沫与沙岸/卵石/芦苇，水面有流动反光。
- 草地是成簇草叶 + 零星小花的瓦片；土路/石砖广场/墓地泥土为逐像素铺装。
- 竖屏全屏（`android:screenOrientation="portrait"`）。

## 构建与发布

```bash
bash build.sh 0.1.0 1            # 生成 dist/ZombiesAndEmpire-0.1.0.apk
bash publish.sh 0.1.0 1 "说明"    # 打包并发布到 GitHub Release
```

- 工具链：系统自带 `javac`（Java 21）、`aapt`、`dx`、`zipalign`、`apksigner`、Android 23 平台。
- 签名密钥不在仓库里：默认读取 `~/.dsh/secrets/zombie-empire.jks` 与 `~/.dsh/secrets/ze-ks-pass`，可用环境变量 `ZE_KEYSTORE` / `ZE_KS_PASS` / `ZE_KS_ALIAS` 覆盖。
- 发布需要 `~/.dsh/secrets/gh502`（GitHub token），目标仓库 `zqy520150/-`。
- 版本号写在 `AndroidManifest.xml`，`build.sh`/`publish.sh` 会按参数改写。

## 测试

```bash
mkdir -p tests/out
javac -d tests/out src/com/zqy/zombieempire/Game.java src/com/zqy/zombieempire/VersionUtil.java tests/GameTest.java
java -cp tests/out com.zqy.zombieempire.GameTest
```

玩法和数值逻辑全部在纯 Java 的 `Game.java` 里（不依赖 Android），测试覆盖建造规则、无失败机制、波次/血量成长、感染、挂机不崩、材料/创造模式/范围、土路与加速、时代演进、自动玩家模拟等。

## 目录

```
src/com/zqy/zombieempire/
  Game.java          纯 Java 游戏引擎（实体、经济、波次、材料、土路、时代）
  GameView.java      渲染 / 像素地形 / HUD / 触控 / 长按轮盘 / 更新弹窗
  MainActivity.java  全屏入口 + 更新下载与安装流程
  Updater.java       GitHub Release 检查 + 镜像下载
  InstallActivity.java 系统安装器回调
  VersionUtil.java   版本号比较
  UpdateInfo.java    更新信息
assets/sprites/      生成的全部像素素材（PNG，原始分辨率）
res/mipmap-*/        应用图标
tools/make_art.py    像素素材生成器 + 预览拼图
tools/preview_terrain.py  地形渲染思路预览
tests/GameTest.java  引擎测试
```
