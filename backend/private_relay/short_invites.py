"""Experimental rendezvous aliases, NOT authentication or room admission.

Relay knows alias mapping; never trust resolved host fingerprint without
independent confirmation. No profile, track, IP or mailbox capabilities stored.
Global rate limits deliberately do not identify Tor clients. Distributed abuse
and relay compromise still require out-of-band host/guest key verification.
"""
import hmac
import re
import secrets
import threading
import time

ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
CODE = re.compile(r"[0-9A-HJKMNP-TV-Z]{4}-[0-9A-HJKMNP-TV-Z]{4}", re.ASCII)
INVITE = re.compile(r"wavefold-private\.v1\.[A-Za-z0-9_-]{22}\.[A-Za-z0-9_-]{43}", re.ASCII)
CAPABILITY = re.compile(r"[A-Za-z0-9_-]{43}", re.ASCII)
TTL = 300

def new_code():
    raw = "".join(secrets.choice(ALPHABET) for _ in range(8))
    return raw[:4] + "-" + raw[4:]

class ShortInvites:
    def __init__(self, clock=time.monotonic, capacity=128, lookup_rate=5, lookup_burst=20):
        if capacity <= 0 or lookup_rate <= 0 or lookup_burst <= 0:
            raise ValueError("Invalid rendezvous limits")
        self.clock, self.capacity = clock, capacity
        self.rate, self.burst = lookup_rate, lookup_burst
        self.tokens, self.last = float(lookup_burst), clock()
        self.entries = {}
        # Keep recently issued aliases out of circulation for a bounded window.
        self.recent = {}
        self.recent_cap = capacity * 20
        self.recent_ttl = 3600
        self.lock = threading.Lock()

    def _prune(self, now):
        for code, entry in list(self.entries.items()):
            if now >= entry[2]:
                del self.entries[code]
        for code, until in list(self.recent.items()):
            if now >= until:
                del self.recent[code]

    def sweep(self):
        with self.lock:
            self._prune(self.clock())

    def create(self, invite):
        if not isinstance(invite, str) or not INVITE.fullmatch(invite):
            return 400, {}
        with self.lock:
            now = self.clock()
            self._prune(now)
            if len(self.entries) >= self.capacity or len(self.recent) >= self.recent_cap:
                return 503, {}
            # No simultaneous collisions; bounded retry if RNG/capacity misbehaves.
            for _ in range(32):
                code = new_code()
                if code not in self.recent:
                    break
            else:
                return 503, {}
            owner = secrets.token_urlsafe(32)
            self.entries[code] = (invite, owner, now + TTL)
            self.recent[code] = now + self.recent_ttl
            return 201, {"code": code, "owner": owner, "expiresIn": TTL}

    def resolve(self, code):
        with self.lock:
            now = self.clock()
            self._prune(now)
            self.tokens = min(self.burst, self.tokens + max(0, now-self.last)*self.rate)
            self.last = now
            if self.tokens < 1:
                return 429, {}
            self.tokens -= 1  # All lookups, including invalid formats and successes.
            if not isinstance(code, str) or not CODE.fullmatch(code):
                return 404, {}
            entry = self.entries.get(code)
            # Lookup cannot invalidate an invite: an unverified attacker could
            # otherwise deny entry by racing the legitimate guest.
            return (200, {"invite": entry[0]}) if entry else (404, {})

    def revoke(self, code, owner):
        with self.lock:
            self._prune(self.clock())
            if not isinstance(code, str) or not isinstance(owner, str) or not CAPABILITY.fullmatch(owner):
                return 404, {}
            entry = self.entries.get(code)
            if not entry or not hmac.compare_digest(owner, entry[1]):
                return 404, {}
            del self.entries[code]
            return 204, {}
