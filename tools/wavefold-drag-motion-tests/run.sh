#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
b="$(cd "$root/../.." && pwd)/.android-build"
cache="$b/gradle-home/caches/modules-2/files-2.1"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
aar="$(find "$cache/androidx.compose.animation/animation-core-android/1.10.5" -name '*.aar' -print -quit)"
unzip -p "$aar" classes.jar > "$out/animation-core.jar"
stdlib="$(find "$cache/org.jetbrains.kotlin/kotlin-stdlib/2.5.0" -name '*.jar' -print -quit)"
cp="$out/animation-core.jar:$stdlib"
"$b/jdk/bin/javac" -cp "$cp" -d "$out" "$here/SpringMotionCheck.java"
"$b/jdk/bin/java" -cp "$out:$cp" SpringMotionCheck
