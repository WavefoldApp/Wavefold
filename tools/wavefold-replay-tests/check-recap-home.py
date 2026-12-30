"""Guard the seasonal Home announcement, its shared artwork and translations."""
from pathlib import Path
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[2]
src=root/"app/src/main/java/app/wavefold/player"
home=(src/"ui/screens/LocalHomeScreen.kt").read_text()
card=(src/"ui/screens/RecapAnnouncementBanner.kt").read_text()
activity=(src/"MainActivity.kt").read_text()
assert home.index('RecapAnnouncementBanner(badge)') < home.index('item(key = "local:statistics")')
assert 'recapRevisit = replayYearBadge.takeIf { RecapBannerPolicy.compactVisible(yearForBadge, recapViewed) }' in activity
assert 'HomeBrandHeader(replayYear' not in home
assert home.index('RecapRevisitCard(badge)') < home.index('item(key = "local:statistics")')
assert '(recapAnnouncement ?: recapRevisit)' in home
assert 'replayYearBadge.takeIf { showRecapAnnouncement }' in activity
assert 'RecapEditionArtwork.forYear(badge.year)' in card
assert card.count('.clickable(')==2 and 'onClick = badge.onOpen' in card
assert card.count('Icon(WavefoldIcons.ChevronRight') == 2
assert 'drawWithCache' in card and 'AsyncImage' not in card
assert 'maxWidth < 280.dp || scale > 1.25f' in card
keys={f'wavefold_recap_home_{x}' for x in ('new','headline','subtitle','open','revisit')}
files=list((root/"app/src/main/res").glob("values*/strings_recap_edition.xml"))
assert len(files)==25
for f in files:
    strings={x.attrib['name']:x.text for x in ET.parse(f).getroot().findall("string")}
    assert all(strings.get(k) for k in keys),f
print("Recap Home: single action, annual palette, banner policy wiring, responsive fallback and 25 locales verified.")

poster=(src/"ui/replay/ReplayAdaptivePoster.kt").read_text()
assert "slide.hue" not in poster
assert "recapEdition = RecapEditionArtwork.forYear(year.year)" in poster
assert "drawRecapEditionPosterBackdrop" in poster
