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

        def make_apk(dest, abis=(), wear=None, v3=True):
            unsigned = root / "unsigned.apk"
            unsigned.write_bytes(base.read_bytes())
            with zipfile.ZipFile(unsigned, "a") as z:
                for abi in abis:
                    z.writestr(f"lib/{abi}/libfixture.so", b"ABI marker only; never installed")
                if wear is not None:
                    z.write(wear, "assets/wear/BitChordWear.apk")
            run(TOOLS / "apksigner", "sign", "--ks", key, "--ks-key-alias", "fixture",
                "--ks-pass", f"pass:{pw}", "--v2-signing-enabled", "true",
                "--v3-signing-enabled", str(v3).lower(), "--v1-signing-enabled", "false", "--out", dest, unsigned)

        wear = root / "wear.apk"
        make_apk(wear)
        src = root / "app/build/outputs/apk/prod/release"
        src.mkdir(parents=True)
        for abi in ABI:
            make_apk(src / f"app-prod-{abi}-release.apk", (abi,), v3=(abi != "arm64-v8a"))
        make_apk(src / "app-prod-universal-release.apk", ABI, wear)
        # Prove the actual SDK emits a format the parser can check, and use
        # the production script (not a mocked subprocess).
        run(sys.executable, SCRIPT, TAG, cwd=root, env=env)
        output = root / "release-output"
        assert len(list(output.glob("Wavefold-*.apk"))) == 4
        assert len((output / "SHA256SUMS").read_text().splitlines()) == 4
        shutil.rmtree(output)
        # Reproduce the real packaging problem: a dependency adds an x86
        # library to an otherwise complete universal APK. Reject despite its
        # valid signature, then restore the correct signed variant.
        universal = src / "app-prod-universal-release.apk"
        correct = universal.read_bytes()
        make_apk(universal, (*ABI, "x86"), wear)
        unsupported = subprocess.run([sys.executable, str(SCRIPT), TAG], cwd=root,
                                     env=env, capture_output=True, text=True)
        assert unsupported.returncode != 0 and "Unexpected native architecture" in unsupported.stderr
        assert "x86" in unsupported.stdout
        universal.write_bytes(correct)
        shutil.rmtree(output)
        bad_env = dict(env, EXPECTED_CERT="0" * 64)
        result = subprocess.run([sys.executable, str(SCRIPT), TAG], cwd=root,
                                env=bad_env, capture_output=True, text=True)
        assert result.returncode != 0 and "Signing certificate mismatch" in result.stderr
        verifier = SCRIPT.with_name("VerifyReleaseCertificate.java")
        cmd = ["java", "--class-path", str(TOOLS/"lib/apksigner.jar"), str(verifier), env["EXPECTED_CERT"]]
        def reject(apk):
            result = subprocess.run([*cmd, str(apk)], capture_output=True, text=True)
            assert result.returncode != 0, f"Unexpected acceptance: {apk.name}"
        reject(base)
        apk = src / "app-prod-arm64-v8a-release.apk"
        tampered = root / "tampered.apk"
        tampered.write_bytes(apk.read_bytes())
        with zipfile.ZipFile(tampered, "a") as z:
            z.writestr("untrusted.txt", b"test tampering")
        reject(tampered)
        second = root / "second.p12"
        run("keytool", "-genkeypair", "-alias", "second", "-keyalg", "RSA",
            "-keysize", "2048", "-validity", "2", "-dname", "CN=Second fixture",
            "-keystore", second, "-storetype", "PKCS12", "-storepass", pw,
            "-keypass", pw, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        multi = root / "multi.apk"
        run(TOOLS / "apksigner", "sign", "--ks", key, "--ks-pass", f"pass:{pw}",
            "--next-signer", "--ks", second, "--ks-pass", f"pass:{pw}",
            "--v2-signing-enabled", "true", "--v3-signing-enabled", "false",
            "--v1-signing-enabled", "false", "--out", multi, base)
        reject(multi)
        stamp = root / "stamped.apk"
        run(TOOLS / "apksigner", "sign", "--ks", key, "--ks-pass", f"pass:{pw}",
            "--stamp-signer", "--ks", second, "--ks-pass", f"pass:{pw}",
            "--out", stamp, base)
        reject(stamp)
        lineage = root / "lineage"
        run(TOOLS / "apksigner", "rotate", "--out", lineage,
            "--old-signer", "--ks", key, "--ks-pass", f"pass:{pw}",
            "--new-signer", "--ks", second, "--ks-pass", f"pass:{pw}")
        rotated = root / "rotated.apk"
        run(TOOLS / "apksigner", "sign", "--lineage", lineage,
            "--ks", key, "--ks-pass", f"pass:{pw}", "--next-signer",
            "--ks", second, "--ks-pass", f"pass:{pw}", "--out", rotated, base)
        reject(rotated)
        print("Real build-tools 37: V2/V3, four signed APKs, Wear companion, wrong key, unsigned, tampered, multiple signers, source stamp and key rotation rejection passed.")


if __name__ == "__main__":
    main()
