"""Dependabot configuration and fail-closed pull-request validation."""
from pathlib import Path
import os
import re
import subprocess
import unittest

ROOT = Path(__file__).resolve().parents[2]
CONFIG = (ROOT / ".github/dependabot.yml").read_text()
FLOW = (ROOT / ".github/workflows/pipeline.yml").read_text()


def job(name, following):
    return FLOW.split(f"  {name}:\n", 1)[1].split(f"  {following}:\n", 1)[0]


class DependabotPolicy(unittest.TestCase):
    def test_version_updates_are_targeted_at_dev(self):
        self.assertTrue(CONFIG.startswith("version: 2\n"))
        blocks = re.split(r"(?m)^  - package-ecosystem: ", CONFIG)[1:]
        self.assertEqual([b.splitlines()[0] for b in blocks], ["gradle", "github-actions"])
        for block in blocks:
            for required in ("directory: /", "target-branch: dev", "interval: weekly",
                             "open-pull-requests-limit:", "groups:"):
                self.assertIn(required, block)
        self.assertNotIn("registries:", CONFIG)
        self.assertNotIn("insecure-external-code-execution", CONFIG)

    def test_prs_use_disposable_production_packaging(self):
        self.assertIn("pull_request:\n    branches: [dev, main]", FLOW)
        self.assertNotIn("pull_request_target:", FLOW)
        parity = job("production-parity", "pr-validation")
        self.assertIn("github.event_name == 'pull_request'", parity)
        self.assertIn("check_release_gradle.sh", parity)
        self.assertNotIn("secrets.", parity)
        self.assertNotIn("actions/cache/save", parity)
        self.assertIn("persist-credentials: false", parity)
        validate = job("validate", "production-parity")
        save = validate.split("name: Save refreshed Gradle cache", 1)[1]
        self.assertIn("github.event_name == 'push'", save)
        for name, following in (("rotate-cache", "release-plan"),
                                ("release-plan", "signed-build"),
                                ("signed-build", "publish"),
                                ("publish", "clean-tag-cache")):
            self.assertIn("github.event_name == 'push'", job(name, following))
        self.assertNotIn("secrets.", FLOW.split("  signed-build:", 1)[0])

    def test_pr_gate_fails_if_any_required_result_is_not_success(self):
        gate = job("pr-validation", "rotate-cache")
        self.assertIn("always() && github.event_name == 'pull_request'", gate)
        self.assertIn("needs: [preflight, validate, source-policy, wiring, catalog, codec, production-parity]", gate)
        variables = ("VALIDATION", "SOURCE_POLICY", "WIRING", "CATALOG", "CODEC", "PACKAGING")
        for var in variables:
            self.assertIn(f"          {var}:", gate)
        shell = "\n".join(line[10:] for line in gate.split("        run: |\n", 1)[1].splitlines())
        env = dict(os.environ, SCOPE="full", PREFLIGHT="success", **dict.fromkeys(variables, "success"))
        self.assertEqual(subprocess.run(["bash", "-c", shell], env=env, capture_output=True).returncode, 0)
        for var in variables:
            for result in ("failure", "cancelled", "skipped", ""):
                with self.subTest(var=var, result=result):
                    self.assertNotEqual(
                        subprocess.run(["bash", "-c", shell], env=dict(env, **{var: result}),
                                       capture_output=True).returncode, 0)

    def test_config_scope_never_masquerades_as_a_full_test_run(self):
        gate = job("pr-validation", "rotate-cache")
        variables = ("VALIDATION", "SOURCE_POLICY", "WIRING", "CATALOG", "CODEC", "PACKAGING")
        shell = "\n".join(line[10:] for line in gate.split("        run: |\n", 1)[1].splitlines())
        env = dict(os.environ, SCOPE="legacy-config", PREFLIGHT="success",
                   **dict.fromkeys(variables, "skipped"))
        self.assertEqual(subprocess.run(["bash", "-c", shell], env=env, capture_output=True).returncode, 0)
        for bad in ({"PREFLIGHT": "failure"}, {"SCOPE": ""}, {"SCOPE": "full"}, {"PACKAGING": "failure"}):
            with self.subTest(bad=bad):
                self.assertNotEqual(subprocess.run(["bash", "-c", shell],
                                                  env=dict(env, **bad), capture_output=True).returncode, 0)
