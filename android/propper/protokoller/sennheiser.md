# Sennheiser MOMENTUM True Wireless 3 (+ MTW4, Momentum 4): control protocol spec for an Android/Kotlin app

Written 2026-12-26 from read-only study of public projects. No code copied; facts only from non-MIT sources.

## Confidence tags

- **[V]** verified on real hardware by a named project. The model is given each time, because almost all hardware evidence is from **Momentum 4 (M4)** and **MTW4**, not MTW3.
- **[O]** stated by a project, read from Sennheiser's app (Smart Control 4.9.3/4.9.4 product files `tw3.json`, `tw4.json`, `m4.json`) or from a review, but not confirmed on hardware.
- **[I]** my own inference.

**The main point:** no public project has published an MTW3 hardware capture. Everything for MTW3 comes from Sennheiser's own app files, which declare MTW3 as the same GAIA v3 protocol with the same command IDs as M4/MTW4. The commands are hardware-verified on M4 and MTW4. Plan for MTW3 to work. Ship a log view, and check each feature on a real MTW3 first.

## Sources

| Key | Project | Licence | Evidence |
|---|---|---|---|
| ES | HellzYeahh/earshot (`protocol/.../sennheiser/*`, `docs/research/research_notes/Top brand headset protocols/sennheiser.md`) | MIT | app analysis + M4 captures from M4C |
| PF | Omega-Destroyer/PairFree (`docs/sennheiser/PROTOCOL.md`, `data/sennheiser/*.json`) | GPL-3.0 (facts only) | Smart Control 4.9.4 product files; M4 3.38.3 device report |
| M4C | Ariazonaa/momentum4-control (now momentum-control) | MIT | hardware captures M4 fw 3.37.3/3.38.3, M5 fw 6.21.5 |
| GB0 | gabors0/smartcontrol-linux `docs/PROTOCOL.md` | none (facts only) | **real MTW4, fw 5.22.1**, plus Smart Control Plus 1.6.3 |
| SL | sandrolucy/Sennheiser-MOMENTUM-TW4-widget-gaia-protocol | none (facts only) | **btsnoop captures of the official app with an MTW4** |
| XB | xndbogdan/sennheiser-control `PROTOCOL.md` | none (facts only) | M4 hardware (fw 3.38.3); TW tables from the app |
| VB | v1ctor2310/batterystatus_sennheiser | none (facts only) | Android battery widget whose stated target is MTW3 |
| SG | SoundGuys / Ecoustics MTW3 reviews | – | default touch layout |

---

## 1. Transport

### 1.1 Which link

- **MTW3 on Android uses classic Bluetooth RFCOMM.** Smart Control's device config for MTW3 sets `preferredTransportAndroid = CLASSIC` and `rfcommService = GAIA3_SPP_UUID`. [O] (ES, XB, PF)
- **Service UUID:** `a2129ff3-081b-4c45-8afe-469d9c4842ec`. It applies to MTW3, MTW4 and M4. [V on M4 (M4C, XB) and MTW4 (GB0, SL); O for MTW3]
  - Do not confuse it with `...469d9c4842eb` (the last character differs). That one is GAIA v1/v2 for MTW2 and the HD 4x0BT line, which is a different protocol. [O]
- **Firmware gate:** MTW3 needs **firmware ≥ 2.11.26** (`rfcommMinVersion`). Below that, the official app switches to BLE GATT (section 1.5). [O] (ES, XB, VB)
  - Tell users on older firmware to update with Sennheiser's app once.
  - [I] Treat MTW3 below 2.11.26 as unsupported in v1.
- **Momentum 4:** CLASSIC as well, with the same UUID and the same 2.11.26 gate. [V on fw 3.37.3/3.38.3]
- **MTW4:** CLASSIC with the same UUID. SDP has two "GAIA" records, on channels 11 and 12, and both work. [V MTW4 5.22.1 (GB0)] M4 has two GAIA records, on channels 1 and 2. [V (M4C)]

