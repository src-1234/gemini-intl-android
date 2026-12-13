#!/usr/bin/env bash
# Gemini 国际版 —— 纯命令行构建 Android APK（不依赖 Gradle）
# 用法: ./build.sh <apibox_key>
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
APP="$ROOT/app"
OUT="$ROOT/out"
SDK="${SDK:-/root/userdata/workspace/grok-app/sdk}"
KT="${KT:-/root/userdata/workspace/grok-app/dl/kt}"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"

TOKEN="${1:-}"
[ -n "$TOKEN" ] || { echo "必须提供 apibox key: ./build.sh sk-xxxx"; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/obj" "$OUT/classes" "$OUT/dex"

echo "==> [0] 注入内置 Key"
sed "s/__APIBOX_KEY__/$TOKEN/" "$APP/src/com/geminiintl/app/Config.kt" > "$OUT/gen/Config.kt"
echo "    已注入 (长度 ${#TOKEN})"

echo "==> [1] aapt2 compile 资源"
for f in $(find "$APP/res" -type f); do
  "$BT/aapt2" compile -o "$OUT/obj" "$f"
done
FLATS=($(find "$OUT/obj" -name '*.flat'))

echo "==> [2] aapt2 link"
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$APP/AndroidManifest.xml" \
  -o "$OUT/base.apk" \
  --auto-add-overlay \
  --min-sdk-version 24 --target-sdk-version 34 --version-code 1 --version-name 1.0.0 \
  "${FLATS[@]}"

echo "==> [3] kotlinc 编译"
SRCS=$(find "$APP/src" -name '*.kt' ! -name 'Config.kt'; echo "$OUT/gen/Config.kt")
java -Xmx1500m -cp "$KT/kotlin-compiler-embeddable.jar:$KT/kotlin-stdlib.jar:$KT/kotlin-reflect.jar:$KT/kotlin-script-runtime.jar:$KT/kotlin-daemon-embeddable.jar:$KT/trove4j.jar:$KT/annotations.jar" \
  org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -classpath "$PLATFORM:$KT/kotlin-stdlib.jar:$KT/annotations.jar" \
  -jvm-target 1.8 -d "$OUT/classes" $SRCS 2>&1 | grep -v "^warning:" || true
[ -d "$OUT/classes/com" ] || { echo "编译失败"; exit 1; }

echo "==> [4] d8 转 dex"
cd "$OUT/classes"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
  --min-api 24 --lib "$PLATFORM" --output "$OUT/dex" \
  $(find . -name '*.class') "$KT/kotlin-stdlib.jar" "$KT/annotations.jar"

echo "==> [5] 合并 dex 进 APK"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex

echo "==> [6] zipalign"
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "==> [7] 签名"
KS="$ROOT/gemini-intl.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -v -keystore "$KS" -storepass geminiintl123 -keypass geminiintl123 \
    -alias gemini -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=Gemini Intl, OU=Personal, O=src-1234, L=Zhengzhou, S=Henan, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:geminiintl123 --key-pass pass:geminiintl123 \
  --out "$OUT/Gemini-Intl-v1.0.0.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/Gemini-Intl-v1.0.0.apk" | head -3

SIZE=$(du -h "$OUT/Gemini-Intl-v1.0.0.apk" | cut -f1)
echo "==> 完成: $OUT/Gemini-Intl-v1.0.0.apk ($SIZE)"
