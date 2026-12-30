from pathlib import Path
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[2]
java = root/'app/src/main/java/app/wavefold/player'
logo = root/'app/src/main/res/drawable/ic_logo.xml'
shared = root/'sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml'
assert logo.read_bytes() == shared.read_bytes()
path = ET.parse(logo).find('.//path').attrib['{http://schemas.android.com/apk/res/android}pathData']
assert path.startswith('M27 42c0-7 5-12')
for p in ['ui/replay/ReplayStories.kt','ui/replay/year/ReplayYearStories.kt','ui/replay/ReplayPoster.kt']:
    s=(java/p).read_text()
    assert 'R.drawable.ic_logo' in s
    assert '"Wavefold"' in s
    assert '"BitChord"' not in s
model=(java/'ui/replay/year/ReplayYearModel.kt').read_text()
assert 'SeasonalCelebration.recapYear(today)' in model
season=(java/'data/profile/SeasonalCelebration.kt').read_text()
assert 'day.month == Month.DECEMBER && day.dayOfMonth >= 8' in season
assert 'today.month == Month.JANUARY' not in model
assert '.atStartOfDay(now.zone)' in model
assert 'while (active)' in model
main=(java/'MainActivity.kt').read_text()
assert 'if (yearForBadge == null) yearStoryOpen = false' in main
assert 'it.startsWith("content://")' in main
assert 'val digitSize' in (java/'ui/replay/year/ReplayYearSlides.kt').read_text()
print('PASS: Android and shared Wavefold mark match; story/poster brand consistent; annual season, midnight refresh and compact title size connected.')