### 1.2 Finding the device

1. Look through `BluetoothAdapter.bondedDevices` and match the name. The app's exact-name map is:
   - MTW3: `MOMENTUM TW 3`
   - MTW4: `MOMENTUM TW 4` or `MOMENTUM TW4`
   - M4: `MOMENTUM 4`
   [O] Users can rename devices, so also accept any bonded device whose cached `uuids` contain the GAIA v3 UUID. [I]
2. After connecting, confirm with **model ID** `0495/1206`, which returns a NUL-terminated ASCII string:
   - MTW3: `"MTW3 Black"`, `"MTW3 White"`, `"MTW3 Graphite"` [O]
   - MTW4: `"MTW4 Black Copper"` and similar [O]
   - M4: `"M4AEBT Black"` [V]
   Match on the prefix: `MTW3`, `MTW4`, `M4AEBT`.
3. Read firmware with `0495/1201`, which returns 3 × u16 BE (major, minor, patch). Example: `00 03 00 26 00 03` = 3.38.3. [V M4]

### 1.3 Opening the socket

- Open it the way the official app does: `device.createRfcommSocketToServiceRecord(UUID)`. SDP resolves the channel. [O] (ES: Smart Control `BluetoothSPP.connect` uses the **secure** socket)
  - SL saw Smart Control Plus use an **insecure** socket on MTW4. [V capture]
  - VB tries secure first, then insecure.
  - **Recommendation:** try secure first, then fall back to insecure. [I]
- Call `cancelDiscovery()` before `connect()`. `connect()` has no timeout of its own, so add a watchdog (8–10 s) that calls `close()`. [O] (SL, ES)
- **Never use a hard-coded channel, and never use reflection (`createRfcommSocket(int)`).** On an Accentum, GAIA frames sent to the Apple iAP2 record (`00000000-deca-fade-deca-deafdecacaff`, channel 14) **powered the headset off**. [O] (SDC via ES; GB0 repeats the warning) Channel numbers differ between models.
- **Buds in the case:** RFCOMM connections are refused, because the service is not up while the buds are in the case. A failed connect is therefore normal; it is not an error. [V MTW4 (SL)]
- Single-bud use works: the control channel answers from whichever bud is connected. [V MTW4 (SL)]
- **Permission:** `BLUETOOTH_CONNECT` (API 31+). You do not need scan permission for bonded classic devices. [I]

### 1.4 Handshake and auth

- **None.** There is no challenge or authentication on the GAIA v3 RFCOMM channel. Once the socket is open you can send commands. [V M4, MTW4; O MTW3]
- **Recommended init, in this order:** [I], based on what the app does (SL counted 12 registrations followed by a burst of reads)
  1. `0495/1206` model ID
  2. `0495/1201` firmware
  3. `0495/0001` supported features. Reply: `[moreData, (featureId, version)…]`. Use it to gate features. [V M4]
  4. `0495/0007 [feature]` for each feature you want pushed: `03` battery, `0D` ANC, `0C` transparency, `02` device/wear, `0B` MMI/touch. Each one is acked with an empty `0107`. Right after the ack, the device **pushes the current state** of that feature as notifications. [V M4 (M4C), MTW4 (SL)]
     - The app registers this order on MTW4: `03 04 0A 02 0D 0C 0F 0B 15 16 08 10`. [V capture (SL)]
  5. Read the GETs you show in the UI, for example battery, ANC, TH and the touch table.
- **After that, do not poll.** The official app relies on pushes. Re-read battery when the app comes to the foreground. Smart Control Plus re-reads it every 60 s in the foreground. [O (XB), V (SL)]

### 1.5 BLE path (only for MTW3 firmware below 2.11.26; not needed in v1)

