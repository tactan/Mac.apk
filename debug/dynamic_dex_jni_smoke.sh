#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
jdk="${JAVA_HOME:?JAVA_HOME must point to JDK 21}"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[ -n "$sdk" ] || { echo "Android SDK not found" >&2; exit 1; }
D8="$sdk/build-tools/36.0.0/d8"
[ -x "$D8" ] || { echo "D8 not found: $D8" >&2; exit 1; }
mkdir -p "$work/plugin" "$work/dex" "$work/test" "$work/data"
"$jdk/bin/javac" --release 8 -d "$work/plugin" debug/dynamic-dex-jni/Plugin.java
"$D8" --min-api 24 --lib "$sdk/platforms/android-36/android.jar" --output "$work/dex" "$work/plugin/probe/Plugin.class"
python3 - "$work" <<'EOF'
import pathlib, sys, zipfile
p = pathlib.Path(sys.argv[1])
for text in ('first', 'second'):
    with zipfile.ZipFile(p / (text + '.jar'), 'w') as z:
        z.write(p / 'dex/classes.dex', 'classes.dex')
        z.writestr('assets/probe.txt', text)
EOF
clang -dynamiclib -I"$jdk/include" -I"$jdk/include/darwin" -o "$work/libprobe.dylib" debug/dynamic-dex-jni/probe.c
cp="$root/runtime/build/lib/android-framework.jar:$root/runtime/build/lib/macapk-loader.jar"
"$jdk/bin/javac" -cp "$cp" -d "$work/test" debug/dynamic-dex-jni/DynamicDexJniSmoke.java
MACAPK_BUILD_JAVA_ID=0123456789abcdef "$jdk/bin/java" \
  --add-opens=java.base/java.lang=ALL-UNNAMED \
  --add-opens=java.base/jdk.internal.loader=ALL-UNNAMED \
  --enable-native-access=ALL-UNNAMED \
  -cp "$work/test:$cp" com.macapk.loader.DynamicDexJniSmoke \
  "$work/data" "$work/first.jar" "$work/second.jar" "$work/libprobe.dylib"
