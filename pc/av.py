#!/usr/bin/env python3
import getpass
import hashlib
import hmac
import json
import os
import pwd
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


def okt():
    for mappe in sorted(Path("/run/user").glob("*/hypr/*"), key=lambda m: m.stat().st_mtime, reverse=True):
        uid = int(mappe.parts[3])
        return pwd.getpwuid(uid), mappe.parts[3], mappe.name
    return None


def skjerm(handling):
    funnet = okt()
    if funnet is None:
        raise RuntimeError("Fant ingen Hyprland-økt")
    bruker, uid, signatur = funnet
    sti = f"{bruker.pw_dir}/.local/share/omarchy/bin:/usr/local/bin:/usr/bin:/bin"
    kommando = "sleep 1; omarchy-brightness-display off" if handling == "av" else "omarchy-brightness-display on"
    if PROV:
        print(f"skjerm {handling} for {bruker.pw_name}", flush=True)
        return
    subprocess.Popen(["runuser", "-u", bruker.pw_name, "--", "env", f"XDG_RUNTIME_DIR=/run/user/{uid}",
                      f"HYPRLAND_INSTANCE_SIGNATURE={signatur}", f"PATH={sti}", f"HOME={bruker.pw_dir}", "sh", "-c", kommando])


def gyldig(nokkel, tid, signatur, hva="av"):
    na = time.time()
    if abs(na - tid) > 60 or tid in brukt:
        return False
    riktig = hmac.new(nokkel, f"{hva}:{tid}".encode(), hashlib.sha256).hexdigest()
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
        hva = {"/av": "av", "/skjerm/av": "skjerm-av", "/skjerm/pa": "skjerm-pa"}.get(self.path)
        if hva is None:
            return self.svar(404, {})
        try:
            kropp = json.loads(self.rfile.read(min(int(self.headers.get("Content-Length", 0)), 1000)))
            tid = int(kropp["tid"])
            signatur = str(kropp["signatur"])
        except Exception:
            return self.svar(400, {"feil": "Ugyldig forespørsel"})
        nokkel = bytes.fromhex((OPPSETT / "nokkel").read_text().strip())
        if not gyldig(nokkel, tid, signatur, hva):
            print(f"avvist fra {self.client_address[0]}", flush=True)
            return self.svar(403, {"feil": "Feil passord, eller klokka på telefonen går feil"})
        if hva != "av":
            try:
                skjerm("av" if hva == "skjerm-av" else "pa")
            except Exception as e:
                return self.svar(500, {"feil": str(e)})
            return self.svar(200, {"ok": True})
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
