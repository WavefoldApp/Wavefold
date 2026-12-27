#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
b="$(cd "$root/../.." && pwd)/.android-build"
cache="$b/gradle-home/caches/modules-2/files-2.1"
j="$b/jdk/bin/java"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
# Only cached runtime jars; no network.
cpcompiler="$(find "$cache/org.jetbrains.kotlin" "$cache/org.jetbrains.kotlinx" "$cache/org.jetbrains/annotations" -name '*.jar' -type f | grep -E '/(kotlin-compiler-embeddable|kotlin-daemon-embeddable|kotlin-stdlib|kotlin-script-runtime|kotlin-reflect|kotlinx-coroutines-core-jvm|annotations)/' | paste -sd:)"
cpruntime="$(python - "$cache" <<'PY2'
from pathlib import Path
import sys,re
root=Path(sys.argv[1]); paths=[]
for group in ('io.ktor','org.jetbrains.kotlin','org.jetbrains.kotlinx','org.slf4j','org.jetbrains'):
 for mod in (root/group).iterdir():
  if not re.fullmatch(r'ktor-.+-jvm|kotlin-stdlib|kotlin-reflect|kotlinx-coroutines-core-jvm|kotlinx-serialization-core-jvm|kotlinx-serialization-json-jvm|kotlinx-io-core-jvm|kotlinx-io-bytestring-jvm|slf4j-api|annotations',mod.name):continue
  jars=sorted(mod.glob('*/*/*.jar'),key=lambda p:tuple(map(int,re.findall(r'\d+',p.parent.parent.name))))
  if jars:paths.append(str(jars[-1]))
print(':'.join(paths))
PY2
)"
"$j" -cp "$cpcompiler" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -Xskip-metadata-version-check -no-stdlib -no-reflect -classpath "$cpruntime" -d "$tmp/test.jar" "$here/ConnectPortCheck.kt"
"$j" -cp "$tmp/test.jar:$cpruntime" ConnectPortCheckKt
