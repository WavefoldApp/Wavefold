import unittest
from unittest.mock import patch
import rotate_gradle_cache as rotation

PREFIX = "wavefold-gradle-v1-Linux-X64-jdk17-"
DEV = "refs/heads/dev"
MAIN = "refs/heads/main"
NEW = PREFIX + "a" * 64 + "-333-1"
OLD = PREFIX + "a" * 64 + "-222-1"
OBSOLETE_WRAPPER = PREFIX + "b" * 64 + "-111-1"

def entry(id, key=NEW, ref=DEV, day=2, size=1024):
    return dict(id=id, key=key, ref=ref, size_in_bytes=size,
                created_at=f"2026-12-{day:02d}T00:00:00Z")

class RotationTests(unittest.TestCase):
    def test_new_cache_replaces_only_older_same_branch_family(self):
        entries = [entry(3), entry(2, OLD, day=1), entry(1, OBSOLETE_WRAPPER, day=1),
                   entry(8, OLD, MAIN, day=1), entry(9, "gradle-home-v1|other", day=1),
                   entry(10, OLD, "refs/tags/v2.0.0-beta", day=1), entry(11, OLD, day=3)]
        self.assertEqual(rotation.rotation_plan(entries, DEV, NEW), (3, [1, 2]))

    def test_jdk_generations_are_isolated(self):
        new21 = NEW.replace("-jdk17-", "-jdk21-")
        old21 = OLD.replace("-jdk17-", "-jdk21-")
        entries = [entry(3, new21), entry(2, old21, day=1), entry(1, OLD, day=1)]
        self.assertEqual(rotation.rotation_plan(entries, DEV, new21), (3, [2]))

    def test_never_prune_before_successful_new_upload(self):
        self.assertEqual(rotation.rotation_plan([entry(2, OLD, day=1)], DEV, NEW), (None, []))
        self.assertEqual(rotation.rotation_plan([entry(2, OLD, day=1), entry(3, size=0)], DEV, NEW), (None, []))

    def test_no_cross_branch_or_untrusted_key(self):
        self.assertEqual(rotation.rotation_plan([entry(3), entry(2, OLD, day=1)], "refs/pull/1/merge", NEW), (None, []))
        self.assertEqual(rotation.rotation_plan([entry(3)], DEV, "other"), (None, []))
        self.assertEqual(rotation.rotation_plan([entry(3, ref=MAIN), entry(2, OLD, day=1)], DEV, NEW), (None, []))

    def test_nonexistent_new_cache_never_calls_delete(self):
        with patch.dict("os.environ", {"GITHUB_REPOSITORY": rotation.REPO, "GITHUB_REF": DEV,
                                      "GITHUB_EVENT_NAME": "push", "CACHE_KEY": NEW, "GH_TOKEN": "fake"}):
            with patch.object(rotation, "list_caches", return_value=[entry(2, OLD, day=1)]), \
                 patch.object(rotation.time, "sleep"), patch.object(rotation, "request") as api:
                rotation.main()
                api.assert_not_called()

    def test_confirmed_current_cache_deletes_only_selected_id(self):
        with patch.dict("os.environ", {"GITHUB_REPOSITORY": rotation.REPO, "GITHUB_REF": DEV,
                                      "GITHUB_EVENT_NAME": "push", "CACHE_KEY": NEW, "GH_TOKEN": "fake"}):
            with patch.object(rotation, "list_caches", return_value=[entry(3), entry(2, OLD, day=1)]), \
                 patch.object(rotation, "request") as api:
                rotation.main()
                api.assert_called_once_with("/actions/caches/2", "fake", "DELETE")

    def test_pr_does_not_even_list_caches(self):
        with patch.dict("os.environ", {"GITHUB_REPOSITORY": rotation.REPO, "GITHUB_REF": DEV,
                                      "GITHUB_EVENT_NAME": "pull_request", "CACHE_KEY": NEW, "GH_TOKEN": "fake"}):
            with patch.object(rotation, "list_caches") as listing:
                rotation.main()
                listing.assert_not_called()

    def test_published_tag_cleanup_is_limited_to_same_run_and_ref(self):
        tag = "refs/tags/v2.0.1-beta"
        entries = [entry(3, NEW, tag), entry(4, NEW.replace("-333-1", "-333-2"), tag),
                   entry(5, OLD, tag), entry(6, NEW, DEV),
                   entry(7, NEW, "refs/tags/v2.0.0-beta"),
                   entry(8, NEW.replace("a" * 64, "b" * 64), tag)]
        self.assertEqual(rotation.tag_cleanup_plan(entries, tag, NEW, "333"), [3, 4])
        self.assertEqual(rotation.tag_cleanup_plan(entries, DEV, NEW, "333"), [])
        self.assertEqual(rotation.tag_cleanup_plan(entries, tag, NEW, "222"), [])

    def test_tag_cleanup_does_not_delete_branch_caches(self):
        tag = "refs/tags/v2.0.1-beta"
        with patch.dict("os.environ", {"GITHUB_REPOSITORY": rotation.REPO, "GITHUB_REF": tag,
                                      "GITHUB_EVENT_NAME": "push", "CACHE_KEY": NEW, "GH_TOKEN": "fake",
                                      "GITHUB_RUN_ID": "333", "CACHE_CLEANUP_MODE": "published-tag"}):
            with patch.object(rotation, "list_caches", return_value=[entry(3, NEW, tag), entry(4, NEW, DEV)]), \
                 patch.object(rotation, "request") as api:
                rotation.main()
                api.assert_called_once_with("/actions/caches/3", "fake", "DELETE")
