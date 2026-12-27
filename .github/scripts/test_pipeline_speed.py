"""Speed up the critical path without bypassing validation or signing boundaries."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
FLOW = (ROOT / ".github/workflows/pipeline.yml").read_text()
SCRIPT = ROOT / ".github/scripts/setup_android_cli.sh"

def job(name, following):
    return FLOW.split("  " + name + ":\n", 1)[1].split("  " + following + ":\n", 1)[0]

class PipelineSpeed(unittest.TestCase):
    def test_parallel_parity_and_full_test_graph(self):
        validate = job("validate", "production-parity")
        parity = job("production-parity", "pr-validation")
        self.assertEqual(validate.count("./gradlew"), 1)
        for task in (":shared:jvmTest", ":sharedUi:jvmTest", ":app:testDevDebugUnitTest",
                     ":app:assembleDevDebug", ":app:lintVitalProdRelease"):
            self.assertIn(task, validate)
        self.assertNotIn("check_release_gradle.sh", validate)
        self.assertIn("check_release_gradle.sh", parity)
        self.assertIn("needs: preflight", parity)
        self.assertNotIn("needs: validate", parity)
        self.assertNotIn("actions/cache/save", parity)
        rotation = job("rotate-cache", "release-plan")
        self.assertIn("needs.production-parity.result == 'success'", rotation)
        self.assertIn("needs.validate.result == 'success'", rotation)

    def test_tag_warm_cache_and_signing_gates(self):
        validate = job("validate", "production-parity")
        save = validate.split("name: Save refreshed Gradle cache", 1)[1]
        self.assertIn("startsWith(github.ref, 'refs/tags/')", save)
        self.assertIn("github.event_name == 'push'", save)
        self.assertNotIn("secrets.", validate)
        self.assertIn("needs: preflight", job("release-plan", "signed-build"))
        self.assertNotIn("needs: validate", job("release-plan", "signed-build"))
        signed = job("signed-build", "publish")
        self.assertIn("needs: [release-plan, validate, source-policy, wiring, catalog, codec]", signed)
        self.assertIn("key: ${{ needs.validate.outputs.cache-key }}", signed)
        self.assertIn("--no-build-cache", signed)
        self.assertNotIn("actions/cache/save", signed)
        self.assertIn("Verify and package release", signed)
        self.assertIn("sha256sum -c SHA256SUMS", job("publish", "clean-tag-cache"))
        self.assertIn("needs: [publish, validate]", FLOW.split("  clean-tag-cache:\n", 1)[1])

    def test_warm_sdk_does_not_download_android_cli(self):
        probes = ["platforms/android-36/android.jar", "platforms/android-37.0/android.jar",
                  "build-tools/35.0.0/aapt2", "build-tools/37.0.0/aapt2",
                  "ndk/27.0.12077973/source.properties", "cmake/3.22.1/bin/cmake"]
        with tempfile.TemporaryDirectory() as d:
            base = Path(d)
            sdk, stub = base / "sdk", base / "bin"
            (sdk / "licenses").mkdir(parents=True)
            stub.mkdir()
            for probe in probes:
                p = sdk / probe
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text("fixture")
            for name in ("curl", "sudo", "android"):
                p = stub / name
                p.write_text("#!/bin/sh\nexit 99\n")
                p.chmod(0o755)
            env = dict(os.environ, ANDROID_HOME=str(sdk), RUNNER_TEMP=str(base),
                       GITHUB_ENV=str(base / "env"), PATH=str(stub) + ":" + os.environ["PATH"])
            process = subprocess.run(["bash", str(SCRIPT)], env=env, capture_output=True, text=True)
            self.assertEqual(process.returncode, 0, process.stderr)
            self.assertIn("already installed", process.stdout)
            self.assertIn("ANDROID_HOME=" + str(sdk), (base / "env").read_text())
