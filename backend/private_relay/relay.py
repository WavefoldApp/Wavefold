"""Experimental opaque mailbox. No TCP listener or access logs."""
import argparse
import base64
import collections
import hmac
import http.server
import json
import os
import re
import secrets
import socketserver
import stat
import threading
import time

from short_invites import ShortInvites

LIMIT = 32 * 1024
KEEP = 32
DEFAULT_CAPACITY = 64
TTL = 3 * 60 * 60
IDLE = 15 * 60
ROOM = re.compile(r"/v1/rooms/([A-Za-z0-9_-]{22})(?:/(events))?")
TOKEN = re.compile(r"[A-Za-z0-9_-]{43}")

class Mailbox:
    def __init__(self, clock=time.monotonic, capacity=DEFAULT_CAPACITY):
        if not isinstance(capacity, int) or capacity <= 0:
            raise ValueError("Mailbox capacity must be positive")
        self.capacity = capacity
        self.clock = clock
        self.rooms = {}
        self.lock = threading.Lock()
        self.invites = ShortInvites(clock=clock, capacity=capacity*2)

    def prune(self, now):
        for ident, room in list(self.rooms.items()):
            if now >= min(room["expires"], room["idle"]):
                del self.rooms[ident]

    def sweep(self):
        with self.lock:
            self.prune(self.clock())
        self.invites.sweep()

    def create(self):
        with self.lock:
            now = self.clock()
            self.prune(now)
            if len(self.rooms) >= self.capacity:
                return None
            ident = secrets.token_urlsafe(16)
            host, reader = secrets.token_urlsafe(32), secrets.token_urlsafe(32)
            self.rooms[ident] = dict(host=host, reader=reader, expires=now+TTL,
                idle=now+IDLE, last=float("-inf"), seq=0,
                events=collections.deque(maxlen=KEEP))
            return dict(room=ident, writer=host, reader=reader)

    def access(self, ident, token, op, cursor=0, payload=b""):
        with self.lock:
            now = self.clock()
            self.prune(now)
            room = self.rooms.get(ident)
            if room is None or not TOKEN.fullmatch(token):
                return 404, {}
            write = hmac.compare_digest(token, room["host"])
            read = hmac.compare_digest(token, room["reader"])
            if not (write or (op == "read" and read)):
                return 404, {}
            if op == "delete":
                del self.rooms[ident]
                return 204, {}
            if op == "write":
                if not 40 <= len(payload) <= LIMIT:
                    return 400, {}
                if now - room["last"] < 0.1:
                    return 429, {}
                room["last"] = now
                room["idle"] = now + IDLE
                room["seq"] += 1
                room["events"].append((room["seq"], payload))
                return 201, {"sequence": room["seq"]}
            if cursor > room["seq"]:
                return 409, {}
            events = room["events"]
            # Full encrypted snapshots; after a gap, jump to the newest one.
            if events and cursor + 1 < events[0][0]:
                events = [events[-1]]
            return 200, {"events": [
                {"sequence": k, "data": base64.urlsafe_b64encode(v).decode("ascii")}
                for k, v in events if k > cursor
            ]}

