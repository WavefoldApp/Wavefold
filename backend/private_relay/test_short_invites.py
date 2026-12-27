import unittest
from unittest.mock import patch
from short_invites import ShortInvites, CODE

INVITE = "wavefold-private.v1." + "A"*22 + "." + "B"*43
OTHER = "wavefold-private.v1." + "C"*22 + "." + "D"*43

class ShortInviteTests(unittest.TestCase):
    def setUp(self):
        self.now = [0]
        self.box = ShortInvites(clock=lambda: self.now[0])

    def create(self, invite=INVITE):
        status, result = self.box.create(invite)
        self.assertEqual(status, 201)
        self.assertRegex(result["code"], CODE)
        self.assertEqual(result["expiresIn"], 300)
        return result

    def test_generated_unique_and_shape(self):
        codes = [self.create()["code"] for _ in range(100)]
        self.assertEqual(len(set(codes)), 100)
        self.assertTrue(all(len(c)==9 for c in codes))
        self.assertEqual(self.box.create("fake")[0], 400)

    def test_expiry_and_renewal(self):
        first = self.create()
        self.now[0] = 299
        self.assertEqual(self.box.resolve(first["code"]), (200, {"invite": INVITE}))
        self.now[0] = 300
        self.assertEqual(self.box.resolve(first["code"])[0], 404)
        second = self.create(OTHER)
        self.assertNotEqual(first["code"], second["code"])
        self.assertEqual(self.box.resolve(second["code"]), (200, {"invite": OTHER}))

    def test_only_host_can_consume_after_approval(self):
        first, other = self.create(), self.create(OTHER)
        self.assertEqual(self.box.revoke(first["code"], other["owner"])[0], 404)
        self.assertEqual(self.box.resolve(first["code"])[0], 200)
        self.assertEqual(self.box.resolve(first["code"])[0], 200)
        self.assertEqual(self.box.revoke(first["code"], first["owner"])[0], 204)
        self.assertEqual(self.box.resolve(first["code"])[0], 404)
        self.assertEqual(self.box.resolve(other["code"])[0], 200)

    def test_recent_alias_is_not_reissued_after_revoke_or_expiry(self):
        with patch("short_invites.new_code", return_value="AAAA-AAAA"):
            first = self.create()
            self.assertEqual(self.box.revoke(first["code"], first["owner"])[0], 204)
            self.assertEqual(self.box.create(OTHER)[0], 503)
            self.now[0] = 300
            self.assertEqual(self.box.create(OTHER)[0], 503)
            self.now[0] = 3600
            self.assertEqual(self.box.create(OTHER)[0], 201)

    def test_global_rate_limit_no_ip_tracking(self):
        for _ in range(20):
            self.assertEqual(self.box.resolve("AAAA-AAAA")[0], 404)
        self.assertEqual(self.box.resolve("AAAA-AAAA")[0], 429)
        self.now[0] += 1
        for _ in range(5):
            self.assertEqual(self.box.resolve("AAAA-AAAA")[0], 404)
        self.assertEqual(self.box.resolve("AAAA-AAAA")[0], 429)

    def test_collision_cannot_replace_active_invite(self):
        with patch("short_invites.new_code", return_value="AAAA-AAAA"):
            first=self.create()
            self.assertEqual(self.box.create(OTHER)[0],503)
            self.assertEqual(self.box.resolve(first["code"]),(200,{"invite": INVITE}))

if __name__ == "__main__":
    unittest.main()
