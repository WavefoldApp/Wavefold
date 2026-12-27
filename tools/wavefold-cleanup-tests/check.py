from pathlib import Path
import zipfile,sys
root=Path(__file__).resolve().parents[2]
for path in ('app/build.gradle.kts','shared/build.gradle.kts','tv/build.gradle.kts'):
 s=(root/path).read_text()
 for obsolete in ('innertubex:', 'innertubex-android:', 'NewPipeExtractor:', 'org.mozilla:rhino', 'newPipeExtractorRaw', 'TeamNewPipe:nanojson'):
  assert obsolete not in s,(path,obsolete)
assert 'quickjs-kt-android' in (root/'app/build.gradle.kts').read_text()
assert 'onnxruntime-android-1.28.0-automix.aar' in (root/'app/build.gradle.kts').read_text()
s=(root/'shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/innertube/StreamResolver.kt').read_text()
assert 'throw PermanentlyUnplayableException(RETIRED)' in s and 'mediaHeadersFor(url:String):Map<String,String> = emptyMap()' in s
assert 'okhttp' not in s and 'newCall' not in s
assert not (root/'shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/innertube/InnerTubeXResolver.kt').exists()
assert not (root/'app/src/main/java/com/music/bitchord/data/innertube/potoken/PoTokenWebView.kt').exists()
if len(sys.argv)>1:
 with zipfile.ZipFile(sys.argv[1]) as z:
  dex=b''.join(z.read(n) for n in z.namelist() if n.startswith('classes') and n.endswith('.dex'))
  for marker in (b'Lorg/mozilla/javascript/',b'Lorg/schabi/newpipe/',b'Lcom/metrolist/innertubex/',b'Lcom/grack/nanojson/',b'Lmeow/nyx/quackjs/'):
   assert marker not in dex,marker
  for lib in ('libwavefold_pq.so','libtor.so','libffmpegJNI.so','libonnxruntime.so','libquickjs.so'):
   assert 'lib/arm64-v8a/'+lib in z.namelist(),lib
 print('APK absence and native feature preservation passed')
print('PASS retired extraction code and dependency removal; local feature dependencies retained')
