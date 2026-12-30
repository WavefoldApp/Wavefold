#!/usr/bin/env python3
"""Verify the actual local-settings entry point, offline-only path and resource parity."""
from pathlib import Path
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
java = root / "app/src/main/java/app/wavefold/player"
sheet = (java / "ui/screens/SettingsSheet.kt").read_text()
nav = (java / "ui/navigation/AppNavigator.kt").read_text()
activity = (java / "MainActivity.kt").read_text()
ui = (java / "ui/screens/LibraryAuditScreen.kt").read_text()
audit = (java / "data/LocalLibraryAudit.kt").read_text()
assert "settings_block_library_management" in sheet and "R.string.wavefold_audit_title" in sheet
assert "onClick = onOpenLibraryAudit" in sheet
assert "data object LibraryAudit : AppRoute" in nav
assert "onOpenLibraryAudit = { navigator.push(AppRoute.LibraryAudit) }" in activity
assert "pageRoute == AppRoute.LibraryAudit" in activity and "LibraryAuditScreen(contentPadding = listPadding)" in activity
assert "getIndexedLocalMusicOrNull(context)" in ui and "LocalLibraryAudit.scan(songs, offsets)" in ui
assert "Dispatchers.Default" in ui and "Lifecycle.State.STARTED" in ui and "CancellationException" in ui
assert "PAGE_SIZE = 30" in audit and "ensureActive()" in audit
for banned in ("LocalTrackCreditRepository", "LocalArtistTagWriter", "LocalCatalogueAdvisory", "YtMusicRepository", "ContentResolver"):
    assert banned not in ui and banned not in audit, banned
res = root / "app/src/main/res"
def keys(path):
    return {el.attrib["name"] for el in ET.parse(path).getroot() if el.tag == "string"}
en = keys(res / "values/strings_wavefold_audit.xml")
pt = keys(res / "values-pt/strings_wavefold_audit.xml")
assert en == pt and len(en) == 26
print("Local settings / navigation / foreground cancellation / offline-only wiring and translation parity passed")

reader = (java / "data/LocalAuditFileReader.kt").read_text()
comparator = (java / "data/LocalFileComparison.kt").read_text()
assert "LocalAuditFileReader.compare(context.applicationContext, finding.rows)" in ui
assert "LaunchedEffect(requested, expanded, active, finding.rows)" in ui
assert "openInputStream" in reader and "limitedParallelism(1)" in reader
assert "openOutputStream" not in reader and "delete(" not in reader
assert 'MessageDigest.getInstance("SHA-256")' in comparator and "MAX_ROWS = 6" in comparator
assert "ensureActive()" in comparator
compare_files = list(res.glob("values*/strings_wavefold_audit_compare.xml"))
assert len(compare_files) == 25
compare = keys(res / "values/strings_wavefold_audit_compare.xml")
assert len(compare) == 7 and all(keys(f) == compare for f in compare_files)
print("Explicit local file comparison, serialized IO and 25-locale parity passed")
