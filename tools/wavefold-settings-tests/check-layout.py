"""Verify the permanent settings catalog covers every original row once."""
import collections
import pathlib
import re
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parents[2]
source = (root / "app/src/main/java/com/music/bitchord/ui/screens/SettingsSheet.kt").read_text()
routed = re.findall(r"settingId\s*=\s*R\.string\.(\w+)", source)
block = source[source.index("private val groupedSettingsBlocks"):source.index("private val groupedSettingsById")]
cards = re.findall(r"SettingsBlock\(SettingsCategory.(\w+), R.string.(\w+), listOf\((.*?)\n    \)", block, re.S)
ids = [i for _, _, body in cards for i in re.findall(r"R.string.(\w+)", body)]
assert len(ids) == len(set(ids)), "duplicate settings registrations"
assert collections.Counter(routed) == collections.Counter(ids), (collections.Counter(routed)-collections.Counter(ids),collections.Counter(ids)-collections.Counter(routed))
assert 'groupedSettingsById.getValue(id)' not in source
assert 'val block = groupedSettingsById[id]' in source and 'if (block == null)' in source
assert 'ungrouped.getOrPut(fallback)' in source
assert any(cat == "APPEARANCE" and "R.string.anniversary_celebrations" in body and "R.string.anniversary_theme" not in body for cat,_,body in cards)
root_categories = source[source.index("internal val groupedSettingsCategories"):source.index("@Composable\nprivate fun SettingsCategoryList")]
categories = re.findall(r"SettingsCategory.(\w+)", root_categories)
assert len(categories) == len(set(categories)) == 16
assert set(categories) == {cat for cat, _, _ in cards}
assert len(cards) == 29
for folder in ("values", "values-pt"):
    strings = ET.parse(root / f"app/src/main/res/{folder}/strings_settings_preview.xml")
    names = {el.attrib["name"] for el in strings.getroot()}
    names |= {el.attrib["name"] for el in ET.parse(root / f"app/src/main/res/{folder}/strings_wavefold_about.xml").getroot()}
    names |= {el.attrib["name"] for el in ET.parse(root / f"app/src/main/res/{folder}/strings.xml").getroot() if "name" in el.attrib}
    assert all(title in names for _, title, _ in cards)
    assert all(f"settings_page_{i}" in names for i in ("player", "lyrics", "sources", "stats"))
for a,b in (("bit_perfect_output","dac_volume"), ("animated_cover_art","animated_cover_cellular"), ("liquid_glass","glass_performance"), ("source","wavefold_enable_addons"), ("wavefold_enable_addons","direct_source_stream"), ("download_quality","download_wifi_only"), ("full_screen_cover_art","portrait_cover_art")):
    assert ids.index(b) == ids.index(a) + 1
for category,row in (("AUDIO_QUALITY","equalizer"),("PLAYER","hide_player_handle"),("LYRICS","lyrics_sources"),("SOURCES","source"),("STATS","replay"),("PERFORMANCE","reduce_animation"),("LOCAL_MUSIC","show_cache_folder"),("APPEARANCE","theme")):
    assert any(cat == category and f"R.string.{row}" in body for cat,_,body in cards)
assert "it.ordinal < SettingsCategory.AUDIO_QUALITY.ordinal" not in source
assert "layout?.Render(bitPerfectReady)" in source
print(f"PASS: {len(routed)} routed settings; {len(cards)} cards, {len(categories)} categories; no missing registration; fallback protects grouped navigation.")
main=(root/"app/src/main/java/com/music/bitchord/MainActivity.kt").read_text()
appsettings=(root/"app/src/main/java/com/music/bitchord/data/settings/AppSettings.kt").read_text()
lib=(root/"sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/LibraryScreen.kt").read_text()
cover=(root/"sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/screens/HomeScreen.kt").read_text()
assert 'setLibraryCollectionViewType(if (grid) LibraryViewType.LIST else LibraryViewType.GRID)' in main
assert main.count('listLayout = libraryCollectionView == LibraryViewType.LIST')==2
assert 'readLibraryViewType(KEY_LIBRARY_COLLECTION_VIEW_TYPE, LibraryViewType.GRID)' in appsettings
assert 'GridCells.Fixed(if (listLayout) 1 else grid.columns)' in lib
assert 'Box(Modifier.size(56.dp)) { ShelfCardArtwork(item, isCurrent, isPlaying) }' in cover
assert 'onCredits = { navigator.push(AppRoute.Credits) }' in main
assert 'WavefoldCreditsScreen(contentPadding = listPadding)' in main
about=source[source.index('if (shows(SettingsCategory.ABOUT))'):source.index('layout?.Render(bitPerfectReady)')]
assert all(x not in about for x in ['wavefold_original_developer','wavefold_original_discord','wavefold_original_website'])
assert 'R.string.wavefold_credits' in about
assert 'val lowCostScrollChrome = glassChrome.staticChrome' in main
print('PASS: saved library view, reused cover renderer, full-glass routing, and dedicated credits page.')


theme=(root/"app/src/main/java/com/music/bitchord/ui/theme/Theme.kt").read_text()
assert 'else -> BitChordTypography' in theme and 'artwork_app_theme' not in source and 'anniversary_theme' not in source
assert 'val layout = if (section != null || searching) GroupedSettingsLayout(context, search, section) else null' in source
assert 'if (layout != null || section == SettingsCategory.AUDIO_QUALITY || searching)' in source
assert 'groupedSettingsCategories.forEach' in source
assert 'if (!grouped)' not in source
assert 'SettingsCategory.MISCELLANEOUS' not in source
for content in (source, appsettings, theme, cover):
    for retired in ('groupedSettingsPreview','wavefoldDesignPreview','LocalWavefoldDesign','WavefoldCollectionSignature','WavefoldTypography','grouped_settings_preview','wavefold_design_preview','WAVEFOLD_SETTINGS_PREVIEW'):
        assert retired not in content, retired
assert all(x not in ids for x in ('wavefold_design_preview','settings_grouped_preview'))
assert not (root/'app/src/main/assets/fonts/manrope-OFL.txt').is_file()
print("PASS: original typography, event and global cover themes removed, experimental options absent, grouped layout independent of old stored values.")
