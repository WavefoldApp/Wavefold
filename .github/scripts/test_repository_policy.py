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
