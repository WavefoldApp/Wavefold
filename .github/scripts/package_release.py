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

def main():
    tag = sys.argv[1]
    version = tag.removeprefix("v")
    sdk = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "37.0.0"
    cert = os.environ["EXPECTED_CERT"].replace(":", "").strip().lower()
    if not re.fullmatch(r"[0-9a-f]{64}", cert):
        raise ValueError("Expected release certificate SHA-256 is invalid")
    expected_code = re.search(r'extra\["bitchordVersionCode"\]\s*=\s*(\d+)', Path("build.gradle.kts").read_text()).group(1)
    source = Path("app/build/outputs/apk/prod/release")
    out = Path("release-output")
    out.mkdir(exist_ok=False)
    seen=set()
    def verify(apk):
        sig = subprocess.check_output([str(sdk/"apksigner"),"verify","--print-certs",str(apk)], text=True)
        # Build-tools 37 labels v3 signatures "V3.0 Signer:", unlike older
        # apksigner versions that print "Signer #1". Require exactly one
        # certificate record, with a recognized single-signer label and the
        # pinned fingerprint; never silently ignore an additional signer.
        records = [line.strip() for line in sig.splitlines()
                   if "certificate SHA-256 digest:" in line]
        match = re.fullmatch(
            r"(?:Signer #1|Signer:|V3\.0 Signer:) certificate SHA-256 digest: ([0-9a-fA-F]{64})",
            records[0],
        ) if len(records) == 1 else None
        if match is None:
            raise ValueError(f"Unexpected signing certificate output: {apk.name}")
        if match.group(1).lower() != cert:
            raise ValueError(f"Signing certificate mismatch: {apk.name}")
        meta = subprocess.check_output([str(sdk/"aapt"),"dump","badging",str(apk)], text=True)
        if not re.search(r"package: name='app\.wavefold\.player' versionCode='"+expected_code+r"' versionName='"+re.escape(version)+r"'", meta):
            raise ValueError(f"Package/version mismatch: {apk.name}")
        return meta
    for apk in sorted(source.glob("*.apk")):
        meta = verify(apk)
        abis = re.search(r"^native-code: (.+)", meta, re.M)
        abi_names = re.findall(r"'([^']+)'", abis.group(1)) if abis else []
        if len(abi_names) == 1 and abi_names[0] in ("arm64-v8a","armeabi-v7a","x86_64"):
            suffix = "_" + abi_names[0]
        elif set(abi_names) == {"arm64-v8a","armeabi-v7a","x86_64"}:
            suffix=""
            # The phone embeds its Wear companion; verify its app ID, version and signer too.
            with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory() as tmp:
                embedded = "assets/wear/BitChordWear.apk"
                if embedded not in archive.namelist():
                    raise ValueError("Universal APK is missing its Wear companion")
                companion = Path(tmp)/"wear.apk"
                with archive.open(embedded) as src, companion.open("wb") as dst:
                    shutil.copyfileobj(src,dst)
                verify(companion)
        else:
            raise ValueError(f"Unexpected native architecture: {apk.name}")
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
    label = "Beta de desenvolvimento" if "-beta" in version else "Versão estável"
    (out/"release-notes.md").write_text(f"# Wavefold {version}\n\n{label}. Player musical local para Android.\n\n- APK universal e variantes por arquitetura.\n- Assinatura e integridade verificadas pelo pipeline.\n- Consulte o histórico de commits e o código-fonte desta tag para detalhes.\n")
if __name__ == "__main__":
    main()
