"""Local transport tests. AES-GCM is a fixture, not the app's group protocol."""
import base64
import io
import json
import os
from types import SimpleNamespace
import unittest

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from relay import Handler, IDLE, KEEP, LIMIT, Mailbox

class RequestBytes:
    def __init__(self, payload):
        self.input = io.BytesIO(payload)
        self.output = io.BytesIO()

    def settimeout(self, seconds):
        pass

    def makefile(self, mode, buffer):
        return self.input

    def sendall(self, payload):
        self.output.write(payload)

class RelayTest(unittest.TestCase):
    def setUp(self):
        self.relay = SimpleNamespace(mailbox=Mailbox())

    def req(self, method, path, bearer=None, body=None, origin=None):
        headers = ["Host: localhost"]
        if bearer:
            headers.append("Authorization: Bearer " + bearer)
        if origin:
            headers.append("Origin: " + origin)
        if body is not None:
            headers.extend(["Content-Type: application/octet-stream", "Content-Length: " + str(len(body))])
        payload = (f"{method} {path} HTTP/1.0\r\n" + "\r\n".join(headers) + "\r\n\r\n").encode()
        request = RequestBytes(payload + (body or b""))
        Handler(request, (), self.relay)
        head, _, data = request.output.getvalue().partition(b"\r\n\r\n")
        self.assertIn(b"Cache-Control: no-store", head)
        return int(head.split(b" ", 2)[1]), json.loads(data) if data else {}

    def create(self):
        code, room = self.req("POST", "/v1/rooms")
        self.assertEqual(code, 201)
        return room, "/v1/rooms/" + room["room"]

    def test_endpoints_keep_fixture_plaintext_and_photo_off_relay(self):
        room, path = self.create()
        key = AESGCM.generate_key(bit_length=256)
        sender, recipient = AESGCM(key), AESGCM(key)
        aad = room["room"].encode()
        plain = b'{"nickname":"Cravo","photo":"sample image bytes","track":"Sample Track"}'
        nonce = os.urandom(12)
        packet = nonce + sender.encrypt(nonce, plain, aad)
        self.assertEqual(self.req("POST", path+"/events", room["writer"], packet)[0], 201)
        self.assertEqual(list(self.relay.mailbox.rooms[room["room"]]["events"]), [(1, packet)])
        code, output = self.req("GET", path+"/events?after=0", room["reader"])
        self.assertEqual(code, 200)
        self.assertNotIn("photo", str(output))
        received = base64.urlsafe_b64decode(output["events"][0]["data"])
        self.assertEqual(recipient.decrypt(received[:12], received[12:], aad), plain)
        with self.assertRaises(InvalidTag):
            recipient.decrypt(received[:12], received[12:] + b"!", aad)
        with self.assertRaises(InvalidTag):
            AESGCM(AESGCM.generate_key(bit_length=256)).decrypt(received[:12], received[12:], aad)
        self.assertEqual(self.req("GET", path+"/events?after=1", room["reader"]), (200, {"events":[]}))
        self.assertEqual(self.req("GET", path+"/events?after=2", room["reader"])[0], 409)

    def test_no_public_preview_or_access_without_valid_capability(self):
        room, path = self.create()
        other, _ = self.create()
        self.assertEqual(self.req("GET", path)[0], 404)
        self.assertEqual(self.req("GET", path+"/events")[0], 404)
        self.assertEqual(self.req("GET", path+"/events", other["reader"])[0], 404)
        self.assertEqual(self.req("POST", path+"/events", room["reader"], b"x" * 64)[0], 404)
        self.assertEqual(self.req("DELETE", path, room["reader"])[0], 404)
        self.assertEqual(self.req("GET", path+"/events", room["reader"], origin="https://example.invalid")[0], 400)
        self.assertEqual(self.req("DELETE", path, room["writer"])[0], 204)
        self.assertEqual(self.req("GET", path+"/events", room["reader"])[0], 404)

    def test_short_code_endpoint_is_rendezvous_only(self):
        invitation = "wavefold-private.v1." + "A"*22 + "." + "B"*43
        status, offer = self.req("POST", "/v1/invites", body=invitation.encode())
        self.assertEqual(status, 201)
        alias = offer["code"].encode()
        status, found = self.req("POST", "/v1/invites/resolve", body=alias)
        self.assertEqual((status, found), (200, {"invite": invitation}))
        self.assertNotIn("owner", found)
        self.assertNotIn("room", found)
        self.assertEqual(self.req("GET", "/v1/invites")[0], 404)
        self.assertEqual(self.req("POST", "/v1/invites/revoke", "A"*43, alias)[0], 404)
        self.assertEqual(self.req("POST", "/v1/invites/revoke", offer["owner"], alias)[0], 204)
        self.assertEqual(self.req("POST", "/v1/invites/resolve", body=alias)[0], 404)
        self.assertEqual(self.req("POST", "/v1/invites", body=invitation.encode(), origin="https://invalid.example")[0], 400)

    def test_bounds_and_bad_body(self):
        room, path = self.create()
        for body in (b"x", b"x" * (LIMIT + 1)):
            self.assertEqual(self.req("POST", path+"/events", room["writer"], body)[0], 413)
        self.assertEqual(self.req("POST", path+"/events", room["writer"], b"x" * LIMIT)[0], 201)
        self.assertEqual(self.req("POST", path+"/events", room["writer"], b"x" * 128)[0], 429)

    def test_configurable_node_capacity_releases_on_delete(self):
        box = Mailbox(capacity=100)
        keys = [box.create() for _ in range(100)]
        self.assertTrue(all(keys))
        self.assertIsNone(box.create())
        room = keys[0]
        self.assertEqual(box.access(room["room"], room["writer"], "delete")[0], 204)
        self.assertIsNotNone(box.create())

    def test_expiration_and_recovery(self):
        now = [0]
        box = Mailbox(clock=lambda: now[0])
        keys = box.create()
        ident, writer, reader = keys["room"], keys["writer"], keys["reader"]
        for i in range(KEEP+5):
            now[0] = i
            self.assertEqual(box.access(ident, writer, "write", payload=b"x"*64)[0], 201)
        self.assertEqual(len(box.rooms[ident]["events"]), KEEP)
        self.assertEqual(box.access(ident, reader, "read")[1]["events"][0]["sequence"], KEEP+5)
        now[0] += IDLE + 1
        box.sweep()
        self.assertNotIn(ident, box.rooms)

if __name__ == "__main__":
    unittest.main()
