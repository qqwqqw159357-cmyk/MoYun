#!/bin/sh
# 墨韵 构建脚本（无 Gradle）
#
# 依赖：
#   - JDK 8+（java 命令可用）
#   - ecj（Eclipse 编译器）：Debian/Ubuntu 装 libecj-java，或自行下载
#     * 不要用 JDK21 的 javac，其产出的字节码会让 d8 内部 NPE
#   - Android SDK：platforms/android-34/android.jar、build-tools/*/d8、apksigner.jar
#   - aapt2：必须是能运行在本机的原生版本（SDK 里若为交叉架构则需系统包）
#
# 用法：
#   ./scripts/build.sh
# 可用环境变量覆盖：
#   ANDROID_SDK（默认 $ANDROID_HOME 或 ~/Android/Sdk）
#   KEYSTORE / KS_PASS / KEY_ALIAS / KEY_PASS（不提供则生成新密钥）
set -e

ROOT=$(cd "$(dirname "$0")/.." && pwd)
SRC=$ROOT/src
OUT=$ROOT/build

SDK=${ANDROID_SDK:-${ANDROID_HOME:-$HOME/Android/Sdk}}
# android.jar：兼容 platforms/ 与 platform/ 两种 SDK 布局
ANDROID_JAR=""
for c in "$SDK/platforms/android-34/android.jar" \
         "$SDK/platform/android-34/android.jar"; do
  [ -f "$c" ] && ANDROID_JAR=$c && break
done
if [ -z "$ANDROID_JAR" ]; then
  ANDROID_JAR=$(find "$SDK" -maxdepth 3 -name "android.jar" 2>/dev/null | head -1)
fi
BT=$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | tail -1)
D8=$BT/d8
APKSIGNER_JAR=$(find "$BT" -name "apksigner.jar" 2>/dev/null | head -1)

# ecj：优先环境变量，其次常见路径
if [ -z "$ECJ" ]; then
  for c in /usr/share/java/eclipse-jdt-core-compiler-batch.jar \
           /usr/share/java/ecj.jar; do
    [ -f "$c" ] && ECJ=$c && break
  done
fi
AAPT2=${AAPT2:-aapt2}

for f in "$ANDROID_JAR" "$D8" "$APKSIGNER_JAR" "$ECJ"; do
  [ -e "$f" ] || { echo "缺少依赖: $f"; exit 1; }
done
command -v "$AAPT2" >/dev/null || { echo "缺少 aapt2"; exit 1; }

echo "== 清理 =="
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/apk/assets"

echo "== 编译 (ecj) =="
find "$SRC" -name "*.java" > "$OUT/sources.txt"
java -jar "$ECJ" \
  -source 1.8 -target 1.8 \
  -encoding UTF-8 -nowarn \
  -cp "$ANDROID_JAR" \
  -d "$OUT/classes" \
  @"$OUT/sources.txt"
echo "类数: $(find "$OUT/classes" -name '*.class' | wc -l)"

echo "== 转 dex =="
# 只打包 com/ 下的类：de/robv 是 Xposed API stub，
# LSPosed 禁止模块 APK 携带 Xposed API 类（stub 仅编译期需要）
"$D8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$OUT/dex" \
  $(find "$OUT/classes/com" -name "*.class")

echo "== 链接 =="
cp "$SRC/assets/xposed_init" "$OUT/apk/assets/"
"$AAPT2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$AAPT2" link \
  -o "$OUT/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$SRC/AndroidManifest.xml" \
  "$OUT/res.zip" \
  -A "$OUT/apk/assets" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 2 \
  --version-name 1.1.0

echo "== 注入 dex =="
(cd "$OUT" && zip -q -j unsigned.apk dex/classes.d[ex] 2>/dev/null || zip -q -j unsigned.apk dex/classes.dex)

echo "== 签名 =="
KS=${KEYSTORE:-$ROOT/keystore.jks}
KS_PASS=${KS_PASS:-moyun123}
KEY_ALIAS=${KEY_ALIAS:-moyun}
KEY_PASS=${KEY_PASS:-$KS_PASS}
if [ ! -f "$KS" ]; then
  echo "生成新签名密钥（请妥善保存，后续升级必须用同一个）"
  keytool -genkeypair -v -keystore "$KS" -storepass "$KS_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Moyun, OU=Ink, O=Ink, L=SH, S=SH, C=CN" >/dev/null 2>&1
fi
java -jar "$APKSIGNER_JAR" sign \
  --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --out "$OUT/moyun.apk" "$OUT/unsigned.apk"
java -jar "$APKSIGNER_JAR" verify --print-certs "$OUT/moyun.apk" | head -4

echo "== 完成 =="
ls -la "$OUT/moyun.apk"