class Handler(http.server.BaseHTTPRequestHandler):
    server_version = "Wavefold"
    sys_version = ""
    timeout = 8

    def log_message(self, *args):
        pass

    def send_error(self, code, message=None, explain=None):
        self.reply(code, {})

    def reply(self, code, data):
        body = b"" if code == 204 else json.dumps(data, separators=(",", ":")).encode()
        self.send_response(code)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Type", "application/json")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if body and self.command != "HEAD":
            self.wfile.write(body)

    def do_POST(self):
        self.dispatch("write")

    def do_GET(self):
        self.dispatch("read")

    def do_DELETE(self):
        self.dispatch("delete")

    def dispatch(self, op):
        if self.headers.get("Origin") or self.headers.get("Transfer-Encoding"):
            return self.reply(400, {})
        lengths = self.headers.get_all("Content-Length", [])
        if len(lengths) > 1 or (lengths and not re.fullmatch(r"[0-9]{1,5}", lengths[0])):
            return self.reply(400, {})
        size = int(lengths[0]) if lengths else 0
        # Private rendezvous only. No listing, no profile or mailbox capability.
        # POST keeps the code out of URL logs. These routes are NOT authenticated
        # admission; the app must independently verify both peers before approval.
        if self.path in ("/v1/invites", "/v1/invites/resolve", "/v1/invites/revoke"):
            if op != "write" or self.headers.get("Content-Type") != "application/octet-stream":
                return self.reply(404, {})
            if not 1 <= size <= 128:
                return self.reply(400, {})
            raw = self.rfile.read(size)
            try:
                value = raw.decode("ascii")
            except UnicodeDecodeError:
                return self.reply(400, {})
            if len(raw) != size:
                return self.reply(400, {})
            directory = self.server.mailbox.invites
            if self.path == "/v1/invites":
                return self.reply(*directory.create(value))
            if self.path == "/v1/invites/resolve":
                return self.reply(*directory.resolve(value))
            auth = self.headers.get_all("Authorization", [])
            if len(auth) != 1 or not auth[0].startswith("Bearer "):
                return self.reply(404, {})
            return self.reply(*directory.revoke(value, auth[0][7:]))
        if self.path == "/v1/rooms" and op == "write" and not size:
            room = self.server.mailbox.create()
            return self.reply(201 if room else 503, room or {})
        base, sep, query = self.path.partition("?")
        match = ROOM.fullmatch(base)
        if not match or bool(match[2]) != (op != "delete"):
            return self.reply(404, {})
        credential = self.headers.get_all("Authorization", [])
        if len(credential) != 1 or not credential[0].startswith("Bearer "):
            return self.reply(404, {})
        cursor = 0
        if sep:
            if op != "read" or not re.fullmatch(r"after=[0-9]{1,12}", query):
                return self.reply(400, {})
            cursor = int(query[6:])
        payload = b""
        if op == "write":
            if self.headers.get("Content-Type") != "application/octet-stream":
                return self.reply(415, {})
            if not 40 <= size <= LIMIT:
                return self.reply(413, {})
            payload = self.rfile.read(size)
            if len(payload) != size:
                return self.reply(400, {})
        elif size:
            return self.reply(400, {})
        code, data = self.server.mailbox.access(match[1], credential[0][7:], op, cursor, payload)
        self.reply(code, data)

class UnixRelay(socketserver.ThreadingMixIn, socketserver.UnixStreamServer):
    daemon_threads = True
    request_queue_size = 16
    slots = threading.BoundedSemaphore(16)

    def __init__(self, path, capacity=DEFAULT_CAPACITY):
        self.mailbox = Mailbox(capacity=capacity)
        super().__init__(path, Handler)

    def process_request(self, request, client_address):
        if not self.slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request, client_address)
        except BaseException:
            self.slots.release()
            raise

    def process_request_thread(self, request, client_address):
        try:
            super().process_request_thread(request, client_address)
        finally:
            self.slots.release()

    def service_actions(self):
        self.mailbox.sweep()

    def handle_error(self, request, client_address):
        # No client data, IDs, or request paths in service diagnostics.
        pass

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--socket", required=True)
    parser.add_argument("--capacity", type=int, default=DEFAULT_CAPACITY, help="Mailbox capacity for this relay node")
    args = parser.parse_args()
    if args.capacity <= 0:
        parser.error("capacity must be positive")
    parent = os.path.dirname(os.path.abspath(args.socket))
    mode = os.stat(parent).st_mode
    if mode & (stat.S_IWGRP | stat.S_IWOTH):
        parser.error("socket directory must not allow group or world writes")
    os.umask(0o117)  # 0660; use a dedicated parent directory/group shared with Tor only.
    with UnixRelay(args.socket, capacity=args.capacity) as relay:
        try:
            relay.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            os.unlink(args.socket)
