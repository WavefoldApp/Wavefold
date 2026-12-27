"""Loopback-only SOCKS fixture for the real mailbox HTTP handler.
This is not Tor and never connects to another address. Never use in production.
Pass a local test command to receive WAVEFOLD_SOCKS_TEST_PORT.
"""
import contextlib
import os
import socketserver
import subprocess
import sys
import threading

from relay import Handler, Mailbox

HOST = ("a" * 56 + ".onion").encode()


def read_n(sock, n):
    value = b""
    while len(value) < n:
        part = sock.recv(n - len(value))
        if not part:
            raise EOFError
        value += part
    return value


class SocksFixture(socketserver.BaseRequestHandler):
    def handle(self):
        sock = self.request
        sock.settimeout(5)
        with contextlib.suppress(EOFError, OSError):
            version, count = read_n(sock, 2)
            if version != 5 or count < 1 or 0 not in read_n(sock, count):
                return
            sock.sendall(b"\x05\x00")
            if read_n(sock, 4) != b"\x05\x01\x00\x03":
                return
            if read_n(sock, read_n(sock, 1)[0]) != HOST or read_n(sock, 2) != b"\x00\x50":
                return
            sock.sendall(b"\x05\x00\x00\x01\x7f\x00\x00\x01\x00\x50")
            Handler(sock, self.client_address, self.server)


class FixtureServer(socketserver.ThreadingTCPServer):
    daemon_threads = True


def main(command):
    if not command:
        raise SystemExit("Provide a test command")
    with FixtureServer(("127.0.0.1", 0), SocksFixture) as socks:
        socks.mailbox = Mailbox(capacity=150)
        threading.Thread(target=socks.serve_forever, daemon=True).start()
        try:
            env = dict(os.environ, WAVEFOLD_SOCKS_TEST_PORT=str(socks.server_address[1]))
            subprocess.run(command, env=env, timeout=40, check=True)
        finally:
            socks.shutdown()


if __name__ == "__main__":
    main(sys.argv[1:])
