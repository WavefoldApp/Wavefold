"""Run current source wiring guards, grouped outside Gradle for fast feedback."""
import os
from pathlib import Path
import subprocess
import sys
ROOT=Path(__file__).resolve().parents[2]
GROUPS={
    "library":("artist-tests","audit-tests","collection-tests","conversion-tests","cover-tests","diary-tests","discography-tests","import-tests","metadata-tests","queue-tests","smart-tests"),
    "interface":("anniversary-tests","local-ui-tests","home-tests","localization-tests","lockscreen-tests","menu-tests","nav-tests","player-icon-tests","profile-tests","replay-tests","settings-tests","settings167-tests","shortcut-tests"),
    "privacy":("cleanup-tests","explicit-tests","no-party-tests","retired-services-tests"),
}
def main(group):
    paths=[p for category in GROUPS[group] for p in sorted((ROOT/"tools"/("wavefold-"+category)).glob("check*.py")) if p.name!="check-sqlite-index.py"]
    if not paths: raise RuntimeError("No tests selected")
    failures=[]
    for p in paths:
        print(f"::group::{p.relative_to(ROOT)}",flush=True)
        result=subprocess.run([sys.executable,str(p)],cwd=ROOT,env={**os.environ,"PYTHONDONTWRITEBYTECODE":"1"})
        print("::endgroup::",flush=True)
        if result.returncode: failures.append(str(p.relative_to(ROOT)))
    print(f"{len(paths)-len(failures)}/{len(paths)} source checks passed in {group}")
    if failures: raise SystemExit("Failed: "+", ".join(failures))
if __name__=="__main__": main(sys.argv[1])
