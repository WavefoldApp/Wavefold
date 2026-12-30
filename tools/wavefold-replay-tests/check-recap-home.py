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

# The empty state belongs to the edition the banner opened, even though its
# copy describes next year's eligibility. Avoid showing next year's palette
# (and a conflicting red legacy thumbnail).
host=(src/"ui/replay/year/ReplayYearHost.kt").read_text()
pages=(src/"ui/replay/year/ReplayRecapPlaylistPage.kt").read_text()
stamp=(src/"ui/replay/year/RecapEditionYearStamp.kt").read_text()
empty=pages.split("internal fun ReplayEmptyPage",1)[1]
assert "editionYear = replay.offeredYear" in host and "nextYear = replay.offeredYear + 1" in host
assert "RecapEditionArtwork.forYear(editionYear)" in empty
assert "RecapEditionBackdrop(editionYear" in empty
assert "RecapEditionIdentityCard(editionYear" in empty
assert "wavefold_recap_cover_centered" not in empty
assert "wavefold_recap_first_next_year else R.string.wavefold_recap_next_year, nextYear" in empty
assert card.count("RecapEditionYearStamp(")==2 and "RecapEditionYearStamp(year," in stamp
assert "RecapEditionArtwork.forYear(year)" in stamp and "fontScale" in stamp
assert "else RecapEditionIdentityCard(year, coverModifier)" in pages
print("PASS: both Home banners, empty Recap and cover fallback use the same annual year mark and matching palette; next-year wording preserved.")

# Compose layout scope markers hide BoxWithConstraints dimensions inside Column.
identity=stamp.split("internal fun RecapEditionIdentityCard",1)[1]
outer,nested=identity.split("        Column(",1)
assert "val artworkSide = minOf(maxWidth.value, maxHeight.value)" in outer
assert "val labelSize = (artworkSide * .065f / fontScale).sp" in outer
assert "fontSize = labelSize" in nested
assert "maxWidth" not in nested and "maxHeight" not in nested
print("PASS: Recap year artwork sizes are captured before entering the nested Column scope.")
