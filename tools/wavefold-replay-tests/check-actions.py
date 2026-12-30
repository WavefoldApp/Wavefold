from pathlib import Path
import re
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
s=(root/'app/src/main/java/app/wavefold/player/ui/replay/ReplayScreen.kt').read_text()
assert s.count('item("open")')==1 and s.count('item("share")')==1
assert s.index('item("habits")') < s.index('item("open")') < s.index('item("share")')
between=s[s.index('item("open")'):s.index('item("share")')]
assert between.count('item(')==1 and 'R.string.play_your_replay' in between and 'onOpenStory(ReplayStoryPage.INTRO)' in between
share=s[s.index('item("share")'):s.index('// ── Heading')]
assert 'R.string.share_my_replay' in share and 'onShare' in share
assert 'val start = if (weeklyChart) 4 else 3' in s
assert s.index('item("music-diary")')<s.index('item("weekly")')<s.index('item("cards")')<s.index('key = "songs"')<s.index('key = "artists"')<s.index('key = "albums"')
# The action labels themselves are still the user's localized strings.
res=ET.parse(root/'app/src/main/res/values-pt/strings.xml').getroot()
assert next(e.text for e in res if e.attrib.get('name')=='play_your_replay')=='Tocar seu Replay'
print('Replay actions adjacent and in correct order; existing callbacks and weekly/nonweekly chart landing offsets preserved.')