- Service `FDCE` (Sennheiser) for MTW3, `FCFE` (Sonova) for MTW4. [O]
- Write to `6333133B-23C1-11E5-B696-FEFF819CDC9F` and subscribe to notify on `6333133C-23C1-11E5-B696-FEFF819CDC9F`. [O]
- The ATT value is **unframed**: vendor(2) + command(2) + payload, with no `FF` header. [O]
- It may need the app's BLE bonding flow (characteristic `63331379-…`). [O]
- SL reports that a persistent BLE connection **broke the second bud's TWS handshake** on MTW4. [V] Avoid BLE.

### 1.6 Does Smart Control block it?

- **Yes, in practice.** If Smart Control or Smart Control Plus holds the GAIA RFCOMM link, your connect fails or the session is closed. Earshot shows "Close the Sennheiser Smart Control app, then try again", and PairFree says the same. [O]
- M4 and MTW4 publish two GAIA records, so two clients might coexist. This is not tested. [I]
- **UX:** on a connect failure, suggest force-stopping Smart Control. Do not retry in a tight loop. [I]

---

## 2. Framing (GAIA v3 over RFCOMM)

```
FF | ver | flags | len | vendor_hi vendor_lo | cmd_hi cmd_lo | payload[len] | [xor]
```

| Field | Size | Value |
|---|---|---|
| SOF | 1 | `FF` |
| ver | 1 | **TX: `03`**. **RX: accept `01`, `03` and `04`.** MTW4 replies and notifications were captured with `04`, for example `FF 04 00 03 04 95 06 83 …`, and with `03` as well. [V MTW4 (SL)] |
| flags | 1 | bit0 = XOR checksum byte follows; bit1 = 2-byte length (the app uses it only with ver 4 and payloads > 254). **TX `00`.** [O, V] |
| len | 1 (2 if flags bit1, BE) | payload length **excluding** the 4 bytes of vendor + command [V] |
| vendor | 2 BE | `0495` Sennheiser; `001D` Qualcomm core (discovery only) |
| cmd | 2 BE | see below |
| xor | 1 optional | XOR of all preceding bytes. The app never sends it. Accept it on RX if flags bit0 is set. [O] |

- RFCOMM's own FCS is handled by the Android stack. SL's note about a trailing FCS is about the HCI capture, not the app layer.
- **Command word:** `cmd = feature << 9 | type << 7 | pdu` [V]
  - type 0 = request
  - type 1 = notification → `request | 0x0080`
  - type 2 = response → `request | 0x0100`
  - type 3 = error → `request | 0x0180`. `payload[0]` is the status code; `05` = invalid parameter. [V M4, MTW4]
  - Response and notification payloads for the same property have the same layout. [O]
- **SET** pdus are even and **GET** pdus are odd. A SET's response has an **empty payload**: it is an ack only and says nothing about the new state. The state comes in a notification about 30 ms later, or from a re-read. [V M4, MTW4]
- **Request/response matching:** there is no sequence number. Keep **one request in flight**, the way the app and M4C do. Match the reply by `(vendor, cmd | 0x0100)` or `(vendor, cmd | 0x0180)`. Use a 3 s timeout with one retry; battery and firmware reads may take up to 9–10 s. [O]
  - Treat any frame with type bits = 1 as an unsolicited event, even while a request is pending. [I]
- **Stream parser:** RFCOMM is a byte stream, so expect several frames in one read and frames split across reads. [V MTW4 (SL)]
  1. Scan for `FF` and check `ver ∈ {1,3,4}` and `flags & ~3 == 0`.
  2. Read len, then wait for `4 + len (+1)` bytes.
  3. On a bad header, drop one byte and resync.
  4. Cap len at about 4096.

---

## 3. Commands (vendor `0495`; frames below are complete TX bytes)

### 3.1 Noise control: off / ANC / Transparent Hearing

The earbuds (MTW3, MTW4, Accentum TW) have **two independent switches plus an anti-wind mode**. They have no 0–100 slider; that is M4 only. [O, V MTW4]

