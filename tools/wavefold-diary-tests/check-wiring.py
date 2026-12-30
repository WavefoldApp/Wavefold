#!/usr/bin/env python3
from pathlib import Path
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[2]
java = root / "app/src/main/java/app/wavefold/player"
activity = (java / "MainActivity.kt").read_text()
nav = (java / "ui/navigation/AppNavigator.kt").read_text()
history = (java / "ui/screens/HistoryScreen.kt").read_text()
replay = (java / "ui/replay/ReplayScreen.kt").read_text()
screen = (java / "ui/screens/MusicDiaryScreen.kt").read_text()
data = (java / "data/stats/MusicDiary.kt").read_text()
stats = (java / "data/stats/ListeningStats.kt").read_text()
assert "data object MusicDiary : AppRoute" in nav
assert "pageRoute == AppRoute.MusicDiary" in activity
assert "MusicDiaryScreen(contentPadding = listPadding)" in activity
assert activity.count("onOpenDiary = { navigator.push(AppRoute.MusicDiary) }") == 1
assert 'item(key = "history:diary")' not in history and 'item("music-diary")' in replay
assert "ListeningStats.diaryMonth(month)" in screen
assert "Color = MaterialTheme" not in screen
for marker in ("Text(value, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface", "color = color.onSurface)", "tint = color.onSurface.copy"):
    assert marker in screen,marker
assert 'R.string.local_home_recent' in history and 'timestamps[song.videoId]' in history and 'ChronoUnit.MINUTES' in history
assert 'historyTimestamps' in activity and 'history:diary' not in history
assert "Lifecycle.State.STARTED" in screen and "networkCachePolicy(CachePolicy.DISABLED)" in screen
assert "MusicDiary.fromBucket(month, bucket)" in stats and "Dispatchers.Default" in stats
assert "track.days" in data and "days.map" not in data and "PeerListening" not in data
assert "year(" not in screen and "summary(" not in screen and "YtMusic" not in screen
def keys(p): return {x.attrib['name'] for x in ET.parse(p).getroot() if x.tag=="string"}
res = root / "app/src/main/res"
assert keys(res / "values/strings_wavefold_diary.xml") == keys(res / "values-pt/strings_wavefold_diary.xml")
assert len(keys(res / "values/strings_wavefold_diary.xml")) == 16
print("Diary menu entrypoints, local-only reader, lifecycle/cache constraints and translation parity passed")
