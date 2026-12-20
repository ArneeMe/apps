#!/usr/bin/env python3
import getpass
import hashlib
import hmac
import json
import os
import socket
import subprocess
import sys
import tempfile
import threading
import time
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

OPPSETT = Path(os.environ.get("LOGG_OPPSETT", Path.home() / ".config/logg"))
PORT = int(os.environ.get("LOGG_PORT", "7778"))
MAKS = 50 * 1024 * 1024
SALT = b"arnee-logg"
OLLAMA = os.environ.get("LOGG_OLLAMA", "http://127.0.0.1:11434")
MODELL = os.environ.get("LOGG_MODELL", "")
STOY = ("Loading audio file:", "Audio format:", "Processing ")
brukt = {}
las = threading.Lock()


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


def gyldig(nokkel, tid, signatur, sum, hva):
    na = time.time()
    if abs(na - tid) > 60 or signatur in brukt:
        return False
    riktig = hmac.new(nokkel, f"{hva}:{tid}:{sum}".encode(), hashlib.sha256).hexdigest()
    if not hmac.compare_digest(riktig, signatur):
        return False
    for t in [t for t, nar in brukt.items() if na - nar > 120]:
        del brukt[t]
    brukt[signatur] = na
    return True


def skriv_ned(lyd):
    with las, tempfile.NamedTemporaryFile(suffix=".wav") as f:
        f.write(lyd)
        f.flush()
        r = subprocess.run(["voxtype", "transcribe", f.name], capture_output=True, text=True, timeout=300)
    if r.returncode != 0:
        linjer = r.stderr.strip().splitlines()
        raise RuntimeError(linjer[-1] if linjer else "voxtype feilet")
    return "\n".join(l for l in r.stdout.splitlines() if not l.startswith(STOY)).strip()



def ollama(sti, kropp=None):
    data = None if kropp is None else json.dumps(kropp).encode()
    foresporsel = urllib.request.Request(OLLAMA + sti, data=data, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(foresporsel, timeout=300) as svar:
        return json.loads(svar.read())


def modell():
    if MODELL:
        return MODELL
    navn = [m["name"] for m in ollama("/api/tags").get("models", []) if "embed" not in m["name"]]
    if not navn:
        raise RuntimeError("Ollama har ingen modeller. Last ned en med ollama pull, eller sett LOGG_MODELL.")
    return navn[0]


def fyll_ut(tekst, felter):
    skjema = {"type": "object", "properties": {n: {"type": "string"} for n in felter}, "required": list(felter)}
    liste = "\n".join(f"- {n}: {b}" for n, b in felter.items())
    svar = ollama("/api/chat", {
        "model": modell(),
        "stream": False,
        "format": skjema,
        "options": {"temperature": 0.2},
        "messages": [
            {"role": "system", "content": "Du fyller ut felter for en dagbok på norsk bokmål. Bruk bare det som står i loggen. Svar med JSON."},
            {"role": "user", "content": f"Felter:\n{liste}\n\nDagens logg:\n{tekst}"},
        ],
    })
    data = json.loads(svar["message"]["content"])
    return {n: str(data.get(n, "")).strip() for n in felter}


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
        hva = {"/tekst": "logg", "/felter": "felter"}.get(self.path)
        if hva is None:
            return self.svar(404, {})
        try:
            lengde = int(self.headers.get("Content-Length", 0))
            tid = int(self.headers["X-Tid"])
            signatur = str(self.headers["X-Signatur"])
        except Exception:
            return self.svar(400, {"feil": "Ugyldig forespørsel"})
        if lengde <= 0 or lengde > MAKS:
            return self.svar(413, {"feil": "Opptaket er for stort"})
        lyd = self.rfile.read(lengde)
        nokkel = bytes.fromhex((OPPSETT / "nokkel").read_text().strip())
        if not gyldig(nokkel, tid, signatur, hashlib.sha256(lyd).hexdigest(), hva):
            print(f"avvist fra {self.client_address[0]}", flush=True)
            return self.svar(403, {"feil": "Feil passord, eller klokka på telefonen går feil"})
        if hva == "felter":
            try:
                kropp = json.loads(lyd)
                felter = fyll_ut(str(kropp["tekst"]), {str(n): str(b) for n, b in kropp["felter"].items()})
            except Exception as e:
                print(f"fikk ikke fylt ut felter: {e}", flush=True)
                return self.svar(500, {"feil": str(e)})
            return self.svar(200, {"felter": felter})
        try:
            tekst = skriv_ned(lyd)
        except Exception as e:
            return self.svar(500, {"feil": str(e)})
        print(f"skrev ned {len(lyd)} byte fra {self.client_address[0]}", flush=True)
        self.svar(200, {"tekst": tekst})

    def log_message(self, *a):
        pass


def main():
    if len(sys.argv) > 1 and sys.argv[1] == "oppsett":
        return oppsett(sys.argv[2] if len(sys.argv) > 2 else None)
    if not (OPPSETT / "nokkel").exists():
        sys.exit("Mangler passord. Kjør: logg.py oppsett")
    print(f"Lytter på port {PORT}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Svar).serve_forever()


if __name__ == "__main__":
    main()