| Property | SET | GET → reply | Notify | Values |
|---|---|---|---|---|
| ANC on/off (`ANC_Status`) | `1A04 [u8]` | `1A05` → `1B05 [u8]` | `1A85` | 0 off, 1 on [V M4, MTW4] |
| Transparent Hearing on/off (`TransparentHearing_Status`) | `1804 [u8]` | `1805` → `1905 [u8]` | `1885` | 0 off, 1 on [V MTW4] |
| TH level, earbuds (`TransparentHearing`) | `1802 [u8]` | `1803` → `1903 [u8]` | `1883` | the app offers 1 / 50 / 100 (low/mid/high). Range 0..100 [V MTW4 (GB0)]. **The `1803` reply is the level, not on/off.** SL saw a constant `32` (50). |
| ANC mode table (`ANC`) | `1A00 [mode, state]` | `1A01` → `1B01 [m,s,m,s,m,s]` | `1A81` | mode 1 anti-wind (0 off, 1 on/max, 2 auto); 2 comfort; 3 adaptive. MTW3 uses **only mode 1, with 0/1**. [O MTW3; V MTW4: GET `01 00 02 00 03 00`] |
| Pause music at full TH (`TransparentHearingMode`) | `1800 [u8]` | `1801` → `1901` | – | 0 keep playing, 1 pause [O] |
| ANC↔TH level (`ANC_Transparency`) | `1A02 [0..100]` | `1A03` → `1B03` | `1A83` | **M4 slider** (0 = full ANC, 100 = full transparency). **Do not write this on earbuds.** On MTW4 it clears TH [V (GB0)]. On MTW4, `1A83` pushes `64` when TH goes on and `00` when it goes off [V (SL)]. |

**What Smart Control writes for MTW3/MTW4** (`Tw3Product.sendFeatureToDevice`) [O]:

| UI state | Writes, in order |
|---|---|
| Off | `1A04 00` |
| ANC | `1A00 01 00` (anti-wind off), then `1A04 01` |
| ANC + anti-wind (app label "Outdoor") | `1A00 01 01`, then `1A04 01` |
| Transparency on / off | `1804 01` / `1804 00`; the level goes through `1802` |

**Side effects seen on hardware:**
- On MTW4, transparency on overrides ANC, and **ANC on clears transparency**. [V MTW4 (GB0)]
- On M4, `1A04 01` sets TH off and the level to 0. `1804 01` sets the level to 100, and `1804 00` restores the previous level. [V M4]
- **Push gap:** when TH changes the ANC state, **no `1A85` is pushed**. Only `1885`/`1A83` arrive. `1A85` is also sometimes lost. [V MTW4 (SL)]

