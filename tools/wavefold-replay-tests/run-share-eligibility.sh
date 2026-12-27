#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
jar() { find "$cache/$1/$2/$3" -name '*.jar' -print -quit; }
cp="app/build/tmp/kotlin-classes/prodRelease:sharedUi/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:$(jar org.jetbrains.kotlin kotlin-stdlib 2.5.0):$(jar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.11.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.13.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.13.0):$build/sdk/platforms/android-36/android.jar"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-replay-tests/ReplayShareEligibilityCheck.java
"$jdk/java" -cp "$out:$cp" ReplayShareEligibilityCheck
