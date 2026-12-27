"""Exercise release packaging against the pinned SDK, without release secrets."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile

SCRIPT = Path(__file__).with_name("package_release.py").resolve()
ABI = ("arm64-v8a", "armeabi-v7a", "x86_64")
TAG = "v2.0.0-beta"
SDK = Path(os.environ["ANDROID_HOME"]).resolve()
TOOLS = SDK / "build-tools" / "37.0.0"


def run(*args, **kwargs):
    return subprocess.run([str(x) for x in args], check=True, **kwargs)


def main():
    with tempfile.TemporaryDirectory(prefix="wavefold-package-test-") as name:
        root = Path(name)
        env = os.environ.copy()
        # Only a disposable test identity; never read the real signing secrets.
        key = root / "fixture.p12"
        pw = "fixture-only"
        run("keytool", "-genkeypair", "-alias", "fixture", "-keyalg", "RSA",
            "-keysize", "2048", "-validity", "2", "-dname", "CN=Wavefold CI fixture",
            "-keystore", key, "-storetype", "PKCS12", "-storepass", pw,
            "-keypass", pw, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        der = subprocess.check_output(["keytool", "-exportcert", "-alias", "fixture",
                                      "-keystore", str(key), "-storepass", pw])
        env["EXPECTED_CERT"] = hashlib.sha256(der).hexdigest()
        env["ANDROID_HOME"] = str(SDK)
        (root / "build.gradle.kts").write_text('extra["bitchordVersionCode"] = 168')
        manifest = root / "AndroidManifest.xml"
        manifest.write_text(
            '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
            'package="app.wavefold.player" android:versionCode="168" '
            'android:versionName="2.0.0-beta"><uses-sdk android:minSdkVersion="26"/>'
            '<application android:label="CI fixture"/></manifest>'
        )
        base = root / "base.apk"
        run(TOOLS / "aapt", "package", "-f", "-M", manifest,
            "-I", SDK / "platforms/android-37.0/android.jar", "-F", base)

        def make_apk(dest, abis=(), wear=None):
            unsigned = root / "unsigned.apk"
            unsigned.write_bytes(base.read_bytes())
            with zipfile.ZipFile(unsigned, "a") as z:
                for abi in abis:
                    z.writestr(f"lib/{abi}/libfixture.so", b"ABI marker only; never installed")
                if wear is not None:
                    z.write(wear, "assets/wear/BitChordWear.apk")
            run(TOOLS / "apksigner", "sign", "--ks", key, "--ks-key-alias", "fixture",
                "--ks-pass", f"pass:{pw}", "--out", dest, unsigned)

        wear = root / "wear.apk"
        make_apk(wear)
        src = root / "app/build/outputs/apk/prod/release"
        src.mkdir(parents=True)
        for abi in ABI:
            make_apk(src / f"app-prod-{abi}-release.apk", (abi,))
        make_apk(src / "app-prod-universal-release.apk", ABI, wear)
        # Prove the actual SDK emits a format the parser can check, and use
        # the production script (not a mocked subprocess).
        run(sys.executable, SCRIPT, TAG, cwd=root, env=env)
        output = root / "release-output"
        assert len(list(output.glob("Wavefold-*.apk"))) == 4
        assert len((output / "SHA256SUMS").read_text().splitlines()) == 4
        shutil.rmtree(output)
        bad_env = dict(env, EXPECTED_CERT="0" * 64)
        result = subprocess.run([sys.executable, str(SCRIPT), TAG], cwd=root,
                                env=bad_env, capture_output=True, text=True)
        assert result.returncode != 0 and "Signing certificate mismatch" in result.stderr
        print("Real build-tools 37: four signed APKs, Wear companion, and wrong-certificate rejection passed.")


if __name__ == "__main__":
    main()
