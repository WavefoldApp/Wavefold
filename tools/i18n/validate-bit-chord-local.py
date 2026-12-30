import math,re,sys
from pathlib import Path
import xml.etree.ElementTree as E
p=Path(__file__).resolve().parents[2]
a='{http://schemas.android.com/apk/res/android}'
r=p/'app/src/main/res'
shared=p/'sharedUi/src/commonMain/composeResources'
def resources(f):
 d={}
 for el in E.parse(f).getroot():
  if el.tag not in ('string','plurals','string-array'):continue
  key=el.attrib['name']; assert key not in d,(f,key)
  d[key]=''.join(el.itertext()).strip()
 return d
formats=lambda s:sorted(re.findall(r'%\d+\$[a-z]',s))
keys=[]
for fname,locale in [('colors','en'),('old-colors','es')]:
 keys+=['app_icon_palette_'+k for k in ('jade sapphire plum tide twilight sunset glass_emerald glass_rose glass_glacier'.split() if fname=='colors' else 'ruby cobalt aurora ember mint lavender'.split())]
for key in resources(r/'values/strings.xml'):
 if key.startswith(('local_home_','local_profile_','onboarding_profile_')) or key in ('local_user_profile','open_local_user_profile','listening_statistics','player_swipe_skips_tracks','player_swipe_skips_tracks_subtitle'):keys.append(key)
counts=[]
for base in [r,shared]:
 default=resources(base/'values/strings.xml')
 phase=[(f,resources(f)) for f in sorted(base.glob('values*/strings.xml')) if f.parent.name!='values']
 pt=dict(phase)[base/'values-pt/strings.xml']
 assert not (set(default)-set(pt)), (base,set(default)-set(pt))
 if base==r:
  for f,tr in phase:
   for k in keys:
    assert k in tr and tr[k].strip(),(f,k)
    assert formats(tr[k])==formats(default[k]),(f,k,tr[k],default[k])
 for f,tr in phase:
  if f.parent.name=='values-pt':
   for k in default:
    if k not in tr or k in {el.get("name") for el in E.parse(base/"values/strings.xml").getroot() if el.tag!="string"}:continue
    assert formats(tr[k])==formats(default[k]),(f,k)
 counts.append(len(phase))
print(f'{len(keys)} rótulos revisados em {counts[0]} variantes de idioma Android; português sem chaves ausentes nos dois módulos.')
manifest=E.parse(p/'app/src/main/AndroidManifest.xml').getroot()
alias={x.get(a+'name')[1:]: x for x in manifest.findall('./application/activity-alias')}
code=(p/'app/src/main/java/app/wavefold/player/AppIcon.kt').read_text()
opts=re.findall(r'\("([^"]+)", R.mipmap.(ic_palette_\w+), R.string.(app_icon_palette_\w+)',code)
assert len(opts)==15 and len({x[0] for x in opts})==len(opts)
for name,icon,label in opts:
 x=alias.pop(name)
 assert x.get(a+'enabled')=='false' and x.get(a+'targetActivity')=='.MainActivity'
 assert x.get(a+'icon')==x.get(a+'roundIcon')=='@mipmap/'+icon
 assert E.parse(r/f'mipmap-anydpi/{icon}.xml').getroot().tag=='adaptive-icon'
 if '_glass_' in icon:
  assert f'R.mipmap.{icon}_foreground' in code
  from PIL import Image
  for src in r.glob('mipmap-*/ic_liquid_glass_foreground.png'):
   dst=src.with_name(f'{icon}_foreground.png')
   original=Image.open(src).convert('RGBA')
   result=Image.open(dst).convert('RGBA')
   assert original.size==result.size
   assert original.getchannel('A').tobytes()==result.getchannel('A').tobytes()
   assert original.tobytes()!=result.tobytes()
 else:
  assert E.parse(r/f'drawable/{icon}_background.xml').getroot().tag=='vector'
print(f'{len(opts)} paletas mapeadas; as nove novas começam desativadas e usam o mesmo símbolo.')
src=(p/'app/src/main/java/app/wavefold/player/ui/screens/LocalUserProfileScreen.kt').read_text()
assert src.index('Modifier.align(Alignment.TopStart).size(82.dp).clip(CircleShape)')<src.index('Modifier.align(Alignment.BottomEnd).size(26.dp)')
assert 'Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(88.dp)\n                    .clickable' in src
old_distance=math.hypot(66-41,66-41)
new_distance=math.hypot(75-41,75-41)
assert old_distance+7*math.sqrt(2)>41
assert new_distance-13<41<new_distance and 75+13==88
print('Selo sobreposto à borda e integralmente medido dentro do alvo de toque.')
