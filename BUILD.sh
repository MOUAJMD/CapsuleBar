#!/usr/bin/env bash
# CapsuleBar v9.0 (v117 · Modern Xposed API 101+) 跨平台一键构建脚本
# 兼容 Termux / Linux / macOS：自动探测 Android SDK，支持 d8 与 r8.jar
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f local.properties ]; then
    SDK="$(sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*=[[:space:]]*//p' local.properties | tail -n 1)"
fi
for d in "$SDK" "$HOME/Android/Sdk" "$HOME/android-sdk" "$HOME/Library/Android/sdk" \
    "$HOME/.android/sdk" /usr/lib/android-sdk /opt/android-sdk \
    "${PREFIX:-/nonexistent}/opt/android-sdk" \
    /data/data/com.termux/files/usr/opt/android-sdk; do
    if [ -n "$d" ] && [ -d "$d" ]; then SDK="$d"; break; fi
done
[ -n "${SDK:-}" ] && [ -d "$SDK" ] || { echo "错误: 未找到 Android SDK" >&2; exit 1; }

PLATFORM="${PLATFORM_JAR:-$(find "$SDK/platforms" -mindepth 2 -maxdepth 2 -type f -name android.jar 2>/dev/null | sort -V | tail -n 1)}"
BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -n 1 || true)"
AAPT2="${AAPT2:-$(command -v aapt2 || true)}"; [ -x "${AAPT2:-}" ] || AAPT2="${BT:+$BT/aapt2}"
D8="${D8:-$(command -v d8 || true)}"; [ -x "${D8:-}" ] || D8="${BT:+$BT/d8}"
D8_JAR="${D8_JAR:-$SDK/cmdline-tools/latest/lib/r8.jar}"
ZIPALIGN="${ZIPALIGN:-$(command -v zipalign || true)}"; [ -x "${ZIPALIGN:-}" ] || ZIPALIGN="${BT:+$BT/zipalign}"
APKSIGNER="${APKSIGNER:-$(command -v apksigner || true)}"; [ -x "${APKSIGNER:-}" ] || APKSIGNER="${BT:+$BT/apksigner}"
JAVA="${JAVA:-$(command -v java || true)}"
JAVAC="${JAVAC:-$(command -v javac || true)}"

for t in "$PLATFORM" "$AAPT2" "$ZIPALIGN" "$APKSIGNER" "$JAVA" "$JAVAC"; do
    [ -n "$t" ] && { [ -x "$t" ] || [ -f "$t" ]; } || { echo "错误: 缺少构建工具 (${t:-未找到})" >&2; exit 1; }
done
if [ -z "${D8:-}" ] || [ ! -x "$D8" ]; then
    [ -f "$D8_JAR" ] || { echo "错误: 缺少 d8 或 r8.jar" >&2; exit 1; }
fi
for c in zip unzip; do command -v "$c" >/dev/null 2>&1 || { echo "错误: 缺少 $c" >&2; exit 1; }; done

MANIFEST=src/main/AndroidManifest.xml
VER="${VER:-$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$MANIFEST" | head -n 1)}"
MIN="$(sed -n 's/.*android:minSdkVersion="\([0-9][0-9]*\)".*/\1/p' "$MANIFEST" | head -n 1)"
TGT="$(sed -n 's/.*android:targetSdkVersion="\([0-9][0-9]*\)".*/\1/p' "$MANIFEST" | head -n 1)"
MIN="${MIN:-31}"; TGT="${TGT:-35}"
B=build
OUT_NAME="CapsuleBar-v${VER:-dev}.apk"
OUT="$B/$OUT_NAME"
KEYSTORE="${KEYSTORE:-signing/debug_statusbar.keystore}"
KS_ALIAS="${KS_ALIAS:-androiddebugkey}"
KS_PASS="${KS_PASS:-android}"; KEY_PASS="${KEY_PASS:-$KS_PASS}"

echo "SDK: $SDK"
echo "Platform: $PLATFORM (minSdk=$MIN targetSdk=$TGT version=v${VER:-dev})"
rm -rf "$B"; mkdir -p "$B/res" "$B/gen" "$B/classes" "$B/stub" "$B/dex" "$B/apk"