**Recommended 3-state control for MTW3** [I]:
- **Off** = `1804 00` (only if TH is on), then `1A04 00`
- **ANC** = `1A00 01 0x` (x = user's anti-wind choice), then `1A04 01`
- **Transparency** = `1804 01`, plus an optional `1802 <1|50|100>`
- **After every write**, re-read `1A05` and `1805`. Do not trust the acks.
- Keep `ancOn` and `thOn` as **separate** fields and work out the UI state as `th ? TRANSPARENCY : anc ? ANC : OFF`.

**Adaptive or levelled ANC on MTW3: none** besides anti-wind. The app gives MTW3 no adaptive or comfort toggles. [O] M4 has adaptive (`1A00 03 01`), comfort (`02 x`) and anti-wind auto (`01 02`). [V M4]

### 3.2 Battery, charging, wear

| Property | GET | Reply / notify | Layout |
|---|---|---|---|
| Battery | `0603` | `0703` / `0683` | **Earbuds:** `[L%, R%, case%]` [V MTW4, e.g. `50 50 3C` = 80/80/60]. **M4:** `[p]` [V, e.g. `64`]. |
| Charging | `0602` | `0702` / `0682` | `[L, R]`: 0 not charging, 1 charging (bud in case), 2 complete [V MTW4] |
| Wear / physical state | `0402` | `0502` / `0482` | `[L, R]`: 0 unknown, 1 in case, 2 out, not worn, 3 in ear [O; M4 reads one byte `02`] |

How to read battery values:
- `FF` (and on MTW3 also `00` for a bud) means **"not reporting"**. It can mean in the case, asleep or not in use. [V MTW4 `FF`; O MTW3 `00`/`FF` (VB, XB)]
- `FF` arrives late (more than 30 s after the bud goes into the case), so **use `0682` for "in case / charging"**. [V MTW4 (SL)]
- Case `00` is a valid reading. [O (VB)]

**Events from the buds:** after `0007 03`, `0007 0D`, `0007 0C` and `0007 02`, you get `0683`/`0682` (battery and charging), `1A85` (ANC), `1885` and `1A83` (TH), `1A81` (mode table) and `0482` (wear). These arrive whenever the user changes something by touch on the buds. [V MTW4 (SL), M4]

### 3.3 Other useful reads and writes (MTW3 declares these [O])

| | SET | GET |
|---|---|---|
| Touch lock (touch controls off) | `1606 [0/1]` | `1607` (notify `1687`) |
| Smart pause | `080C [0/1]` | `080D` |
| Auto-answer | `080A [0/1]` | `080B` |
| Voice prompts (0 off, 1 tones, 2 voice + tones) | `0801` | `0802` |
| Auto power-off | `0600 [00, secs u16 BE]` (0/900/1800/3600) | `0601 [00]` → `[00, u16]` |
| Codec (0 SBC, 1 AAC, 2 aptX, 8 aptX Adaptive…) | – | `0800` (notify `0880`) |
| Better audio / compatibility (0 better audio, 1 compat), fw ≥ 2.9.0 | `0405` | `0406` |

- MTW3 has **no sidetone**. [O]
- MTW3's EQ is **Gen-1** (shelf-filter maths). It is not worth building in v1; MTW4 has Gen-2. [O]

---

## 4. Touch controls (feature 11, "MMI")

**MTW3 is configurable.** The app reads and writes a per-side, per-gesture function. [O MTW3 (product file `tw3.json` lists `GetMMIConfig`/`SetMMIConfig`); V MTW4 (GB0 verified reads and writes); a review confirms remapping exists in the app (SG)]

| Op | Request | Reply |
|---|---|---|
| Read one slot | `1601 [button, pattern]` | `1701 [button, pattern, function]` |
| Write one slot | `1600 [button, pattern, function]` | `1700` (empty) or error `1781 [05]` if not allowed |
| Is the layout the factory default? | `1605` | `1705 [bool]` |
| Reset to factory default | `1604` | `1704` (see section 5) |
| Button activity (event) | – | notify `168A`. MTW4 fw ≥ 5.8.32 [O]. Payload not decoded; `01 01` seen once [V MTW4 (SL)]. Do not rely on it. |

**Enumerations** [O, V MTW4]:
- **button:** 0 = **right**, 1 = **left**
- **pattern:** 1 single tap, 2 double tap, 3 **triple tap**, 4 long press (hold). Values 5–14 exist in the enum but MTW3 does not use them.
- **function:**

| Value | Function |
|---|---|
| 0 | none |
| 1 | play/pause |
| 2 | next |
| 3 | previous |
| 4 | volume + |
| 5 | volume − |
| 6 | Transparent Hearing toggle |
| 7 | voice assistant |
| 8 | power off (**never write**) |
| 9 | ANC on/off |
| 10 | launch app |
| 11 | adaptive toggle |
| 12 | comfort toggle |
| 13 | touch-lock toggle |
| 14 | focus next device |
| 15 | sound-mode toggle |
| 16 | open-eartip |
| 17 | low-latency / gaming |
| 18 | ANC/TH toggle |
| 19 | disconnect all BLE devices (**never write**) |
| 20 | anti-wind toggle |
| 21 | bass boost |
| 23 | Auracast |
| 128 | answer (call context) |
| 129 | reject (call context) |
| 130 | redial (call context) |

**What the app allows for MTW3** (`availableActions` with `constrainedTo`; PairFree's `devices.json`) [O]:

| Function | Allowed patterns |
|---|---|
| 0 none | any |
| 1 play/pause, 2 next, 3 previous | single, double, triple |
| 4 vol+, 5 vol− | long press only |
| 7 voice assistant, 9 ANC, 6 Transparent Hearing | any (single, double, triple, long) |

- MTW3 has **no** 13 (lock) and no 18 (ANC/TH combo). MTW4 adds 13 on triple and long press. [V MTW4 (GB0): tap/double/triple allow 0,1,2,3,6,7,9 (+13 on triple); long allows 0,4,5,6,7,9,13]
- [I] Enforce this allow-list in the UI. Writes outside it will probably get error `05`.

**Reading the full table:** 8 GETs, button 0..1 × pattern 1..4:
```
FF 03 00 02 04 95 16 01 00 01   (right, single)
...                             (right, double / triple / long)
FF 03 00 02 04 95 16 01 01 04   (left, long)
→ FF 0x 00 03 04 95 17 01 <b> <p> <f>
```
- The official app sends `1601` repeatedly during init: 8 times on MTW4. [V (SL)]
- An error reply means that slot is not configurable. On M4 every combination except `[00 09]` returned `05`; M4's gestures are fixed. [V M4]

**MTW3 factory defaults** [O, review (SG, Ecoustics); confirm by reading `1601`]:

| | Single | Double | Triple | Hold |
|---|---|---|---|---|
| Left (1) | Transparent Hearing (6) / answer-end call | previous (3) | ANC (9) | volume − (5) |
| Right (0) | play/pause (1) / answer-end call | next (2) | voice assistant (7) | volume + (4) |

- Call handling (answer, reject, end) is context-dependent firmware behaviour, not a writable slot. [I]
- Firmware gate for customizable controls on MTW3: **unknown**. On M4 the app gates them at 2.12.0. [O] Gate on feature 11 being in the `0001` list, plus a successful read. [I]

**Momentum 4:** gestures are fixed; swipe and pinch on the right cup. The only setting is touch lock `1606`. Do not offer remapping. [V M4 (M4C), O (XB)]

---

## 5. Never send (put these in an allow-list guard)

| Command | What it does |
|---|---|
| `0495/0040` | **factory reset** (the app then deletes the bond) |
| `0495/0200`, `0201` (whole feature 1) | firmware update / DFU |
| `001D/0C00`–`0C02` (Qualcomm feature 6) | firmware update tunnel |
| `0495/1403`, `1405`, `1406` | disconnect / **delete one pairing** / **delete every pairing** (unpair) |
| `0495/060F` | reboot |
| `0495/1C00` | role switch (feature 14) |
| `001D/0009`, `000A`, `0803`, `0804` | data transfer / panic-log dump and erase |
| `001D/000D` | transport switch to v4 framing |
| `0495/080E`, `080F` | sensor calibration |
| `0495/2009` | erases the hearing profile |
| `0495/2801` | rename |
| `001D/0601` | voice-assistant select |
| `1600` with function **8** (power off) or **19** (drop every BLE link) | |
| `1604` (reset button layout) | only behind a user confirmation |
| any RFCOMM record other than the SDP-resolved GAIA v3 UUID, especially iAP2 `…deca-fade…` | can power off the headset |
| `000A/0204` | legacy GAIA v1 power-off (MTW1/MTW2 only; irrelevant here) |

[O for all (ES, PF, M4C catalogue marks the same as Blocked); the power-off on iAP2 is a single community report]

**Guard design** [I]: allow only the GET/SET IDs in sections 3 and 4, check payload ranges (bools 0/1, levels 0..100, mode pair `01 0x`, MMI function in the allowed set), and refuse anything else.

---

## 6. Worked MTW3 frames (hex)

Bytes are identical to frames seen on M4 and MTW4 hardware. RX version may be `03` or `04`.

**1. Get battery** [V MTW4 (SL), M4; O MTW3]
```
TX  FF 03 00 00 04 95 06 03
RX  FF 03 00 03 04 95 07 03 50 50 3C   reply: L 80 %, R 80 %, case 60 %
    (push form: FF 04 00 03 04 95 06 83 50 50 3C)
    a bud in the case: 50 FF 3C   (MTW3 may send 00 instead of FF)
```

**2. Set ANC on** (the app's MTW3 sequence: anti-wind off, then ANC on)
```
TX  FF 03 00 02 04 95 1A 00 01 00     ANC mode: anti-wind = off   (01 01 for "Outdoor")
RX  FF 03 00 00 04 95 1B 00           ack
TX  FF 03 00 01 04 95 1A 04 01        ANC_Status = on
RX  FF 03 00 00 04 95 1B 04           ack (empty)        [V M4 capture, MTW4]
RX  FF 0x 00 01 04 95 1A 85 01        push: ANC on (may be missing; re-read with FF 03 00 00 04 95 1A 05)
```

**3. Set transparency on, level medium**
```
TX  FF 03 00 01 04 95 18 04 01        TransparentHearing_Status = on   [V MTW4]
RX  FF 03 00 00 04 95 19 04           ack
TX  FF 03 00 01 04 95 18 02 32        TH level = 50 (01 low, 64 high)  [V MTW4]
RX  FF 03 00 00 04 95 19 02           ack
RX  … 18 85 01 / 18 83 32             pushes; verify with FF 03 00 00 04 95 18 05
```

**Off:** `FF 03 00 01 04 95 18 04 00`, then `FF 03 00 01 04 95 1A 04 00`.

**Other frames:**
- Register battery pushes: `FF 03 00 01 04 95 00 07 03` → `FF 0x 00 00 04 95 01 07` [V MTW4]
- Register ANC pushes: `… 00 07 0D`
- Register TH pushes: `… 00 07 0C`
- Register touch pushes: `… 00 07 0B`
- Remap left triple tap to ANC: `FF 03 00 03 04 95 16 00 01 03 09` → `FF 0x 00 00 04 95 17 00` [V format MTW4; O MTW3]

---

## 7. What is unknown for MTW3 (stated plainly)

- **No public MTW3 hardware capture.** Every byte above is verified on M4 and/or MTW4, and only *declared* for MTW3 by Sennheiser's app.
- Whether MTW3 replies with frame version `03` or `04`: accept both.
- The firmware threshold for customizable controls on MTW3. Whether `168A` button events exist on MTW3; the app gates them at MTW4 5.8.32.
- Whether MTW3 pushes `1A85` reliably. On MTW4 it does not when TH changes the state.
- The exact range of the MTW3 TH level (1–100 assumed; the app uses 1/50/100).
- Coexistence with Smart Control: assume it is exclusive.
- MTW3 below firmware 2.11.26 has no RFCOMM GAIA, only BLE.

## 8. MTW3 vs MTW4 vs Momentum 4 at a glance

| | MTW3 | MTW4 | Momentum 4 |
|---|---|---|---|
| Transport | RFCOMM GAIA v3, fw ≥ 2.11.26 [O] | RFCOMM GAIA v3 [V] | RFCOMM GAIA v3, fw ≥ 2.11.26 [V] |
| Noise | ANC on/off + anti-wind 0/1, TH on/off + level [O] | same [V] | ANC on/off, 0..100 slider `1A02`, adaptive/comfort/anti-wind (off/max/auto) table, TH `1804` [V] |
| Battery | `[L,R,case]` [O] | `[L,R,case]` [V] | `[p]` [V] |
| Touch remap | yes, 2 sides × 4 patterns [O] | yes [V] | no (fixed gestures; lock only) [V] |
| EQ | Gen-1 (complex) | Gen-2 `1000`–`1009` [V] | Gen-2 [V] |
