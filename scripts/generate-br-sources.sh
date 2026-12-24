#!/usr/bin/env bash
# Regenerate the checked-in BR* reflection sources under
# engine/src/generated/java from the hand-written black.* stubs in
# engine/src/main/java/black.
#
# Why checked in: CI annotation-processor discovery proved unreliable
# (generated black.* classes intermittently missing, cannot-find-symbol
# across the engine), so the generated sources are committed and the
# engine build no longer runs the processor. Re-run this script and
# commit the result whenever a black.* stub or the reflection
# annotations/processor change.
#
# Requirements: JDK 17+ (javac), an android.jar (compileSdk 35), and
# javapoet 1.13.0. Override locations via JAVA_HOME, ANDROID_JAR and
# JAVAPOET_JAR.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
ANDROID_JAR="${ANDROID_JAR:-$HOME/workspace/tools/android-sdk/platforms/android-35/android.jar}"
JAVAPOET_JAR="${JAVAPOET_JAR:-$(find "$HOME/workspace/tools/gradle-home/caches/modules-2" -name 'javapoet-1.13.0.jar' 2>/dev/null | head -1)}"

[ -f "$ANDROID_JAR" ] || { echo "android.jar not found: $ANDROID_JAR (set ANDROID_JAR)"; exit 1; }
[ -n "$JAVAPOET_JAR" ] && [ -f "$JAVAPOET_JAR" ] || { echo "javapoet jar not found (set JAVAPOET_JAR)"; exit 1; }

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# 1. Compile the reflection annotations/runtime and the processor.
find reflection/src/main/java compiler/src/main/java -name '*.java' > "$WORK/processor-sources.txt"
"$JAVAC" -cp "$JAVAPOET_JAR" -d "$WORK/processor-classes" @"$WORK/processor-sources.txt"

# 2. Run the processor over the black.* stubs (the only annotated
#    sources) plus the hand-written android.* hidden-API stubs they
#    reference, and the two AIDL interfaces they import
#    (IServiceConnection, IIntentReceiver) generated with the SDK aidl
#    tool. -proc:only: emit generated sources, skip bytecode.
mkdir -p "$WORK/generated" "$WORK/aidl-java"
AIDL="${AIDL:-$(ls "$HOME"/workspace/tools/android-sdk/build-tools/*/aidl 2>/dev/null | sort | tail -1)}"
[ -n "$AIDL" ] && [ -x "$AIDL" ] || { echo "aidl tool not found (set AIDL)"; exit 1; }
FRAMEWORK_AIDL="$(dirname "$ANDROID_JAR")/framework.aidl"
"$AIDL" -p"$FRAMEWORK_AIDL" -Iengine/src/main/aidl -o"$WORK/aidl-java" engine/src/main/aidl/android/app/IServiceConnection.aidl
"$AIDL" -p"$FRAMEWORK_AIDL" -Iengine/src/main/aidl -o"$WORK/aidl-java" engine/src/main/aidl/android/content/IIntentReceiver.aidl
find engine/src/main/java/black engine/src/main/java/android "$WORK/aidl-java" -name '*.java' > "$WORK/stub-sources.txt"
"$JAVAC" -proc:only \
    -processor com.aiyakuaile.clonespace.reflection.CloneReflectionProcessor \
    -processorpath "$WORK/processor-classes:$JAVAPOET_JAR" \
    -cp "$WORK/processor-classes:$ANDROID_JAR" \
    -s "$WORK/generated" \
    @"$WORK/stub-sources.txt"

COUNT="$(find "$WORK/generated" -name '*.java' | wc -l)"
[ "$COUNT" -gt 0 ] || { echo "processor generated no sources"; exit 1; }
for key in black/android/app/BRActivityThread.java; do
    [ -f "$WORK/generated/$key" ] || { echo "missing expected generated file: $key"; exit 1; }
done

# 3. Replace the checked-in tree atomically-ish.
rm -rf engine/src/generated/java
mkdir -p engine/src/generated
cp -r "$WORK/generated" engine/src/generated/java

echo "Generated $COUNT BR sources into engine/src/generated/java"
