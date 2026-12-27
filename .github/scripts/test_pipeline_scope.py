from pathlib import Path
import re
import unittest
from pipeline_scope import mode_for, ALLOWED_BOOTSTRAP

WAVEFOLD = '    applicationId = "app.wavefold.player"'
LEGACY = '    applicationId = "com.music.bitchord"'
CONFIG = {".github/dependabot.yml", ".github/workflows/pipeline.yml"}

class PipelineScope(unittest.TestCase):
    def test_full_for_wavefold_on_all_channels(self):
        for event, ref, base in (("push", "refs/heads/dev", ""),
                                  ("push", "refs/heads/main", ""),
                                  ("push", "refs/tags/v2.0.0", ""),
                                  ("pull_request", "refs/pull/1/merge", "main"),
                                  ("pull_request", "refs/pull/2/merge", "dev")):
            self.assertEqual(mode_for(WAVEFOLD, event, ref, base, CONFIG), "full")

    def test_legacy_main_bootstrap_only(self):
        self.assertEqual(mode_for(LEGACY, "pull_request", "refs/pull/1/merge", "main",
                                  set(ALLOWED_BOOTSTRAP)), "legacy-config")
        self.assertEqual(mode_for(LEGACY, "push", "refs/heads/main", "", CONFIG), "legacy-config")

    def test_legacy_funding_removal_only(self):
        changed = {".github/FUNDING.yml"}
        self.assertEqual(mode_for(LEGACY, "pull_request", "refs/pull/1/merge", "main", changed), "legacy-config")
        with self.assertRaises(ValueError):
            mode_for(LEGACY, "pull_request", "refs/pull/1/merge", "main", changed, funding_present=True)

    def test_no_legacy_code_or_other_file_bypass(self):
        for path in ("app/build.gradle.kts", "settings.gradle.kts", "app/src/main/AndroidManifest.xml",
                     "native/converter/build.sh", "README.md", ".github/workflows/unknown.yml"):
            with self.subTest(path=path), self.assertRaises(ValueError):
                mode_for(LEGACY, "pull_request", "refs/pull/1/merge", "main", CONFIG | {path})

    def test_no_legacy_tags_dev_or_manual(self):
        for event, ref, base in (("push", "refs/heads/dev", ""), ("push", "refs/tags/v1.12", ""),
                                 ("pull_request", "refs/pull/2/merge", "dev"),
                                 ("workflow_dispatch", "refs/heads/main", "")):
            with self.subTest(event=event, ref=ref), self.assertRaises(ValueError):
                mode_for(LEGACY, event, ref, base, CONFIG)

    def test_empty_and_unknown_identity_rejected(self):
        for app, changed in ((LEGACY, set()), ('applicationId = "other.app"', CONFIG)):
            with self.assertRaises(ValueError):
                mode_for(app, "pull_request", "refs/pull/1/merge", "main", changed)

    def test_full_workflow_has_no_legacy_release_escape(self):
        flow = (Path(__file__).resolve().parents[2] / ".github/workflows/pipeline.yml").read_text()
        for job in ("source-policy", "wiring", "catalog", "codec", "validate", "production-parity"):
            # Parse the complete job using indented job boundaries, not nested steps.
            block = re.split(r"(?m)^  [a-z-]+:\s*$", flow.split(f"  {job}:\n",1)[1],1)[0]
            self.assertIn("needs: preflight", block)
            self.assertIn("needs.preflight.outputs.mode == 'full'", block)
