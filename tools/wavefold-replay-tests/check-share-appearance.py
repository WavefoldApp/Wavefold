from pathlib import Path
p=Path("app/src/main/java/app/wavefold/player/ui/replay")
formats=(p/"ReplayImageFormats.kt").read_text()
assert "if (chosen) colors.primary else colors.surface" in formats
assert "if (chosen) colors.onPrimary else colors.onSurface" in formats
assert ".clickable(enabled = enabled, role = Role.RadioButton)" in formats
assert "DropdownMenu(" in formats
assert "primaryContainer" not in formats
assert "if (ready && year.canShare(slide))" in (p/"year/ReplayYearStories.kt").read_text()
assert "if (!summary.canShareReplayPage(page)) Spacer" in (p/"ReplayStories.kt").read_text()
assert "sharing?.takeIf(year::canShare)" in (p/"year/ReplayYearHost.kt").read_text()
assert "if (!year.canShare(slide))" in (p/"year/ReplayYearShareSheet.kt").read_text()
assert "if (!summary.canShareReplayPage(page))" in (p/"ReplayShareSheet.kt").read_text()
print("Theme-aligned selections and share guards checked")
