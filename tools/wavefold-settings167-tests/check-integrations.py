"""Guard the local player's Integrations entry, services, and localized title."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
app = root / "app/src/main"
res = app / "res"
source = app / "java/app/wavefold/player"
labels = {
    "values": "Integrations", "values-ar": "عمليات التكامل", "values-b+zh+Hant": "整合",
    "values-de": "Integrationen", "values-es": "Integraciones", "values-fa": "یکپارچه‌سازی‌ها",
    "values-fr": "Intégrations", "values-he": "אינטגרציות", "values-hi": "एकीकरण",
    "values-id": "Integrasi", "values-it": "Integrazioni", "values-ja": "連携",
    "values-ko": "연동", "values-nl": "Integraties", "values-pl": "Integracje",
    "values-pt": "Integrações", "values-ru": "Интеграции", "values-sv": "Integrationer",
    "values-th": "การเชื่อมต่อ", "values-tr": "Entegrasyonlar", "values-uk": "Інтеграції",
    "values-vi": "Tích hợp", "values-zh": "集成", "values-zh-rHK": "整合",
    "values-zh-rTW": "整合",
}
for folder, label in labels.items():
    el = ET.parse(res / folder / "strings.xml").find("./string[@name='account_integrations']")
    assert el is not None and el.text == label, (folder, None if el is None else el.text)
settings = (source / "ui/screens/SettingsSheet.kt").read_text()
row = settings.split("val integrationsTitle =", 1)[1].split("// The row that used", 1)[0]
assert "stringResource(R.string.account_integrations)" in row
assert '"Discord · Last.fm · ListenBrainz"' in row
assert 'iconPainter = painterResource(R.drawable.ic_wavefold_integrations)' in row
assert "subtitle = integrationsSubtitle" in row and "onClick = onAccountScrobbling" in row
assert "SfIcons.Person" not in row and "avatarUrl" not in row and "AsyncImage" not in row
assert "SettingsPageTitle(stringResource(R.string.account_integrations))" in (source / "ui/screens/AccountAndScrobblingScreen.kt").read_text()
assert "onAccountScrobbling = { navigator.push(AppRoute.AccountScrobbling) }" in (source / "MainActivity.kt").read_text()
vector = ET.parse(res / "drawable/ic_wavefold_integrations.xml").getroot()
android = "{http://schemas.android.com/apk/res/android}"
assert vector.attrib[android + "viewportWidth"] == "24" and vector.attrib[android + "viewportHeight"] == "24"
paths = vector.findall(".//path")
assert len(paths) == 1, "One unified connector path, not separated link segments"
glyph = paths[0].attrib
assert glyph[android + "strokeLineCap"] == glyph[android + "strokeLineJoin"] == "round"
assert glyph[android + "fillColor"] == "#00000000"
assert 1.5 <= float(glyph[android + "strokeWidth"]) <= 2.2
# Control points and endpoints must fit inside the viewport including stroke.
coordinates = [float(value) for value in re.findall(r"\d+(?:\.\d+)?", glyph[android + "pathData"])]
assert len(coordinates) % 2 == 0
xs, ys = coordinates[::2], coordinates[1::2]
margin = float(glyph[android + "strokeWidth"]) / 2
assert min(xs) >= margin and max(xs) <= 24 - margin
assert min(ys) >= margin and max(ys) <= 24 - margin
assert (min(xs) + max(xs)) / 2 == (min(ys) + max(ys)) / 2 == 12
print(f"PASS: {len(labels)} localized Integrations labels, consistent routing, search services, and rounded connection icon")
