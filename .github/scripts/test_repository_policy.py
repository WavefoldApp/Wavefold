"""CI guardrails: do not ship secret material, legacy release jobs, or duplicate project docs."""
import re
import subprocess
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]

class RepositoryPolicy(unittest.TestCase):
    def test_no_generated_or_secret_files_are_tracked(self):
        names=subprocess.check_output(["git","ls-files","-z"],cwd=ROOT).decode().split("\0")
        for name in filter(None,names):
            with self.subTest(name=name):
                fn=Path(name).name.lower()
                self.assertFalse(fn.endswith((".apk",".aab",".jks",".keystore",".p12",".pfx",".pem",".key",".pyc",".log")))
                self.assertNotIn(fn,("local.properties","keystore.properties",".env"))
                self.assertFalse(any(p in {".gradle",".kotlin","__pycache__","release-output"} for p in Path(name).parts))
                self.assertFalse(fn.startswith(".env.") and fn!=".env.example")
    def test_single_workflow_and_no_retired_deployment(self):
        workflows=list((ROOT/".github/workflows").glob("*.yml"))
        self.assertEqual([p.name for p in workflows],["pipeline.yml"])
        self.assertFalse((ROOT/"backend").exists())
        self.assertFalse((ROOT/"Banner.png").exists())
        self.assertFalse((ROOT/"Logo.png").exists())
        self.assertTrue((ROOT/"LICENSE").exists())
    def test_no_standalone_tv_sources_or_build_target(self):
        self.assertFalse((ROOT/"tv").exists())
        settings=(ROOT/"settings.gradle.kts").read_text()
        self.assertNotIn('include(":tv")',settings)
        self.assertIn('include(":app")',settings)
        self.assertIn('include(":wearos")',settings)
        for path, removed in (
            ("app/src/main/java/app/wavefold/player/data/AppUpdateChecker.kt","findTvUpdate"),
            ("app/src/main/java/app/wavefold/player/data/LocalMediaRepository.kt","extraLocalMusic"),
            ("app/src/main/java/app/wavefold/player/ui/player/CanvasArtworkPlayer.kt","CanvasPlaybackLimits"),
        ):
            self.assertNotIn(removed,(ROOT/path).read_text())
        self.assertFalse((ROOT/"sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player/SyncedLyricsPanel.kt").exists())
        self.assertIn("Wavefold-", (ROOT/"app/build.gradle.kts").read_text())
        self.assertTrue((ROOT/"wearos/build.gradle.kts").is_file())
    def test_wavefold_public_identity(self):
        self.assertFalse((ROOT/".github/FUNDING.yml").exists())
        settings=(ROOT/"app/src/main/java/app/wavefold/player/ui/screens/SettingsSheet.kt").read_text()
        self.assertNotIn("discord.gg/pDdKfrdHY6",settings)
        self.assertNotIn("bitchord.kushagrasingh.in",settings)
        self.assertIn("https://github.com/WavefoldApp",settings)
        self.assertIn("https://github.com/TeamBitChord/BitChord",settings) # attribution
        for path in (
            "app/src/main/java/app/wavefold/player/WavefoldApplication.kt",
            "app/src/main/java/app/wavefold/player/data/MusicBrainzMetadataClient.kt",
            "app/src/main/java/app/wavefold/player/data/scrobbling/LastFM.kt",
            "app/src/main/java/app/wavefold/player/data/stats/ArtistFacts.kt",
            "shared/src/jvmSharedMain/kotlin/app/wavefold/player/data/lyrics/LrcLib.kt",
            "shared/src/jvmSharedMain/kotlin/app/wavefold/player/data/lyrics/LyricsHttp.kt",
        ):
            text=(ROOT/path).read_text()
            self.assertIn("https://github.com/WavefoldApp/Wavefold",text)
            self.assertNotIn("https://github.com/kushagrasinghx/BitChord",text)
        self.assertFalse((ROOT/"app/src/main/java/app/wavefold/player/data/presence/AndroidPresence.kt").exists())
        self.assertNotIn("api.bitchord.kushagrasingh.in", (ROOT/"shared/src/jvmSharedMain/kotlin/app/wavefold/player/data/presence/Presence.kt").read_text())
        store=(ROOT/"app/src/main/java/app/wavefold/player/download/DownloadStore.kt").read_text()
        self.assertIn('const val FOLDER = "Wavefold"',store)
        self.assertIn('const val LEGACY_FOLDER = "BitChord"',store)
        self.assertIn("DownloadStore.LEGACY_FOLDER",(ROOT/"app/src/main/java/app/wavefold/player/data/LocalMediaRepository.kt").read_text())
        self.assertIn("Kushagra Singh",(ROOT/"MAINTAINERS.md").read_text())
    def test_no_legacy_preview_markdown(self):
        for p in list(ROOT.glob("WAVEFOLD-*.md"))+list((ROOT/"docs").glob("WAVEFOLD-*.md")):
            self.fail(f"unexpected internal preview note: {p.name}")
    def test_pipeline_publication_scope(self):
        text=(ROOT/".github/workflows/pipeline.yml").read_text()
        self.assertIn("branches: [dev, main]",text)
        self.assertIn("needs: [release-plan, signed-build]",text)
        self.assertIn("github.event_name == 'push' && startsWith(github.ref, 'refs/tags/')",text)
        self.assertNotIn("pull_request_target:",text)
        self.assertNotIn("secrets.",text.split("signed-build:",1)[0])
        self.assertIn("environment: wavefold-release",text)
        self.assertNotIn("deploy-backend",text)