echo "▶ [1/6] aapt2 编译资源并链接清单"
"$AAPT2" compile --dir src/main/res -o "$B/res.zip"
LINK=(-o "$B/base.apk" -I "$PLATFORM" --manifest "$MANIFEST" --java "$B/gen" \
    --min-sdk-version "$MIN" --target-sdk-version "$TGT")
if [ -d src/main/assets ]; then LINK+=(-A src/main/assets); fi
"$AAPT2" link "${LINK[@]}" "$B/res.zip"

echo "▶ [2/6] 编译 Java（libxposed API 101 存根 → 主源码）"
find src/stub -type f -name '*.java' 2>/dev/null | sort > "$B/_stub_srcs.txt" || true
if [ -s "$B/_stub_srcs.txt" ]; then
    "$JAVAC" -source 17 -target 17 -encoding UTF-8 -nowarn -Xlint:none -cp "$PLATFORM" -d "$B/stub" @"$B/_stub_srcs.txt"
fi
find src/main/java "$B/gen" -type f -name '*.java' | sort > "$B/_main_srcs.txt"
[ -s "$B/_main_srcs.txt" ] || { echo "错误: 未找到 Java 源码" >&2; exit 1; }
"$JAVAC" -source 17 -target 17 -encoding UTF-8 -nowarn -Xlint:none -cp "$PLATFORM:$B/stub" -d "$B/classes" @"$B/_main_srcs.txt"
if [ ! -f "$B/classes/com/circular/evox/SettingsActivity.class" ]; then
    echo "错误: 未生成 SettingsActivity.class" >&2
    exit 1
fi

echo "▶ [3/6] D8 → classes.dex"
if [ -n "${D8:-}" ] && [ -x "$D8" ]; then
    "$D8" --min-api "$MIN" --lib "$PLATFORM" --output "$B/dex" \
        $(find "$B/classes" -type f -name '*.class' | sort)
else
    "$JAVA" -cp "$D8_JAR" com.android.tools.r8.D8 \
        --min-api "$MIN" --lib "$PLATFORM" --output "$B/dex" \
        $(find "$B/classes" -type f -name '*.class' | sort) 2>/dev/null
fi
[ -f "$B/dex/classes.dex" ] || { echo "错误: D8 未生成 classes.dex" >&2; exit 1; }

echo "▶ [4/6] 组包（resources.arsc 零压缩 + META-INF/xposed/）"
(cd "$B/apk" && unzip -q ../base.apk && cp ../dex/classes.dex .)
if [ -d src/main/META-INF ]; then cp -R src/main/META-INF "$B/apk/"; fi
rm -f "$B/unsigned.apk"
(
    cd "$B/apk"
    zip -q -X ../unsigned.apk AndroidManifest.xml
    zip -q -0 -X ../unsigned.apk resources.arsc
    zip -q -X ../unsigned.apk classes.dex
    if [ -d META-INF ]; then zip -q -r -X ../unsigned.apk META-INF; fi
    if [ -d res ]; then zip -q -r -X ../unsigned.apk res; fi
    if [ -d assets ]; then zip -q -r -X ../unsigned.apk assets; fi
)

echo "▶ [5/6] zipalign + 签名"
"$ZIPALIGN" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
"$ZIPALIGN" -c -p 4 "$B/aligned.apk"
if [ -n "${KEYSTORE:-}" ] && [ -f "$KEYSTORE" ]; then
    "$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" \
        --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
        --out "$OUT" "$B/aligned.apk"
    echo "▶ [6/6] 验签"
    "$APKSIGNER" verify "$OUT"
else
    cp "$B/aligned.apk" "$OUT"
    echo "未签名（通过 KEYSTORE=/path/to/key.keystore 指定签名密钥）"
fi
echo "构建成功: $OUT"
if [ -d /storage/emulated/0/Download ]; then
    cp "$OUT" "/storage/emulated/0/Download/$OUT_NAME"
    echo "已同步复制到: /storage/emulated/0/Download/$OUT_NAME"
fi
