"""Rotate only confirmed Wavefold Gradle caches on trusted branch pushes."""
import datetime as dt
import json
import os
import re
import time
import urllib.parse
import urllib.request
import urllib.error

REPO = "WavefoldApp/Wavefold"
BRANCHES = {"refs/heads/dev", "refs/heads/main"}
TAG = re.compile(r"refs/tags/v[0-9]+\.[0-9]+\.[0-9]+(?:-beta(?:\.[0-9]+)?)?")
KEY = re.compile(r"(wavefold-gradle-v1-(?:Linux|Windows|macOS)-(?:X64|ARM64)-jdk(?:17|21)-)[a-f0-9]{64}-[0-9]+-[0-9]+")

def timestamp(value):
    when = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    if when.tzinfo is None:
        raise ValueError("Missing timezone")
    return when

def rotation_plan(entries, ref, current_key):
    match = KEY.fullmatch(current_key)
    if ref not in BRANCHES or not match:
        return None, []
    family = match.group(1)
    scoped = []
    for entry in entries:
        key = entry.get("key", "")
        if (entry.get("ref") == ref and KEY.fullmatch(key)
                and key.startswith(family) and isinstance(entry.get("id"), int)
                and isinstance(entry.get("size_in_bytes"), int)
                and entry["size_in_bytes"] > 0):
            try:
                created = timestamp(entry["created_at"])
            except (KeyError, TypeError, ValueError, AttributeError):
                continue
            scoped.append((entry, created))
    current = [(entry, created) for entry, created in scoped if entry["key"] == current_key]
    if not current:
        return None, []
    newest, created = max(current, key=lambda item: item[1])
    expired = [entry["id"] for entry, when in scoped
               if entry["key"] != current_key and when < created]
    return newest["id"], sorted(set(expired))

def tag_cleanup_plan(entries, ref, current_key, run_id):
    """Only the published tag's own validation caches from this run, including retries."""
    if not TAG.fullmatch(ref) or not KEY.fullmatch(current_key) or not re.fullmatch(r"[0-9]+", run_id):
        return []
    prefix = current_key.rsplit("-", 2)[0]
    if current_key.rsplit("-", 2)[-2] != run_id:
        return []
    return sorted({entry["id"] for entry in entries
                   if entry.get("ref") == ref and isinstance(entry.get("id"), int)
                   and isinstance(entry.get("key"), str) and KEY.fullmatch(entry["key"])
                   and entry["key"].rsplit("-", 2)[0] == prefix
                   and entry["key"].rsplit("-", 2)[-2] == run_id})

def request(path, token, method="GET"):
    req = urllib.request.Request("https://api.github.com/repos/" + REPO + path,
        method=method, headers={"Accept": "application/vnd.github+json",
        "Authorization": "Bearer " + token, "X-GitHub-Api-Version": "2026-03-10",
        "User-Agent": "Wavefold-Cache-Rotation"})
    with urllib.request.urlopen(req, timeout=15) as response:
        return json.load(response) if method == "GET" else None

def list_caches(token, ref):
    entries = []
    for page in range(1, 51):
        query = urllib.parse.urlencode({"ref": ref, "per_page": 100, "page": page,
                                       "sort": "created_at", "direction": "desc"})
        result = request("/actions/caches?" + query, token)["actions_caches"]
        entries.extend(result)
        if len(result) < 100:
            return entries
    raise RuntimeError("Cache listing exceeded bounded pagination; refusing to prune")

def main():
    repo, ref, event = (os.getenv("GITHUB_REPOSITORY"), os.getenv("GITHUB_REF"),
                        os.getenv("GITHUB_EVENT_NAME"))
    key, token = os.getenv("CACHE_KEY", ""), os.getenv("GH_TOKEN", "")
    if repo != REPO or event != "push" or not KEY.fullmatch(key) or not token:
        print("Cache rotation skipped outside a trusted push.")
        return
    if os.getenv("CACHE_CLEANUP_MODE") == "published-tag":
        run_id = os.getenv("GITHUB_RUN_ID", "")
        if not TAG.fullmatch(ref or "") or not re.fullmatch(r"[0-9]+", run_id):
            print("Tag cache cleanup skipped outside its published tag.")
            return
        try:
            ids = tag_cleanup_plan(list_caches(token, ref), ref, key, run_id)
            for cache_id in ids:
                try:
                    request("/actions/caches/" + str(cache_id), token, "DELETE")
                except urllib.error.HTTPError as exc:
                    if exc.code != 404:
                        raise
            print(f"Retired {len(ids)} temporary caches of this published tag.")
        except (OSError, ValueError, KeyError, TypeError, RuntimeError):
            print("::warning::Tag cache cleanup unavailable; branch caches remain untouched.")
        return
    if ref not in BRANCHES:
        print("Cache rotation skipped outside a trusted branch push.")
        return
    try:
        for attempt in range(4):
            current, expired = rotation_plan(list_caches(token, ref), ref, key)
            if current is not None:
                break
            if attempt < 3:
                time.sleep(5)
        else:
            print("::warning::New cache not visible; previous generation retained.")
            return
        for cache_id in expired:
            try:
                request("/actions/caches/" + str(cache_id), token, "DELETE")
            except urllib.error.HTTPError as exc:
                if exc.code != 404:
                    raise
        print(f"Validated cache {current}; retired {len(expired)} older generations.")
    except (OSError, ValueError, KeyError, TypeError, RuntimeError):
        print("::warning::Cache rotation unavailable; remaining caches retained.")

if __name__ == "__main__":
    main()
