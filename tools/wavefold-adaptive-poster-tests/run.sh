#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
jar() { find "$cache/$1/$2/$3" -name '*.jar' -print -quit; }
cp="app/build/tmp/kotlin-classes/prodRelease:sharedUi/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:$(jar org.jetbrains.kotlin kotlin-stdlib 2.5.0):$(jar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.11.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.13.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.13.0):$build/sdk/platforms/android-36/android.jar"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-adaptive-poster-tests/PosterLayoutCheck.java
"$jdk/java" -cp "$out:$cp" PosterLayoutCheck

python - <<'CHECK'
from pathlib import Path
p=Path('app/src/main/java/app/wavefold/player/ui')
s=(p/'replay/ReplayAdaptivePoster.kt').read_text()
assert 'AdaptivePosterLayout.placeRow(y,rowH,artSize,titleHeight,subtitleHeight,rowGap)' in s
assert 'placement.artTop,artSize,row.circular' in s
assert 'drawLayout(canvas,it,x,placement.titleTop)' in s and 'drawLayout(canvas,it,x,placement.subtitleTop)' in s
assert 'circular = title == R.string.wavefold_top_artists' in s
assert 'canvas.clipRect(left,y,panel.right-pad,y+rowH)' in s
assert 'if (name.isNotBlank()) Text(' in (p/'screens/LocalUserProfileScreen.kt').read_text()
assert 'holder.takeIf { it.isNotBlank() }' in (p/'replay/ReplayPoster.kt').read_text()
assert 'if (holder.isNotBlank()) Embossed(' in Path('sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/replay/ReplayCard.kt').read_text()
for base in [Path('app/src/main/res'),Path('sharedUi/src/commonMain/composeResources')]:
    assert not any('name="default_replay_holder"' in p.read_text() for p in base.glob('values*/strings.xml'))
print("Replay/Recap art, measured text and optional profile label verified")
CHECK
