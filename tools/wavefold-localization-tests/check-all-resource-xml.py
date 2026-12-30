"""Catch malformed XML in every Android and shared Compose resource before Gradle."""
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
layouts = (
    "app/src/main/res",
    "sharedUi/src/commonMain/composeResources",
    "wearos/src/main/res",
)
count = 0
for layout in layouts:
    for resource in sorted((ROOT / layout).rglob("*.xml")):
        try:
            ET.parse(resource)
        except ET.ParseError as exc:
            raise AssertionError(f"{resource.relative_to(ROOT)}: {exc}") from exc
        count += 1
assert count > 1000, f"Unexpected incomplete resource inventory: {count}"
print(f"PASS: {count} Android, Wear and Compose XML resources are well-formed.")
