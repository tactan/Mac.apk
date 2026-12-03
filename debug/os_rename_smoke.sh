#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
: "${JAVA_HOME:?JAVA_HOME must name JDK 21}"
cat > "$work/register.cpp" <<'CPP'
#include <jni.h>
namespace macapk { namespace osnative { void RegisterNativeOsMethods(JNIEnv*); } }
extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    macapk::osnative::RegisterNativeOsMethods(env);
    return JNI_VERSION_1_6;
}
CPP
# Compile the production NativeOs implementation, not a mock.
clang++ -std=c++17 -dynamiclib -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/darwin" \
    runtime/src/native_os.cpp "$work/register.cpp" -lcompression -o "$work/libosrename.dylib"
cp="runtime/build/lib/android-framework.jar:runtime/build/lib/macapk-loader.jar"
"$JAVA_HOME/bin/javac" -cp "$cp" -d "$work" debug/os-rename/OsRenameSmoke.java
"$JAVA_HOME/bin/java" --add-opens=java.base/java.io=ALL-UNNAMED -cp "$work:$cp" OsRenameSmoke "$work/libosrename.dylib"
