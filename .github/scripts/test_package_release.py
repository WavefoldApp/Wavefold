import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile
import package_release

class PackagePolicy(unittest.TestCase):
    def run_case(self, bad=None, signer="Signer #1"):
        cert="a"*64
        cwd=Path.cwd()
        with tempfile.TemporaryDirectory() as t:
            os.chdir(t)
            try:
                Path("build.gradle.kts").write_text('extra["bitchordVersionCode"] = 167')
                src=Path("app/build/outputs/apk/prod/release")
                src.mkdir(parents=True)
                arches={"universal":"arm64-v8a armeabi-v7a x86_64","arm64-v8a":"arm64-v8a","armeabi-v7a":"armeabi-v7a","x86_64":"x86_64"}
                for name in arches:
                    if bad=="missing" and name=="x86_64": continue
                    with zipfile.ZipFile(src/(name+".apk"),"w") as z:
                        if name=="universal" and bad!="wear":
                            z.writestr("assets/wear/BitChordWear.apk",b"synthetic fixture only")
                def fake(cmd,text=True):
                    name=Path(cmd[-1]).stem
                    if "apksigner" in cmd[0]:
                        if bad=="missing_cert":
                            return "DOES NOT CONTAIN A CERTIFICATE"
                        record = signer + " certificate SHA-256 digest: " + ("b"*64 if bad=="cert" else cert)
                        if bad=="extra_signer":
                            record += "\nSigner #2 certificate SHA-256 digest: " + cert
                        if bad=="rotation":
                            record += "\nV3.1 Signer: certificate SHA-256 digest: " + "b"*64
                        if bad=="stamp":
                            record += "\nSource Stamp Signer: certificate SHA-256 digest: " + cert
                        if bad=="malformed":
                            record += "00"
                        return record
                    pkg="wrong" if bad=="package" else "app.wavefold.player"
                    return f"package: name='{pkg}' versionCode='167' versionName='2.0.0-beta.1'\nnative-code: "+" ".join(f"'{a}'" for a in arches.get(name,"arm64-v8a").split())
                with patch.dict(os.environ,{"ANDROID_HOME":t,"EXPECTED_CERT":cert}),patch("sys.argv",["package_release.py","v2.0.0-beta.1"]),patch("subprocess.check_output",side_effect=fake):
                    if bad:
                        with self.assertRaises(ValueError): package_release.main()
                    else:
                        package_release.main()
                        self.assertEqual(len(list(Path("release-output").glob("Wavefold-*.apk"))),4)
                        self.assertNotIn("![",Path("release-output/release-notes.md").read_text())
                        self.assertNotIn("BitChord",Path("release-output/release-notes.md").read_text())
            finally: os.chdir(cwd)
    def test_correct_assets(self):
        for signer in ["Signer #1", "Signer:", "V3.0 Signer:"]:
            with self.subTest(signer=signer): self.run_case(signer=signer)
    def test_rejects_incomplete_or_wrong_assets(self):
        for bad in ["cert","package","missing","wear","missing_cert","extra_signer","rotation","stamp","malformed"]:
            with self.subTest(bad=bad): self.run_case(bad)
