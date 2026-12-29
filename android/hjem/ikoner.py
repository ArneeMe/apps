import json
import sys
from pathlib import Path

design = Path(sys.argv[1] if len(sys.argv) > 1 else "~/Code/design").expanduser()
hjem = Path(__file__).parent
farger = json.loads((design / "assets/icon-colors.json").read_text())
tokens = json.loads((design / "themes/waddle/tokens.json").read_text())["color"]


def ansi(navn):
    v = tokens["ansi"][navn]["$value"]
    while v.startswith("{"):
        node = {"color": tokens}
        for d in v[1:-1].split("."):
            node = node[d]
        v = node["$value"]
    return v


ut = {}
for komponent, ikon in json.loads((design / "assets/icon-pack.json").read_text()).items():
    pakke = komponent.split("/")[0]
    farge = farger.get(pakke, "#6a6a65")
    ut[pakke] = [ikon, "#6a6a65" if farge in ("#000000", "#ffffff") else farge]
for app in json.loads((hjem.parent / "apper.json").read_text()):
    ut[app["pakke"]] = [app["ikon"], ansi(app["farge"])]
(hjem / "src/main/assets/ikoner.json").write_text(json.dumps(ut, indent=1, sort_keys=True) + "\n")
print(f"{len(ut)} ikoner")
