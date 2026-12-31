import os
import subprocess
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile
import package_release

class PackagePolicy(unittest.TestCase):
    def run_case(self, bad=None):
        cert="a"*64
        cwd=Path.cwd()
        with tempfile.TemporaryDirectory() as t:
            os.chdir(t)
            try:
                Path("build.gradle.kts").write_text('extra["wavefoldVersionCode"] = 167')
                src=Path("app/build/outputs/apk/prod/release")
                src.mkdir(parents=True)
                arches={"universal":"arm64-v8a armeabi-v7a x86_64","arm64-v8a":"arm64-v8a","armeabi-v7a":"armeabi-v7a","x86_64":"x86_64"}
                if bad=="extra_abi":
                    arches["universal"] += " x86"
                for name in arches:
                    if bad=="missing" and name=="x86_64": continue
                    with zipfile.ZipFile(src/(name+".apk"),"w") as z:
                        for abi in arches[name].split():
                            if not (bad=="payload_mismatch" and name=="universal" and abi=="x86_64"):
                                z.writestr(f"lib/{abi}/libfixture.so",b"fixture")
                        if name=="universal" and bad!="wear":
                            z.writestr("assets/wear/WavefoldWear.apk",b"synthetic fixture only")
                def fake(cmd,text=True):
                    name=Path(cmd[-1]).stem
                    pkg="wrong" if bad=="package" else "app.wavefold.player"
                    return f"package: name='{pkg}' versionCode='167' versionName='2.0.0-beta.1'\nnative-code: "+" ".join(f"'{a}'" for a in arches.get(name,"arm64-v8a").split())
                def fake_verify(cmd, **kwargs):
                    self.assertEqual(cmd[0], "java")
                    self.assertEqual(cmd[-2], cert)
                    self.assertTrue(cmd[-3].endswith("VerifyReleaseCertificate.java"))
                    return subprocess.CompletedProcess(cmd, 1 if bad=="cert" else 0,
                                                       stdout="", stderr="invalid signature" if bad=="cert" else "")
                with patch("subprocess.run", side_effect=fake_verify),patch.dict(os.environ,{"ANDROID_HOME":t,"EXPECTED_CERT":cert}),patch("sys.argv",["package_release.py","v2.0.0-beta.1"]),patch("subprocess.check_output",side_effect=fake):
                    if bad:
                        with self.assertRaises(ValueError): package_release.main()
                    else:
                        package_release.main()
                        self.assertEqual(len(list(Path("release-output").glob("Wavefold-*.apk"))),4)
                        self.assertNotIn("![",Path("release-output/release-notes.md").read_text())
                        self.assertNotIn("BitChord",Path("release-output/release-notes.md").read_text())
            finally: os.chdir(cwd)
    def test_release_notes_in_english_for_both_channels(self):
        beta = package_release.release_notes("2.0.0-beta")
        stable = package_release.release_notes("2.0.0")
        self.assertIn("Development beta. Local music player for Android.", beta)
        self.assertIn("Stable release. Local music player for Android.", stable)
        redesign = package_release.release_notes("2.0.0-redesign.1")
        self.assertIn("Experimental Aurora Editorial redesign", redesign)
        self.assertIn("Grouped offline search", redesign)
        self.assertIn("Real-device validation is still in progress", redesign)
        redesign2 = package_release.release_notes("2.0.0-redesign.2")
        self.assertIn("Full-height portrait queue", redesign2)
        self.assertIn("compact theme-aware switches", redesign2)
        self.assertIn("Real-device validation is still in progress", redesign2)
        redesign3 = package_release.release_notes("2.0.0-redesign.3")
        for marker in ("By Wavefold", "Recap Aurora", "compact card above Statistics", "Experimental channel", "three-step welcome", "exported posters", "Real-device validation is still in progress"):
            self.assertIn(marker, redesign3)
        redesign4 = package_release.release_notes("2.0.0-redesign.4")
        for marker in ("Immersive Replay and Recap", "four aspect ratios", "dark mode", "audio-route control position", "Real-device validation is still in progress"):
            self.assertIn(marker, redesign4)
        redesign5 = package_release.release_notes("2.0.0-redesign.5")
        for marker in ("seasonal mixes", "rolling three-month mix", "floating preview", "complete square rounded", "Real-device validation is still in progress"):
            self.assertIn(marker, redesign5)
        redesign6 = package_release.release_notes("2.0.0-redesign.6")
        for marker in ("launcher icon", "festive icon changes", "launchable fallback", "opaque", "measured content", "Real-device validation is still in progress"):
            self.assertIn(marker, redesign6)
        for notes in (beta, stable, redesign, redesign2, redesign3, redesign4, redesign5, redesign6):
            self.assertIn("Signature and integrity verified", notes)
            self.assertNotIn("![", notes)
            self.assertNotIn("BitChord", notes)
    def test_correct_assets(self):
        self.run_case()
    def test_rejects_incomplete_or_wrong_assets(self):
        for bad in ["cert","package","missing","wear","extra_abi","payload_mismatch"]:
            with self.subTest(bad=bad): self.run_case(bad)
