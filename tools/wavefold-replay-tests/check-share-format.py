from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
j=root/'app/src/main/java/app/wavefold/player'
share=(j/'ui/replay/ReplayShareSheet.kt').read_text()
year=(j/'ui/replay/year/ReplayYearShareSheet.kt').read_text()
formats=(j/'ui/replay/ReplayImageFormats.kt').read_text()
studio=(j/'ui/replay/ReplayShareStudio.kt').read_text()
for s in [share,year]:
    assert 'ReplayShareStudio(' in s
    assert 'ReplayShareGalleryPolicy.pages' in s
    assert 'renderAdaptive' in s
    assert 'previewOnly' in s
assert 'HorizontalPager(' in studio and 'Dialog(' in studio and 'usePlatformDefaultWidth = false' in studio
assert 'contentPadding = PaddingValues(horizontal = peek)' in studio
assert 'pager.settledPage' in studio and 'ReplayShareGalleryPolicy.canExport' in studio
assert 'renderPage(selected, aspect, false)' in studio and 'renderPage(index, aspect, true)' in studio
assert 'userScrollEnabled = !writing' in studio
assert 'ReplayShareFormatControls(aspect' in studio
assert 'sendIntent(uri, chosenType)' in studio and 'fileType = chosenType' in studio
assert 'aspect.width' in formats and 'aspect.height' in formats and 'fileType.name' in formats
assert 'wavefold_recap_edition_share' in year
for dim in ('1080, 1920','1080, 1350','1080, 1080','1920, 1080'):
    assert dim in formats
adaptive=(j/'ui/replay/ReplayAdaptivePoster.kt').read_text()
assert 'ReplayShareGalleryPolicy.previewScale' in adaptive and 'drawOverviewPoster' in adaptive
assert 'recapEdition = RecapEditionArtwork.forYear(year.year)' in adaptive
assert '"png", "image/png", Bitmap.CompressFormat.PNG' in formats
assert '"jpg", "image/jpeg", Bitmap.CompressFormat.JPEG' in formats
assert '.setType(fileType.mime)' in share
assert 'put(MediaStore.Images.Media.MIME_TYPE, fileType.mime)' in share
assert share.count('bitmap.compress(fileType.compressFormat, fileType.quality, it)') == 2
for language in ('values','values-pt'):
    xml = ET.parse(root/f'app/src/main/res/{language}/strings_replay_export.xml')
    assert len(xml.getroot())==7
player=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player'
for p in ('LandscapePlayer.kt','NowPlayingScreen.kt'):
    assert 'if (liked) WavefoldIcons.HeartFilled else WavefoldIcons.Heart' in (player/p).read_text()
assert 'if (liked) SfIcons.HeartFill else SfIcons.Heart' in (j/'ui/components/SongActionsMenu.kt').read_text()
service=(j/'playback/PlaybackService.kt').read_text()
assert 'CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED' in service
assert 'R.drawable.ic_notification_heart_filled else R.drawable.ic_notification_heart' in service
path='{http://schemas.android.com/apk/res/android}pathData'
fill='{http://schemas.android.com/apk/res/android}fillColor'
outline=ET.parse(root/'app/src/main/res/drawable/ic_notification_heart.xml').find('path')
filled=ET.parse(root/'app/src/main/res/drawable/ic_notification_heart_filled.xml').find('path')
assert outline.attrib[path]==filled.attrib[path]
assert outline.attrib[fill]=='#00000000' and filled.attrib[fill]=='#FFFFFFFF'
print('PASS: both Replay sheet selectors, dimensions, encoder/MIME/extension, choice locking, EN/PT labels and all song-like icons.')
