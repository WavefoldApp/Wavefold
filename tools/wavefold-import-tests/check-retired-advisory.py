"""Verify removal at app entry points; keep artist credit and offline metadata."
This is a static wiring regression, not a physical-device UI test.
"""
from pathlib import Path
from xml.etree.ElementTree import parse
a=Path("app/src/main/java/app/wavefold/player")
u=Path("sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player")
settings=(a/"data/settings/AppSettings.kt").read_text()
screen=(a/"ui/screens/SettingsSheet.kt").read_text()
vm=(a/"ui/MainViewModel.kt").read_text()
media=(a/"data/LocalMediaRepository.kt").read_text()
service=(a/"playback/PlaybackService.kt").read_text()
main=(a/"MainActivity.kt").read_text()
assert "val hideExplicitContent = MutableStateFlow(false).asStateFlow()" in settings
assert "hideExplicitContent.value =" not in settings
assert "setHideExplicitContent" not in settings
assert "R.string.hide_explicit_content" not in screen
assert "R.string.online_track_metadata_subtitle" in screen
assert "KEY_ONLINE_TRACK_METADATA = \"online_explicit_metadata\"" in settings
assert "LocalCatalogueScanPlan.walk(" not in vm
assert "catalogue.enrich(" not in vm
assert "LocalCatalogueAdvisory.enrich(" not in vm
assert "LocalCatalogueAdvisory.applyCached(" not in media
assert "scanDeclaredAdvisories(context,ordered)" in vm
assert "credits.enrich(context,batch)" in vm
assert "LocalTrackCreditRepository.writeKnown(context,batch)" in vm
assert "viewModel.lookupPlayingCredits(song)" in main
assert "isExplicit = null, localReleaseExplicit = null, localReleaseType = kind" in media
assert "notificationAdvisoryTitle(" not in service
assert "setTitle(display)" not in service
for p in list(a.rglob("*.kt"))+list(u.rglob("*.kt")):
 t=p.read_text()
 assert "ExplicitBadge(" not in t, p
 assert "release-explicit" not in t,p
files=list(Path("app/src/main/res").glob("values*/strings_wavefold_explicit.xml"))
assert len(files)==25
for p in files:
 names={node.attrib["name"] for node in parse(p).getroot()}
 assert names=={"online_track_metadata","online_track_metadata_subtitle","auto_write_track_credits","auto_write_track_credits_subtitle"},p
print("PASS: previous filter inert, rating network paths absent, no badge/title decoration, artist work retained, 25 locales")
