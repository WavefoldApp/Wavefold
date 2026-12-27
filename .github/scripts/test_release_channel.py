import unittest
from release_channel import channel

class ReleaseChannel(unittest.TestCase):
    def test_channels(self):
        self.assertEqual(channel("v2.0.0","2.0.0"),("main",""))
        self.assertEqual(channel("v2.0.0-beta","2.0.0"),("dev","beta"))
        self.assertEqual(channel("v2.0.0-beta.12","2.0.0"),("dev","beta.12"))
    def test_invalid(self):
        for tag in ("v2.0.1", "v2.0", "v2.0.0-beta.0", "v2.0.0-beta1", "v2.0.0;echo", "v02.0.0", "v2.0.0-rc.1"):
            with self.subTest(tag=tag),self.assertRaises(ValueError):
                channel(tag,"2.0.0")
