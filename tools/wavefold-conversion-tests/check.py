"""Check the actual native converter payloads, local-only routing and localized controls."""
from pathlib import Path
import struct
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[2]
src = root / "app/src/main/java/com/music/bitchord"
app = root / "app"
main = (src / "MainActivity.kt").read_text()
policy = (src / "data/AudioConversionPolicy.kt").read_text()
service = (src / "data/LocalAudioConverter.kt").read_text()
assert "AppRoute.AudioConverter(listOf(song), song.title)" in main
assert "AppRoute.AudioConverter(eligible, target.title)" in main
assert "target.type == BrowseType.ALBUM && LocalGroups.isLocalAlbum(target.browseId)" in main
assert "ProcessBuilder(cmd)" in service and "createDocument(cr, parent" in service
assert "contentEquals(convertedTags.cover)" in service
assert "process.destroyForcibly()" in service and "DocumentsContract.deleteDocument(cr, it)" in service
assert "useLegacyPackaging = true" in (app / "build.gradle.kts").read_text()
script = (root / "native/converter/build.sh").read_text()
assert "--disable-network" in script and "--enable-protocol=file,pipe" in script
assert '"-map_metadata", "0"' in policy and '"-c:v", "copy"' in policy
for abi, machine in (("arm64-v8a", 183), ("armeabi-v7a", 40), ("x86_64", 62)):
    binary = (app / "src/main/jniLibs" / abi / "libwavefoldconvert.so").read_bytes()
    assert binary[:4] == b"\x7fELF" and binary[5] == 1
    assert struct.unpack_from("<HH", binary, 16) == (3, machine)  # PIE, target architecture
    is64 = binary[4] == 2
    if is64:
        off = struct.unpack_from("<Q", binary, 32)[0]
        size, count = struct.unpack_from("<HH", binary, 54)
    else:
        off = struct.unpack_from("<I", binary, 28)[0]
        size, count = struct.unpack_from("<HH", binary, 42)
    types = []
    for i in range(count):
        cursor = off + size * i
        kind = struct.unpack_from("<I", binary, cursor)[0]
        types.append(kind)
        if kind == 1:
            alignment = struct.unpack_from("<Q" if is64 else "<I", binary, cursor + (48 if is64 else 28))[0]
            assert alignment >= 16384, (abi, alignment)
    assert 3 in types, (abi, "Android PIE interpreter missing")
resources = list((app / "src/main/res").glob("values*/strings_wavefold_converter.xml"))
assert len(resources) == 25
expected = {el.get("name") for el in ET.parse(app / "src/main/res/values/strings_wavefold_converter.xml").getroot()}
assert len(expected) == 12
for path in resources: assert {el.get("name") for el in ET.parse(path).getroot()} == expected
print("PASS: local track/album routing, 3 native PIE ABIs, 16 KB alignment, 25 locales")
