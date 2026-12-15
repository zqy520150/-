# 僵尸与帝国

安卓原生 Java 像素风大世界游戏：上帝视角经营人类文明，在由海洋包围的多块大陆上抵御无尽僵尸潮，航海远征、驯养动物、发展畜牧与狩猎。
半塔防玩法——有箭塔、兵营、拒马和火盆，但核心是建造与经营；**任何建筑（包括市政厅）被摧毁都不会导致游戏失败**。

## v0.2 大世界

- **多大陆与海洋**：地图 2496×1728（104×72 格，每格 24 世界单位），外圈是大洋；3 块不规则大陆（故土大陆、东境大陆、北境大陆）+ 零散小岛。镜头可**单指拖动平移、双指捏合缩放**（缩放 0.30×–2.4×），左下角小地图可点击跳转，另有 +/- 与“主城”按钮。
- **河流**：每条大陆 2–3 条河，从内陆高地发源，蜿蜒流经草地/森林，最终汇入大海（有出海口），把陆地慢慢冲刷成水道；陆上单位可涉水慢行，土路跨河处会变成木桥。
- **地貌**：深海/海洋/浅海/河、沙滩、草地、森林、岩石山地；地形影响移动速度（森林 0.85×、岩石 0.62×、河 0.55×）与建造（只能建在草地/森林/沙滩，水里、河里、山上不行）。
- **动物**：野生鹿、野猪、野兔（会躲避人类和僵尸）；家畜牛、羊、鸡。
- **食物与畜牧**：金币、材料之外新增**食物**。农田产食物；人口会消耗食物；食物不足时人口增长与征兵暂停（不会饿死失败）。创造模式可建：
  - 牧场（35 材料）：养牛/羊/鸡，家畜持续产食物
  - 猎人小屋（30 材料）：出猎人，自动猎杀野生动物，带回食物
  - 码头（30 材料）：必须建在已殖民大陆的海边
- **航海远征**：拥有码头后右侧出现“远征”按钮，消耗 120 金 + 40 材料 + 30 食物派帆船去未殖民大陆，抵达后自动建新殖民地（市政厅、民居、箭塔、居民与守军），镜头会自动移过去。再点一次可去下一块大陆。32 格可建的绿色范围仍由房屋与人口决定。
- 原有内容保留并扩展：村民自动修土路（人类在土路上 ×1.4）、时代演进（旧石器→新石器→青铜→铁器）、箭塔/兵营/民居/农田、特殊建筑（伐木场/采石场/拒马/火盆）、人类 4 套外观与僵尸 3 套肤色/破衣变体、随机初始村落与墓地位置、自动更新。

## 画面

全部生物、建筑、工具、地形、动物都是手写像素矩阵（`tools/make_art.py` 生成 PNG，无占位方块/圆点）。世界由 16×16 像素瓦片拼成（草、森林、沙滩、岩石、河流、浅/深海、木桥等），整张世界烘焙成位图后按镜头裁剪缩放绘制。

![世界地图预览](tools/preview/world_tiles.png)

## 构建与发布

```bash
bash build.sh 0.2.0 2            # 生成 dist/ZombiesAndEmpire-0.2.0.apk
bash publish.sh 0.2.0 2 "说明"    # 打包并发布到 GitHub Release
```

- 工具链：系统自带 `javac`、`aapt`、`dx`、`zipalign`、`apksigner`、Android 23 平台。
- 签名密钥不在仓库里：默认读取 `~/.dsh/secrets/zombie-empire.jks` 与 `~/.dsh/secrets/ze-ks-pass`，可用 `ZE_KEYSTORE` / `ZE_KS_PASS` / `ZE_KS_ALIAS` 覆盖。
- 发布使用 `~/.dsh/secrets/gh502`（GitHub token），目标仓库 `zqy520150/-`。

## 测试

```bash
mkdir -p tests/out
javac -d tests/out src/com/zqy/zombieempire/World.java src/com/zqy/zombieempire/Game.java src/com/zqy/zombieempire/VersionUtil.java tests/GameTest.java
java -cp tests/out com.zqy.zombieempire.GameTest
```

覆盖：大世界生成（多大陆、河流入海、四周海洋、殖民点/墓地合法）、建造规则与地形、无失败机制、材料/创造范围/特殊建筑、动物/食物/牧场/打猎、土路与加速、波次与感染、航海远征殖民、时代演进、挂机不崩、自动玩家模拟，共 151 项。

## 目录

```
src/com/zqy/zombieempire/
  World.java         大世界生成（多大陆、海洋、山地、森林、河流、殖民地/墓地）
  Game.java          纯 Java 游戏引擎
  GameView.java      渲染 / 瓦片世界 / 可缩放镜头 / 小地图 / HUD / 触控 / 轮盘
  MainActivity.java  全屏入口 + 更新下载与安装流程
  Updater.java       GitHub Release 检查 + 镜像下载
  InstallActivity.java 系统安装器回调
  VersionUtil.java / UpdateInfo.java
assets/sprites/      像素素材（PNG）
res/mipmap-*/        应用图标
tools/make_art.py    素材生成器；tools/preview/ 预览图
tests/GameTest.java  引擎测试；WorldDebug/WorldRender 世界生成检查
```
