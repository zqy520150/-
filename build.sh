#!/bin/bash
# 打包《僵尸与帝国》APK。
# 用法: bash build.sh <versionName> [versionCode] [--no-bump]
# 默认会把 AndroidManifest.xml 的版本号改成传入值（不自动提交 git）。
set -euo pipefail
cd "$(dirname "$0")"

VERSION_NAME="${1:-0.1.0}"
VERSION_CODE="${2:-1}"
OUT_NAME="ZombiesAndEmpire-${VERSION_NAME}.apk"

ANDROID_JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
DX=/usr/lib/android-sdk/build-tools/debian/dx
AAPT=aapt
WORK=build
DIST=dist
KEYSTORE="${ZE_KEYSTORE:-$HOME/.dsh/secrets/zombie-empire.jks}"
KS_ALIAS="${ZE_KS_ALIAS:-zombieempire}"
KS_PASS="${ZE_KS_PASS:-$(cat "$HOME/.dsh/secrets/ze-ks-pass" 2>/dev/null || true)}"

if [ ! -f "$KEYSTORE" ] || [ -z "$KS_PASS" ]; then
  echo "缺少签名密钥：$KEYSTORE 或密码文件 ~/.dsh/secrets/ze-ks-pass"
  echo "可用环境变量 ZE_KEYSTORE / ZE_KS_PASS / ZE_KS_ALIAS 指定。"
  exit 1
fi

rm -rf "$WORK"
mkdir -p "$WORK/classes" "$DIST"

sed -i -E "s/android:versionCode=\"[0-9]+\"/android:versionCode=\"${VERSION_CODE}\"/" AndroidManifest.xml
sed -i -E "s/android:versionName=\"[^\"]+\"/android:versionName=\"${VERSION_NAME}\"/" AndroidManifest.xml

"$AAPT" package -f -M AndroidManifest.xml -S res -A assets -I "$ANDROID_JAR" -F "$WORK/base.apk" >"$WORK/aapt.log" 2>&1 || {
  echo "aapt 打包资源失败："; cat "$WORK/aapt.log"; exit 1;
}

find src -name '*.java' > "$WORK/sources.txt"
javac -nowarn -source 8 -target 8 -encoding UTF-8 \
  -classpath "$ANDROID_JAR" -d "$WORK/classes" @"$WORK/sources.txt" > "$WORK/javac.log" 2>&1 || true
grep -v 'bootstrap class path' "$WORK/javac.log" | grep -v '^1 warning' || true
if grep -q 'error:' "$WORK/javac.log"; then
  echo "编译失败，停止打包"
  exit 1
fi
if ! find "$WORK/classes" -name '*.class' -print -quit | grep -q .; then
  echo "没有生成 class 文件，停止打包"
  exit 1
fi

# dx 失败必须立刻停
if ! "$DX" --dex --min-sdk-version=23 --output="$WORK/classes.dex" "$WORK/classes" > "$WORK/dx.log" 2>&1; then
  echo "dex 转换失败，停止打包"
  grep -vi 'warning' "$WORK/dx.log" | tail -20 || true
  exit 1
fi
grep -vi 'warning' "$WORK/dx.log" || true

DEX_SIZE=$(wc -c < "$WORK/classes.dex")
if [ "$DEX_SIZE" -lt 20480 ]; then
  echo "classes.dex 异常（${DEX_SIZE} 字节），停止打包"
  exit 1
fi

cp "$WORK/base.apk" "$WORK/unsigned.apk"
(cd "$WORK" && "$AAPT" add unsigned.apk classes.dex >/dev/null)

# 装进包再核一次
python3 - "$WORK/unsigned.apk" "$VERSION_NAME" <<'PY'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
names = set(z.namelist())
need = ["classes.dex", "AndroidManifest.xml", "resources.arsc",
        "assets/sprites/townhall.png", "assets/sprites/zombie_walker_a.png",
        "assets/sprites/tile_grass_0.png", "assets/sprites/hammer.png",
        "assets/sprites/lumber_camp.png", "assets/sprites/brazier.png",
        "assets/sprites/coin.png", "assets/sprites/flag.png"]
missing = [n for n in need if n not in names]
if missing:
    sys.exit("包内容缺少：" + ", ".join(missing))
sprites = [n for n in names if n.startswith("assets/sprites/") and n.endswith(".png")]
if len(sprites) < 55:
    sys.exit("精灵数量异常：%d" % len(sprites))
size = z.getinfo("classes.dex").file_size
if size < 20480:
    sys.exit("包里的 classes.dex 太小：%d 字节" % size)
icons = [n for n in names if n.startswith("res/mipmap") and n.endswith(".png")]
if not icons:
    sys.exit("缺少应用图标")
print("内容检查通过：classes.dex %d 字节，精灵 %d 张，图标 %d 个" % (size, len(sprites), len(icons)))
PY

zipalign -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"

apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$DIST/$OUT_NAME" "$WORK/aligned.apk"

apksigner verify --verbose "$DIST/$OUT_NAME" >/dev/null

BADGE=$("$AAPT" dump badging "$DIST/$OUT_NAME" | head -1)
if ! printf '%s' "$BADGE" | grep -q "versionCode='${VERSION_CODE}'"; then
  echo "版本号不一致：$BADGE"; exit 1
fi
if ! printf '%s' "$BADGE" | grep -q "versionName='${VERSION_NAME}'"; then
  echo "版本名不一致：$BADGE"; exit 1
fi
if ! "$AAPT" dump badging "$DIST/$OUT_NAME" | grep -q "launchable-activity: name='com.zqy.zombieempire.MainActivity'"; then
  echo "启动 Activity 异常"; exit 1
fi

echo "打包完成：$DIST/$OUT_NAME"
ls -lh "$DIST/$OUT_NAME"
