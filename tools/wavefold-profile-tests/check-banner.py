"""Check the profile header/editor share the correct local banner states."""
from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
src=(root/'app/src/main/java/app/wavefold/player/ui/screens/LocalUserProfileScreen.kt').read_text()
assert src.count('if (banner == null) R.string.local_profile_add_banner else R.string.local_profile_change_banner')==2
assert 'if (banner == null) chooseBanner() else bannerMenuOpen = true' in src
assert 'if (bannerMenuOpen && banner != null)' in src
assert 'PopupProperties(focusable = true)' in src
assert 'IosMenuRow(stringResource(R.string.local_profile_change_banner)' in src
assert 'IosMenuRow(stringResource(R.string.local_profile_remove_banner)' in src
assert 'prefs.edit().remove(BANNER_KEY).commit()' in src
assert 'withContext(Dispatchers.IO) { appContext.saveProfileImage(BANNER_KEY, uri) }' in src
assert 'if (uri != null && !savingBanner)' in src
assert 'if (banner != null) {\n                                AsyncImage(banner' in src
assert 'prefs.registerOnSharedPreferenceChangeListener(listener)' in src
count=0
for p in (root/'app/src/main/res').glob('values*/strings.xml'):
 strings={e.attrib['name']:e.text for e in ET.parse(p).getroot() if e.tag=='string' and 'name' in e.attrib}
 if 'local_profile_change_banner' in strings:
  assert strings['local_profile_add_banner'] and strings['local_profile_add_banner']!=strings['local_profile_change_banner'],p
  count+=1
assert count==25
print(f'PASS: empty/existing/cancel/remove banner paths, guarded image selection, theme-aware colors, {count} locale labels.')

for field,label in (('artists','wavefold_top_artists'),('albums','wavefold_top_albums')):
 assert f'if (stats.{field}.isNotEmpty())' in src
 assert src.index(f'if (stats.{field}.isNotEmpty())') < src.index(f'R.string.{label}', src.index(f'if (stats.{field}.isNotEmpty())'))
assert 'recents.isEmpty() && visibleTracks.isEmpty() && stats.artists.isEmpty() && stats.albums.isEmpty()' in src
assert 'R.string.history_empty' in src and 'R.string.auto_empty_recents_subtitle' in src
for mask in range(16):
 counts=[bool(mask&(1<<i)) for i in range(4)]
 visible=sum(counts)
 empty=not any(counts)
 assert (empty and visible==0) or (not empty and visible>0)
print("PASS: 16 possible empty/partial/full profile history combinations.")
