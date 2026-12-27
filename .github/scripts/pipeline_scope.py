"""Select the full Wavefold pipeline, or a tightly scoped legacy-main CI migration.

The old default branch still contains BitChord 1.12, not Wavefold. Allow only
the infrastructure files required for its migration. Unknown identities and
application changes must never get a green configuration-only check.
"""
import argparse
import re
import subprocess
from pathlib import Path

ALLOWED_BOOTSTRAP = frozenset({
    ".github/dependabot.yml", ".github/workflows/pipeline.yml", ".github/FUNDING.yml",
    ".github/scripts/pipeline_scope.py", ".github/scripts/test_pipeline_scope.py",
    ".github/scripts/test_dependabot.py",
    ".github/scripts/VerifyReleaseCertificate.java", ".github/scripts/check_release_gradle.sh",
    ".github/scripts/check_release_sdk.py", ".github/scripts/package_release.py",
    ".github/scripts/release_channel.py", ".github/scripts/rotate_gradle_cache.py",
    ".github/scripts/run_wiring_tests.py", ".github/scripts/setup_android_cli.sh",
    ".github/scripts/test_package_release.py", ".github/scripts/test_pipeline_speed.py",
    ".github/scripts/test_release_channel.py", ".github/scripts/test_repository_policy.py",
    ".github/scripts/test_rotate_gradle_cache.py", ".github/scripts/contributors_svg.py",
    "docs/en/PIPELINE.md", "docs/pt-BR/PIPELINE.md",
    ".github/workflows/android.yml", ".github/workflows/check.yml",
    ".github/workflows/close-issue.yml", ".github/workflows/contributors-image.yml",
    ".github/workflows/deploy-backend.yml", ".github/workflows/tv.yml",
    ".github/workflows/update-contributors.yml",
})


def mode_for(app: str, event: str, ref: str, base_ref: str, changed: set[str],
             funding_present: bool = False) -> str:
    if re.search(r'(?m)^\s*applicationId\s*=\s*"app\.wavefold\.player"\s*$', app):
        return "full"
    legacy = re.search(r'(?m)^\s*applicationId\s*=\s*"com\.music\.bitchord"\s*$', app)
    main = ((event == "pull_request" and base_ref == "main")
            or (event == "push" and ref == "refs/heads/main"))
    # The inherited sponsor link may be removed, never redirected to an
    # unverified payment destination by a configuration-only change.
    if ".github/FUNDING.yml" in changed and funding_present:
        raise ValueError("Legacy-main funding change must remove the inherited file")
    if legacy and main and changed and changed <= ALLOWED_BOOTSTRAP:
        return "legacy-config"
    raise ValueError("Full Wavefold source required; only listed CI files may change on legacy main.")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--event", required=True)
    p.add_argument("--ref", required=True)
    p.add_argument("--base-ref", default="")
    p.add_argument("--base-sha", default="")
    a = p.parse_args()
    app = Path("app/build.gradle.kts").read_text()
    # Full builds don't need history for scope selection.
    if re.search(r'(?m)^\s*applicationId\s*=\s*"app\.wavefold\.player"\s*$', app):
        print("full")
        return
    if not re.fullmatch(r"[0-9a-f]{40}", a.base_sha) or a.base_sha == "0" * 40:
        raise ValueError("Missing valid base commit for configuration-only migration")
    changed = set(subprocess.check_output(
        ["git", "diff", "--name-only", "--no-renames", "-z", a.base_sha, "HEAD"]
    ).decode().rstrip("\0").split("\0"))
    print(mode_for(app, a.event, a.ref, a.base_ref, changed,
                   funding_present=Path(".github/FUNDING.yml").exists()))


if __name__ == "__main__":
    main()
