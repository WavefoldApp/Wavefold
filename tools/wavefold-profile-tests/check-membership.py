"""Regression guard for local membership row and optional Library replay slot."""
from pathlib import Path
import xml.etree.ElementTree as ET
ROOT = Path(__file__).resolve().parents[2]
src = ROOT / "app/src/main"
profile = (src / "java/app/wavefold/player/ui/screens/LocalUserProfileScreen.kt").read_text()
member = profile[profile.index("private fun Context.localMembershipMonth"):profile.index("private fun Context.profileImage")]
store = (src / "java/app/wavefold/player/data/profile/MembershipAnniversaryStore.kt").read_text()
origin = (src / "java/app/wavefold/player/data/profile/MembershipAnniversary.kt").read_text()
assert "MembershipAnniversaryStore.origin(this)?.month" in member
assert "ListeningStats.months()" in store and "allMonths()" not in store
assert "firstInstallTime" in store and "YearMonth.from(today)" in origin
assert "minOrNull()" in origin and "putString(MONTH, origin.month.toString())" in store
assert "savedDate" in origin and "validSavedMonth" in origin
assert "withContext(Dispatchers.IO) { appContext.localMembershipMonth() }" in profile
row = profile[profile.index("memberSince?.let { month"):profile.index("if (!editing) {")]
assert "Icons.Rounded.DateRange" in row and "R.string.member_since_value" in row
assert "colors.onSurfaceVariant" in row
assert 'getBestDateTimePattern(locale, "yMMMM")' in row
assert "formatMembershipMonth(month, locale, pattern)" in row
assert '"%02d/%02d"' not in row
backup = (src / "java/app/wavefold/player/data/backup/FullLocalBackup.kt").read_text()
assert '"member_since_month"' in backup and "YearMonth.parse(it)" in backup
library = (ROOT / "sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryScreen.kt").read_text()
assert "replay: (@Composable () -> Unit)? = null" in library
assert 'if (replay != null) item(key = "replay")' in library
locales = [x for x in (src/'res').glob('values*') if x.is_dir() and x.name not in {'values-night','values-v31'}]
for locale in locales:
    labels = [label.text for f in locale.glob('strings*.xml')
              for label in ET.parse(f).getroot().findall('string')
              if label.get('name') == 'member_since_value']
    assert len(labels) == 1 and '%1$s' in labels[0], (locale, labels)
print(f"PASS: local preserved membership, calendar/date row, optional Library Replay slot, {len(locales)} translated date labels.")
