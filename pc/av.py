#!/usr/bin/env python3
import getpass
import hashlib
import hmac
import json
import os
import socket
import subprocess
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

OPPSETT = Path(os.environ.get("AV_OPPSETT", "/etc/pc-av"))
PORT = int(os.environ.get("AV_PORT", "7777"))
PROV = os.environ.get("AV_PROV") == "1"
SALT = b"arnee-pc-av"
brukt = {}


def nokkel_fra(passord):
    return hashlib.pbkdf2_hmac("sha256", passord.encode(), SALT, 200_000, 32)


def oppsett(passord=None):
    if passord is None:
        passord = getpass.getpass("Passord: ")
        if passord != getpass.getpass("En gang til: "):
            sys.exit("Passordene var ikke like.")
    if len(passord) < 6:
        sys.exit("Passordet må ha minst seks tegn.")
    OPPSETT.mkdir(parents=True, exist_ok=True)
    fil = OPPSETT / "nokkel"
    fil.write_text(nokkel_fra(passord).hex())
    fil.chmod(0o600)
    print(f"Lagret. Bruk samme passord i appen, og adressen {socket.gethostname()}:{PORT} eller PC-ens IP med :{PORT}.")


def gyldig(nokkel, tid, signatur):
    na = time.time()
    if abs(na - tid) > 60 or tid in brukt:
        return False
    riktig = hmac.new(nokkel, f"av:{tid}".encode(), hashlib.sha256).hexdigest()
    if not hmac.compare_digest(riktig, signatur):
        return False
    for t in [t for t, nar in brukt.items() if na - nar > 120]:
        del brukt[t]
    brukt[tid] = na
    return True


class Svar(BaseHTTPRequestHandler):
    def svar(self, kode, innhold):
        data = json.dumps(innhold).encode()
        self.send_response(kode)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/status":
            return self.svar(200, {"navn": socket.gethostname()})
        self.svar(404, {})

    def do_POST(self):
        if self.path != "/av":
            return self.svar(404, {})
        try:
            kropp = json.loads(self.rfile.read(min(int(self.headers.get("Content-Length", 0)), 1000)))
            tid = int(kropp["tid"])
            signatur = str(kropp["signatur"])
        except Exception:
            return self.svar(400, {"feil": "Ugyldig forespørsel"})
        nokkel = bytes.fromhex((OPPSETT / "nokkel").read_text().strip())
        if not gyldig(nokkel, tid, signatur):
            print(f"avvist fra {self.client_address[0]}", flush=True)
            return self.svar(403, {"feil": "Feil passord, eller klokka på telefonen går feil"})
        print(f"slår av, bedt om fra {self.client_address[0]}", flush=True)
        self.svar(200, {"ok": True})
        if not PROV:
            subprocess.Popen(["systemctl", "poweroff"])

    def log_message(self, *a):
        pass


def main():
    if len(sys.argv) > 1 and sys.argv[1] == "oppsett":
        return oppsett(sys.argv[2] if len(sys.argv) > 2 else None)
    if not (OPPSETT / "nokkel").exists():
        sys.exit("Mangler passord. Kjør: av.py oppsett")
    print(f"Lytter på port {PORT}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Svar).serve_forever()


if __name__ == "__main__":
    main()
