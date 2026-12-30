"""Reject wrong package, version, ABI or certificate and generate text-only notes."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

def release_notes(version):
    label = "Experimental Aurora Editorial redesign" if "-redesign." in version else "Development beta" if "-beta" in version else "Stable release"
    changes = (
        "- Aurora Editorial Home, Library, Search and playback surfaces.\n"
        "- Grouped offline search and local search history.\n"
        "- Custom covers for Local Music and Liked Songs, with original covers retained as defaults.\n"
        "- Internal Wavefold namespaces and native identifiers; compatibility migration for existing data.\n"
        "- Experimental release only; back up your settings before switching channels.\n"
        "- Real-device validation is still in progress.\n"
        if version == "2.0.0-redesign.1" else (
            "- Home statistics take priority, with a swipeable recently played feature and streamlined shelves.\n"
            "- Preserve the original profile layout with rounded listening history and ranking cards.\n"
            "- Retain the original artist and collection headers, reuse release playback buttons, and add spaced rounded track rows to releases, playlists and mixes.\n"
            "- White play/pause controls; compact shuffle and repeat controls flank previous and next.\n"
            "- Full-height portrait queue with rounded cards and square rounded artwork in the queue and lyrics.\n"
            "- Settings retain their categories, remove internal dividers and use compact theme-aware switches.\n"
            "- Existing mini player and navigation are unchanged.\n"
            "- Experimental release only; back up your settings before switching channels. Real-device validation is still in progress.\n"
        ) if version == "2.0.0-redesign.2" else ""
    )
    return (
        f"# Wavefold {version}\n\n{label}. Local music player for Android.\n\n"
        + changes +
        "- Universal APK and architecture-specific variants.\n"
        "- Signature and integrity verified by the release pipeline.\n"
        "- See the commit history and source code at this tag for details.\n"
    )

def main():
    tag = sys.argv[1]
    version = tag.removeprefix("v")
    sdk = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "37.0.0"
    cert = os.environ["EXPECTED_CERT"].replace(":", "").strip().lower()
    if not re.fullmatch(r"[0-9a-f]{64}", cert):
        raise ValueError("Expected release certificate SHA-256 is invalid")
    expected_code = re.search(r'extra\["wavefoldVersionCode"\]\s*=\s*(\d+)', Path("build.gradle.kts").read_text()).group(1)
    source = Path("app/build/outputs/apk/prod/release")
    out = Path("release-output")
    out.mkdir(exist_ok=False)
    seen=set()
    def verify(apk):
        # Use apksig's structured verification result, not mutable CLI labels.
        verifier = Path(__file__).with_name("VerifyReleaseCertificate.java").resolve()
        sig = subprocess.run(["java", "--class-path", str(sdk/"lib/apksigner.jar"),
                              str(verifier), cert, str(apk)], capture_output=True, text=True)
        if sig.returncode != 0:
            message = (sig.stderr or sig.stdout).strip()
            raise ValueError(f"APK signature check failed: {apk.name}: {message}")
        meta = subprocess.check_output([str(sdk/"aapt"),"dump","badging",str(apk)], text=True)
        if not re.search(r"package: name='app\.wavefold\.player' versionCode='"+expected_code+r"' versionName='"+re.escape(version)+r"'", meta):
            raise ValueError(f"Package/version mismatch: {apk.name}")
        return meta
    for apk in sorted(source.glob("*.apk")):
        meta = verify(apk)
        abis = re.search(r"^native-code: (.+)", meta, re.M)
        declared = set(re.findall(r"'([^']+)'", abis.group(1))) if abis else set()
        supported = {"arm64-v8a", "armeabi-v7a", "x86_64"}
        # Cross-check the actual signed ZIP payload against Android's reported
        # native-code. A universal APK must not advertise partial ABIs from AARs.
        with zipfile.ZipFile(apk) as archive:
            actual = {m.group(1) for name in archive.namelist()
                      if (m := re.fullmatch(r"lib/([^/]+)/[^/]+\.so", name))}
        print(f"{apk.name}: native ABI declared={sorted(declared)}, packaged={sorted(actual)}", flush=True)
        if declared != actual:
            raise ValueError(f"Native ABI declaration/payload mismatch: {apk.name}: {sorted(declared)} != {sorted(actual)}")
        if len(actual) == 1 and actual <= supported:
            suffix = "_" + next(iter(actual))
        elif actual == supported:
            suffix=""
            # The phone embeds its Wear companion; verify its app ID, version and signer too.
            with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory() as tmp:
                embedded = "assets/wear/WavefoldWear.apk"
                if embedded not in archive.namelist():
                    raise ValueError("Universal APK is missing its Wear companion")
                companion = Path(tmp)/"wear.apk"
                with archive.open(embedded) as src, companion.open("wb") as dst:
                    shutil.copyfileobj(src,dst)
                verify(companion)
        else:
            raise ValueError(f"Unexpected native architecture: {apk.name}: {sorted(actual)}")
        if suffix in seen: raise ValueError(f"Duplicate ABI in {apk.name}")
        seen.add(suffix)
        shutil.copyfile(apk,out/f"Wavefold-{version}{suffix}.apk")
    if seen != {"","_arm64-v8a","_armeabi-v7a","_x86_64"}:
        raise ValueError(f"Expected universal + 3 ABI APKs, found {seen}")
    sums = []
    for apk in sorted(out.glob("*.apk")):
        with apk.open("rb") as stream: digest = hashlib.file_digest(stream,"sha256").hexdigest()
        sums.append(f"{digest}  {apk.name}")
    (out/"SHA256SUMS").write_text("\n".join(sums)+"\n")
    (out/"release-notes.md").write_text(release_notes(version), encoding="utf-8")
if __name__ == "__main__":
    main()
