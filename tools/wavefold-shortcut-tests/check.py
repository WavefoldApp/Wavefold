from pathlib import Path
import xml.etree.ElementTree as E
r=Path(__file__).resolve().parents[2]
ns='{http://schemas.android.com/apk/res/android}'
m=E.parse(r/'app/src/main/AndroidManifest.xml').getroot()
all_aliases=m.find('application').findall('activity-alias')
aliases=[a for a in all_aliases if 'Launcher' in a.get(ns+'name','')]
legacy=next(a for a in all_aliases if a.get(ns+'name')=='${legacyWavefoldComponentPrefix}.MainActivity')
assert legacy.get(ns+'targetActivity')=='.MainActivity' and not legacy.findall('intent-filter')
assert len(aliases) > 0
assert len({a.get(ns+"name") for a in aliases}) == len(aliases)
assert sum(a.get(ns+"enabled") == "true" for a in aliases) == 1
for a in aliases:
 assert any(e.get(ns+'name')=='android.app.shortcuts' and e.get(ns+'resource')=='@xml/wavefold_shortcuts' for e in a.findall('meta-data'))
for flavor,pkg in [('main','app.wavefold.player'),('dev','app.wavefold.player.dev')]:
 shortcuts=E.parse(r/f'app/src/{flavor}/res/xml/wavefold_shortcuts.xml').getroot()
 assert len(shortcuts)==4
 for e in shortcuts:
  i=e.find('intent')
  assert i.get(ns+'targetPackage')==pkg and i.get(ns+'targetClass')=='app.wavefold.player.MainActivity'
  assert (r/'app/src/main/res/drawable'/ (e.get(ns+'icon').split('/')[-1]+'.xml')).exists()
src=(r/'app/src/main/java/app/wavefold/player/MainActivity.kt').read_text()
route=(r/'app/src/main/java/app/wavefold/player/WavefoldLauncherShortcut.kt').read_text()
for a in ['SEARCH','LIBRARY','LIKED','HISTORY']:
 assert f'app.wavefold.player.shortcut.{a}' in route
 assert f'WavefoldLauncherShortcut.Target.{a}' in src
assert 'if (!onboardingComplete || onboardingVisible) return@LaunchedEffect' in src
assert 'if (WavefoldLauncherShortcut.consume(intent)) return' in src
print('PASS: all icon aliases, stable and dev targets, four explicit navigation-only actions and onboarding guard.')
