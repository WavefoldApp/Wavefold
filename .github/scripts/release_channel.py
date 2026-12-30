"""Validate release tag and its branch without accessing secrets."""
import re
import subprocess
import sys
from pathlib import Path

def channel(tag, version):
    match = re.fullmatch(r"v(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-(beta(?:\.[1-9]\d*)?|redesign\.[1-9]\d*))?", tag)
    if not match:
        raise ValueError("Expected vMAJOR.MINOR.PATCH or vMAJOR.MINOR.PATCH-beta[.N] or vMAJOR.MINOR.PATCH-redesign.N")
    if ".".join(match.groups()[:3]) != version:
        raise ValueError("Tag does not match app versionName")
    suffix = match.group(4) or ""
    return ("re-design" if suffix.startswith("redesign.") else "dev" if suffix else "main", suffix)

def main():
    text = Path("build.gradle.kts").read_text()
    version = re.search(r'extra\["wavefoldVersionName"\]\s*=\s*"([^"]+)"', text).group(1)
    branch, suffix = channel(sys.argv[1], version)
    subprocess.run(["git", "merge-base", "--is-ancestor", "HEAD", f"refs/remotes/origin/{branch}"], check=True)
    print(f"branch={branch}\nsuffix={suffix}\nversion={version}\nprerelease={'true' if suffix else 'false'}")

if __name__ == "__main__":
    main()
