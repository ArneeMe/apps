# Bang & Olufsen earbuds and headphones: control protocol research

Date: 2026-12-26. Target: an Android app, written from scratch, that switches noise control (ANC, transparency,
off), reads battery and reads and writes touch gestures on the Beoplay EX, plus other recent B&O models (E8 4th gen,
EQ, HX, H95, Eleven, Beocom).

Confidence tags:
- **[V]** verified: stated in a source I read (named), or measured on hardware by that source.
- **[O]** from an open implementation of the *generic* protocol (another brand's app on the same chip stack). Shows
  how the stack works, not that B&O uses it.
- **[I]** my inference. Unconfirmed.

## 1. Summary

1. **No public implementation or documentation exists for the Beoplay EX, or for any recent B&O earbud or
   headphone.** I searched GitHub repositories and code, Gadgetbridge, earshot, PairFree and hush. Nothing controls
   ANC, transparency or gestures on any B&O model from 2019 or later. [V, absence of evidence]
2. The only first-hand B&O headphone protocol notes are for the **Beoplay E8 1st generation (2017)** in
   `HanreichC/MyPods` (GPL-3.0, facts only), `docs/beoplay-e8.md`. That model has a CSR chip, no GAIA, and a B&O
   GATT service `0xFE89`. It reads the transparency state, but writing it was not solved. [V]
3. **The Beoplay EX almost certainly has a Qualcomm chip.** Its box carries the Qualcomm aptX Adaptive logo and it
   supports aptX Adaptive, which only Qualcomm QCC chips decode. A 52audio teardown names the main Bluetooth audio
   chip only by its marking, `BAS200100`. That is a custom marking, not a QCC part number. The charging case uses an
   onsemi RSL10 BLE SoC. [V for the facts, I for "Qualcomm QCC"]
4. **Whether B&O's app speaks Qualcomm GAIA v3 is unknown.** It is plausible, because B&O's 2017 product already
   had its own GATT service instead of GAIA. B&O may use its own protocol (GATT `0xFE89`, or possibly HDLC framing;
   B&O publishes HDLC libraries) on top of the Qualcomm chip. **A capture (section 6) is the only way to know.** The
   first check costs 2 minutes: list the EX's SDP UUIDs and GATT services (section 5).

## 2. What was searched and what was found

| Source | Result |
|---|---|
| GitHub repo search: `beoplay`, `beoplay ex`, `beoplay e8`, `beoplay h9`, `beoplay headphones`, `beoplay earbuds`, `bang olufsen bluetooth`, `bang olufsen ble`, `beoplay gatt`, `beocom`, `b&o headphone`, `bang & olufsen app` | Only speaker and TV control projects (Home Assistant `giachello/beoplay`, `pybeoplay`, `homebridge-beoplay`, `tlk/beoplay-macos-remote-*`, which all use the network or REST API). Also `magnus996/omarchy-beoplay` (battery and codec via BlueZ standard profiles only, tested on an H100). Also `d-0-s-t/beoplay-s3-volume-control` (BLE volume for an S3 *speaker*). None of these touch headphone control. [V] |
| GitHub code search: `"Beoplay EX"`, `beoplay HX/H95/E8`, `beoplay anc`, `com.bang_olufsen`, `bang olufsen gaia`, `beoplay QCC`, `beoplay 0xFE89` | Only MyPods (E8 1st gen) has protocol content. The other hits are AutoEq curves, Fast Pair spam model lists, shop pages, and the BlueCaster vendor ID tables. [V] |
| `bang-olufsen` GitHub org | `hdlcpp` and `yahdlc` (MIT, B&O's own HDLC framing libraries "for embedded communication", with nanopb mentioned as a protocol layer), `mozart-open-api` and `beoremote-halo` (speakers), `bang_olufsen-hacs`. Nothing for headphones. [V] Whether the headphones use HDLC is unknown. [I, a lead only] |
| Gadgetbridge (GitHub mirror `Freeyourgadget/Gadgetbridge`, last mirror commit 2024-12-22, so it may be stale; the codeberg upstream is blocked here) | No B&O, Beoplay or Beosound in `devices/` or `service/devices/`. [V for the mirror] |
| `HellzYeahh_earshot/docs/research/` (MIT) | `headset-landscape-2026-10.md` line 34: "Marshall, Technics, B&O — none". [V] |
| `Omega-Destroyer_PairFree/docs` (GPL) | No B&O vendor folder and no mention. GAIA v3 is documented for many other brands (used in section 4). [V] |
| `dmitthedazed/hush` `docs/BRANDS.md` (MIT) | "Bang & Olufsen ... none found that documents a control protocol". [V] |
| `SeiyaFunaokaJP/BlueCaster` (MIT/Apache) | ID tables only: B&O Bluetooth SIG company ID `0x0103`, USB vendor ID `0x0CD4`. [V] |
| `KULeuven-COSIC/WhisperPair` `model_ids.csv` | Google Fast Pair model IDs, useful to recognise models from advertisements (section 3). [V] |
| `longbingjun/intelligences-from-52audio` (scraped 52audio teardown, report 180078) | Beoplay EX teardown: main chip marked `BAS200100`, Qualcomm aptX Adaptive logo, Bluetooth 5.2, case MCU onsemi RSL10, TI TPS63050, 70 mAh bud cells, 600 mAh case. [V, from the scraped article text] |

## 3. Device facts that are known

### Beoplay E8 1st gen (2017), from MyPods `docs/beoplay-e8.md` (firmware 5.6.0, hw HP10-MP)

- Device ID vendor `0x0A12` (CSR), product `0x0001`. SDP: A2DP, AVRCP, HSP, HFP only. **No GAIA RFCOMM.** [V]
- Battery: standard BLE Battery Service `0x180F`/`0x2A19` (one combined value) and HFP. [V]
- B&O GATT service **`0xFE89`** with 9 characteristics. The key one is `4446cf5f-12f2-4c1e-afe1-b15797535ba8`.
  When read or notified it carries `03 PP MM`: PP `01` paused / `00` playing; MM `02` normal / `03` transparency.
  A single-byte write is a remote command (`03` next track, `02` previous track). Writing 3 bytes fails with ATT
  error 0x0D. Two characteristics (`d5b5e4c2-…`, `4a75c20f-…`) refuse subscription, probably because they need an
  encrypted/bonded link. [V]
- How the B&O app sets transparency was **not found** there. MyPods also says a capture is needed. [V]
- Relevance to the EX: low to medium. Same company GATT service, but a different chip generation. Check whether the
  EX still exposes `0xFE89`. [I]

### Beoplay EX (2022)

- Qualcomm aptX Adaptive (logo on box), Bluetooth 5.2, multipoint, adaptive hybrid ANC, 6 microphones, IR proximity
  sensor. [V, 52audio]
- Main Bluetooth audio chip marked `BAS200100`, vendor not named by the teardown. [V] Because of aptX Adaptive it is
  almost certainly a Qualcomm QCC51xx/QCC30xx-class part with a custom marking. [I, high confidence]
- Charging case: onsemi RSL10 BLE SoC. The case has its own radio, so it may advertise separately. [V/I]
- Fast Pair model IDs (service data under UUID `0xFE2C` in advertisements) [V, WhisperPair list]:

| Model | Fast Pair ID (dec / hex) |
|---|---|
| Beoplay EX | 14084208 / `0xD6E870` |
| Beocom EX | 10577433 / `0xA16619` |
| Beoplay EQ | 4385086 / `0x42E93E` |
| Beoplay Eleven ("DE11") | 11732513 / `0xB30621` |
| Beoplay H95 | 2664430 / `0x28A7EE` |
| Beoplay HX | 3203010 / `0x30DFC2` |
| Beoplay H9 3rd gen | 9546241 / `0x91AA01` (also 109201) |
| Beoplay E8 2.0 | 43665 / `0x00AA91`, 9546240 / `0x91AA00` |
| Beocom Portal | 7595134 / `0x73E47E` |
| Beoplay Portal PS | 2599374 / `0x27A9CE` |

- Other identifiers: SIG company ID `0x0103` (B&O A/S), possibly in manufacturer data. GATT 16-bit `0xFE89`
  (B&O, seen on E8 1st gen). [V]
- B&O's Android app package is `com.bang_olufsen.OneApp` ("Bang & Olufsen" app; it appears in several app datasets).
  [V that the package exists; I that it is the headphone app]
- Gesture *defaults* (what tap, double tap and hold do) are user-documentation facts. Get them from B&O's manual or
  the app, not from the protocol. Not researched here.

### E8 4th gen, EQ, HX, H95, Eleven, Beocom

No protocol information found for any of them. EQ, HX, H95 and E8 4th gen also advertise aptX Adaptive, which
suggests Qualcomm chips again. [I] Their chips were not confirmed from any source I could reach.

## 4. If it is GAIA v3: framing and standard Qualcomm features

These facts come from PairFree's docs (`docs/sennheiser/PROTOCOL.md`, `kz/PROTOCOL.md`, `cambridge/PROTOCOL.md`,
`moondrop/*.md`, `beyerdynamic/PROTOCOL.md`), which read the Qualcomm `gaiaclient` library bundled in several brands'
apps. Facts only, no code copied. All **[O]**: B&O use is unconfirmed.

### Transport

- Classic Bluetooth: RFCOMM, either the Qualcomm GAIA SPP UUID `00001107-d102-11e1-9b23-00025b00a5a5` or a
  vendor-specific 128-bit UUID (Sennheiser uses `a2129ff3-081b-4c45-8afe-469d9c4842ec`). Some apps fall back to
  standard SPP `00001101-…`. [O]
- BLE: a vendor GATT service with one write and one notify characteristic. Packets carry no `FF` frame, only vendor,
  command and payload. [O]

### Frame (RFCOMM)

```
FF | 03 | flags | len | vendor(u16 BE) | command(u16 BE) | payload[len] | [xor checksum if flags bit0]
flags bit0 = checksum present, bit1 = two length bytes (len becomes u16)
```
Example from the Beyerdynamic doc: `FF 03 00 04 00 1D 0A 06 02 02 FF A6`. [O]

### Command word

`command = feature << 9 | type << 7 | id`. type 0 = command, 1 = notification, 2 = response (the command + `0x0100`),
3 = error (+ `0x0180`). Responses carry the payload directly, with no status byte (GAIA v3). [O]

### Standard Qualcomm features (vendor `0x001D`)

| Feature | id | Commands (from the open GAIA client) |
|---|---|---|
| Basic | 0 | 0 GAIA version, 1 supported features, 3 serial, 4 variant, 5 app version, **7 register notification** (payload: feature id), 8 cancel notification. On start some apps send 13 `07 00 00 00 04` (protocol version). [O] |
| Earbud | 1 | primary/secondary info (not detailed) [O] |
| **ANC** | 2 | 1 GET_ANC_STATE, **2 SET_ANC_STATE** (0 off / 1 on), 3 GET_NUM_ANC_MODES, 4 GET_CURRENT_ANC_MODE, **5 SET_ANC_MODE** (mode index), 6 GET_LEAKTHROUGH_GAIN, 7 SET_LEAKTHROUGH_GAIN (0–255). Notifications: 0 state, 1 mode, 2 gain, 3 adaptive state, 4 adapted gain. [O] |
| Music processing (EQ) | 5 | 0 EQ state, 1 presets, 2/3 get/set preset (63 = user), 4 bands, 5/6 get/set band config (gain s16 in 1/60 dB). [O] |
| Upgrade | 6 | firmware update. **Never send.** |
| Audio curation | 8 | ANC mode, gain, wind, auto transparency (Cambridge reads it). This is the newer ADK's noise-mode feature. [O] |
| **Gesture configuration** | 11 (`0x0B`) | 0 GET_TOUCHPADS, 1 GET_GESTURES (bitset: 0 tap, 1 swipe up, 5 double tap, 6 long press), 4 GET_CONFIG (gesture, offset) → entries `touchpad<<14 | context<<7 | action` (touchpad 1 right, 2 left, 3 both), **5 SET_CONFIG** (replaces the whole list for one gesture), 6 reset. [O] |
| **Battery** | 13 (`0x0D`) | 0 supported components, **1 get levels** (payload: component ids 0 single, 1 left, 2 right, 3 case). Example request `FF 03 00 01 00 1D 1A 01 01`, reply `00 1D 1B 01 01 64` (left = 100 %). [O] |

On Qualcomm ADK, the "ANC mode" index is how transparency is usually done: mode 1 = ANC, and some mode n =
leakthrough/ambient. The mapping is set per product in firmware, so it must be read from a capture or from
GET_NUM_ANC_MODES plus trial. [O/I] Brands often put noise control and gestures on **their own vendor ID** instead
(Sennheiser `0x0495`, Jabra `0x0067`, Cambridge `0x0B9E`, Teufel `0x2CC2`) and use `0x001D` only for EQ, battery and
upgrade. So even if the EX speaks GAIA, expect B&O-specific commands. [O/I]

Safety: never send Upgrade (feature 6), Debug (4), factory reset, or any guessed write on an unknown vendor. On
E8 1st gen, MyPods found that a single unknown byte already triggers an action. [V/O]

## 5. Two-minute check before capturing (no app needed)

1. On the phone, pair the EX, then in our own debug build log `BluetoothDevice.getUuids()` (or use
   `fetchUuidsWithSdp()`). Look for:
   - `00001107-d102-11e1-9b23-00025b00a5a5`: Qualcomm GAIA over RFCOMM. Strong sign of GAIA.
   - any non-standard 128-bit UUID: a vendor RFCOMM channel.
   - only A2DP/AVRCP/HFP/HSP: control is over BLE.
2. Use nRF Connect for Android (or our own code: `connectGatt(..., TRANSPORT_LE)`) on the same address, or on the
   address that advertises Fast Pair `0xD6E870`. List the services: `0xFE89`? a Qualcomm GAIA GATT service? a
   128-bit vendor service? Note each characteristic's properties. **Do not write anything.**
3. Record Device ID (DI profile) vendor and product if visible. `0x000A` or `0x001D` there would confirm Qualcomm.

## 6. Capturing the B&O app's protocol on Android

### Enable logging

1. Settings → About phone → tap Build number 7× to enable Developer options.
2. Developer options → **Enable Bluetooth HCI snoop log** → choose **"Enabled"** (not "Filtered": filtered mode
   drops payloads on Android 12+). On Samsung the switch may be under the same name. On some Samsung firmwares the
   log only appears in a bugreport with "full" logging.
3. **Turn Bluetooth off and on** (or reboot). The log only starts on a stack restart.
4. Start from a clean connection so the capture contains the SDP search and GATT discovery (handle → UUID mapping).
   Put the buds in the case, close it, then open the B&O app and take the buds out.

### Do the actions in a known script

Wait about 10 s between actions. Write down the wall-clock time of each action (or say it into a voice memo).
Repeat each step 2–3 times so the bytes that change can be told apart from counters.

1. Open the app, wait for the battery to show. Note the left, right and case % that the app shows.
2. Noise control: ANC → Transparency → Off → ANC → Transparency → Off. If there are levels or an adaptive switch,
   step through them one at a time.
3. On the buds: tap the gesture that toggles the mode. This captures the **notification** the buds send by
   themselves.
4. Gestures: for each side (left, then right) and each gesture (tap, double, triple if offered, hold), change it to
   a distinct function, then change it back. One change at a time.
5. Put one bud in the case, then take it out (in-ear and case state notifications). Let the battery drop 1–2 % if
   possible.
6. Close the app. Turn the snoop log off afterwards. It fills storage and records all Bluetooth traffic.

### Get the log off the phone

- `adb bugreport bo-capture.zip` (unrooted is fine). Unzip it, then look in `FS/data/misc/bluetooth/logs/` for
  `btsnoop_hci.log` (older Android: `btsnoop_hci.log` at the top level or under `FS/data/log/bt/`).
- Rooted: `adb pull /data/misc/bluetooth/logs/btsnoop_hci.log`.
- Recent Pixels may store it as `btsnooz` inside the bugreport text. If so, use Google's `btsnooz.py` to convert, or
  use the full (non-filtered) mode.

### Read it in Wireshark (or tshark)

Open the file directly (btsnoop format). Useful display filters:

| Purpose | Filter |
|---|---|
| Which service the app looks up | `btsdp` (look at the Service Search Attribute requests: the UUID the app asks for is the protocol's entry point) |
| RFCOMM data only | `btrfcomm && btrfcomm.len > 0` (then `btspp` for the payload). Per channel: `btrfcomm.channel == N` |
| GAIA frames on RFCOMM | `btspp.data[0:2] == ff:03` (or `frame contains ff:03:00`) |
| GATT discovery (handle ↔ UUID) | `btatt.opcode == 0x11 || btatt.opcode == 0x09 || btatt.opcode == 0x05` |
| App → buds writes | `btatt.opcode == 0x12 || btatt.opcode == 0x52` (write request / write command) |
| Buds → app | `btatt.opcode == 0x1b || btatt.opcode == 0x1d` (notification / indication), `btatt.opcode == 0x0b` (read response) |
| One characteristic | `btatt.handle == 0x002a` (example) |
| Notification subscribe | writes of `01 00` / `02 00` to a CCCD (`0x2902`) |

The HCI snoop log is taken above link encryption, so payloads are plaintext even on a bonded link.

Export for diffing:
```
tshark -r btsnoop_hci.log -Y "btatt.opcode in {0x12 0x52 0x1b 0x1d}" \
  -T fields -e frame.time -e btatt.opcode -e btatt.handle -e btatt.value
tshark -r btsnoop_hci.log -Y "btspp" -T fields -e frame.time -e hci_h4.direction -e btrfcomm.channel -e btspp.data
```
Line the timestamps up with the action notes. The bytes that differ between ANC, transparency and off are the
noise-control field. Do the same for each gesture write. If frames start `FF 03`, decode them with section 4. If they
start `7E` and end `7E` with a CRC, they may be HDLC (yahdlc framing). [I]

### Optional

- Decompiling `com.bang_olufsen.OneApp` with jadx would show the command tables directly (it is how PairFree got
  its other brands). Whether we do that is a legal and policy choice for the owner; EU law allows some
  decompilation for interoperability. A capture of our own device avoids the question.
- Keep captures out of the repo: they contain Bluetooth addresses and serials.

## 7. Unknowns

- Which protocol the EX uses (GAIA v3 on RFCOMM, GAIA over BLE, B&O GATT `0xFE89`, or something else). **Unknown.**
- The exact chip of the EX (`BAS200100` is not decoded). Qualcomm is inferred from aptX Adaptive.
- Whether the E8 4th gen, EQ, HX, H95, Eleven and Beocom share the EX's protocol. Unknown. The B&O app supports all
  of them, so a common layer is likely. [I]
- Whether control needs authentication or bonding first. On E8 1st gen some characteristics refused unencrypted
  subscription. [V for E8]
- Whether separate left and right battery values are exposed over standard services. E8 1st gen gave one combined
  value only. [V for E8]

## SDP-tjenester lest fra en ekte Beoplay EX (2026-12-26)

```
00001101-0000-1000-8000-00805f9b34fb   SPP
00001108-0000-1000-8000-00805f9b34fb   Headset
0000110b-0000-1000-8000-00805f9b34fb   A2DP sink
0000110e-0000-1000-8000-00805f9b34fb   AVRCP
0000111e-0000-1000-8000-00805f9b34fb   Handsfree
0000180f-0000-1000-8000-00805f9b34fb   Battery
0000eb04..eb07-d102-11e1-9b23-00025b00a5a5   Qualcomm-base (også på B&W Pi8)
931c7e8a-540f-4686-b798-e8df0a2ad9f7   ukjent, trolig B&O sin egen kanal
```

Til sammenligning har B&W Pi8 de samme Qualcomm-tjenestene `eb04`–`eb07`, iAP2 (`00000000-deca-fade-deca-deafdecacaff`) og ingen `931c7e8a`. Kandidaten for B&O-styring er derfor `931c7e8a…` over RFCOMM, eller `eb04`–`eb07`. Neste steg er en HCI-logg fra B&O-appen.

## Første spor fra en filtrert HCI-logg (Beoplay EX, 2026-12-27)

Loggen var Androids filtrerte `btsnooz` (pakker kuttet etter 15–17 byte), men viste dette på en BLE-forbindelse mens B&O-appen ble brukt (støydemping → gjennomlytting → av):

```
→ ATT Write Request  handle 0x0049  10 00
→ ATT Write Request  handle 0x0049  10 01
→ ATT Write Request  handle 0x0049  10 02
→ ATT Write Request  handle 0x0058  00 00 01 …   (kvitteres med notify på 0x0058)
→ ATT Write Request  handle 0x004c  23 12 d9 …   (kuttet)
→ ATT Write Request  handle 0x0049  10 01
→ ATT Write Request  handle 0x0049  10 00
→ ATT Write Request  handle 0x0049  01
→ ATT Read           handle 0x0049  → 03 00 00 00
← ATT Notify         handle 0x0049  03 00 00
← ATT Notify         handle 0x0055  4c 02 / 4b 02 …  (synker sakte, trolig batteri)
← ATT Notify         handle 0x005e  01 03 00
```

Antakelse i `Bo.kt`: `10 00` = støydemping, `10 01` = gjennomlytting, `10 02` = av, skrevet til karakteristikken med handle 0x49. Ingen RFCOMM-trafikk på `931c7e8a` ble sett. UUID-ene til karakteristikkene står i appens logg etter første tilkobling.
