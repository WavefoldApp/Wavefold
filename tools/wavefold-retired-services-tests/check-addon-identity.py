"""Guard the Wavefold add-on identity without contacting any add-on servers."""
from pathlib import Path
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
src = root / "app/src/main/java/app/wavefold/player/data/sources"
addon = src / "addon"
auth = (addon / "AddonAuth.kt").read_text()
client = (addon / "AddonClient.kt").read_text()
formats = (addon / "SourceFormats.kt").read_text()
manifest = (addon / "AddonModels.kt").read_text()
codec = (addon / "AddonUrlCodec.kt").read_text()
build = (root / "app/build.gradle.kts").read_text()
assert 'getProperty("WAVEFOLD_ADDON_AUTH_SERVER")' in build
assert 'getenv("WAVEFOLD_ADDON_AUTH_SERVER")' in build
assert 'getProperty("ADDON_AUTH_SERVER")' not in build
assert 'getenv("ADDON_AUTH_SERVER")' not in build
assert '"X-Wavefold-Token"' in auth and '"X-Wavefold-Proof"' in auth
assert '"wavefold-addon-proof/v1"' in auth and '"wavefold_addon_auth_"' in auth
assert '"X-BitChord-' not in auth and '"bitchord-addon-proof/v1"' not in auth
assert 'openSecure(context, "wavefold_tester_secure")' in auth
assert 'openSecure(context, "wavefold_addon_auth_secure")' in auth
assert 'followRedirects(false).followSslRedirects(false)' in auth
assert 'parsed.isHttps' in auth
assert 'Wavefold/v' in formats and 'Wavefold/v' in client
assert 'BitChord/v' not in formats and 'BitChord/v' not in client
assert 'requiresLegacyProviderAuth' in manifest and 'requiresWavefoldAuth' in manifest
assert 'scheme.equals("BitChord", ignoreCase = true)' in client
assert 'LEGACY_AUTH_REFUSAL' in client
assert 'wavefold-addon' in codec and 'bitchord-addon' in codec
for filename in ("backup_rules.xml", "data_extraction_rules.xml"):
    tree = ET.parse(root / "app/src/main/res/xml" / filename)
    exclusions = [el.get("path") for el in tree.findall(".//exclude")]
    for path in ("wavefold_addon_auth_secure.xml", "wavefold_tester_secure.xml",
                 "bitchord_addon_auth_secure.xml", "bitchord_tester_secure.xml"):
        assert path in exclusions, (filename, path)
print("PASS: Wavefold add-on identity, isolated credentials, opt-in authentication and migration guards")
