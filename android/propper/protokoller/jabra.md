# Jabra GNP over RFCOMM: implementation spec for Elite 75t, Elite Active 75t, 85t and 7 Active/Pro

Written 2026-12-26 for a Kotlin Android app built from scratch. It records facts only. No code was copied from the GPL projects.

## Confidence tags

- **[V]** A project checked this on real hardware (a capture, a device report or a write it confirmed). The model it was checked on is named.
- **[O]** A project states it, usually from Sound+ APK decompilation, the bundled schema or firmware forms, but nobody has checked it on hardware.
- **[I]** My own inference. Check it on the device.

## Sources

| Short name | What it is | Licence | Hardware evidence |
|---|---|---|---|
| **PF** | Omega-Destroyer/PairFree `docs/jabra/*`, `data/jabra/**`, `protocol/jabra/*.kt` | GPL-3.0 (facts only) | Two user device reports: **Elite Active 75t** (`data/jabra/reports/9420_01-61_2.0.0.txt`) and Elite 7 Active (`9447_01-6E_2.2.0.txt`). Each report holds the raw reply payloads to PF's reads. |
| **JL** | pLum0/JabraLibre | GPL-3.0 (facts only) | Elite 10 FW 4.6.0, from an HCI capture plus working reads and writes. Also a 574-frame Sound+ capture from an **Elite Active 75t** (frame format, SPP channel 3, battery record shape). |
| **KS** | Kindleshard/unofficial-jabra-elite-8-active `jabra-protocol-notes.md` | GPL-3.0 (facts only) | Elite 8 Active FW 4.6.0: HCI captures, plus writes from a PC that were read back. This is the most thoroughly verified GNP source. |
| **EC** | undone37/EarCtl `src/jabra.rs` | MIT | Elite 10: frames captured in its unit tests, plus mode and EQ control. |
| HY | HellzYeahh/earshot | MIT | Has no Jabra GNP detail. |

Nothing in this spec was checked on an **Elite 75t (non-Active)** or an **85t**. Both are in the same Sound+ catalog and firmware-form family as the Active 75t, and the Active 75t has a real device report. Treat them as **[O]**, close to **[V]**, until you test them.

---

## 1. Transport

### 1.1 Service

- Bluetooth Classic **RFCOMM** on the standard **Serial Port Profile UUID `00001101-0000-1000-8000-00805f9b34fb`**. The settings channel does not use BLE or GATT. **[V]** Elite 10, Elite 8 Active and Elite Active 75t (JL, KS, EC).
- Server channels seen: **channel 3 on the Elite Active 75t** **[V]** (JL capture) and channel 29 on the Elite 10 and Elite 8 Active **[V]**. Don't hard-code the channel. Use `device.createRfcommSocketToServiceRecord(SPP_UUID)` (or the `Insecure` variant) and let SDP resolve it.
- How Sound+ connects: an insecure socket first, then a secure one, then a reflection fallback `createRfcommSocket(3)`, with up to 5 tries. **[O]** PF.
- Recommended order: `createInsecureRfcommSocketToServiceRecord(SPP)`, then `createRfcommSocketToServiceRecord(SPP)`, then reflection on channel 3 as a last resort for the 75t family. **[I]**
- The earbuds must already have an ACL link to the phone (connected for audio). If both buds are in the case, the connect times out. **[V]** Elite 8 Active (KS), and JL sees the same.
- Android permissions: `BLUETOOTH_CONNECT` on API 31 and later, or `BLUETOOTH` on 30 and earlier. Location and scan permissions are not needed, because you only use bonded devices. **[V]** (JL manifest)

### 1.2 Finding the device

1. Go through `BluetoothAdapter.bondedDevices`. Keep devices whose name starts with `"Jabra"`. Treat `"Jabra Elite Active 75t"` and `"Jabra Elite 75t"` as different products: match the longest product name, on whole words. **[O]** PF. Users can rename the device; one Elite 8 Active Gen 2 paired as `"PR Buds"` **[V]** (PF issue #130). Always let the user choose a device by hand as a fallback.
2. Prefer devices that are connected now. Android has no public API for this. JL uses the hidden `BluetoothDevice.isConnected()` through reflection, or you can track `ACTION_ACL_CONNECTED`. **[V]** JL
3. After the connect, confirm the model by reading **PID `02/11`**. The reply is **2 bytes, low byte first**. **[V]** Elite 8 Active replies `47 2E` = 0x2E47 = 11847 (KS). The PF device reports show the same.

| Model | PID (dec) | Wire bytes in the `02/11` reply | Protocol | Noise-control form |
|---|---|---|---|---|
| Elite 75t | 9383 | `A7 24` | GNP | `13/BE` ambience (flag `ambiencemodes`, `ffancsupport`) **[O]** |
| **Elite Active 75t** | 9420 | `CC 24` | GNP | `13/BE` **[V]** (PF report) |
| Elite 85t | 9421 | `CD 24` | GNP | `13/BE` **[O]** |
| Elite 7 Pro | 9439 | `DF 24` | GNP | `13/BE` **[O]** |
| Elite 7 Active | 9447 | `E7 24` | GNP | `13/BE` **[V]** (PF report) |
| Elite 7 Sport | 9494 | `16 25` | GNP | `13/BE` **[O]** |
| Elite 65t / Active 65t | 9342 / 9353 | `7E 24` / `89 24` | GNP | HearThrough switch only (`13/76`), no ANC **[O]** |
| Elite 8 Active / Elite 10 | 11847 / 11846 | `47 2E` / `46 2E` | GNP | `13/BE` **[V]** (KS, JL) |
| Elite 2/3/4/5, 3 Active, 4 Active, Connect 5t | 9441, 9442, 11848, 9458, 9493, 9446, 9501 | – | **GAIA (Qualcomm), not GNP** | Out of scope here **[O]** |

### 1.3 Does Sound+ block the channel?

- Sound+ ships an exported service, `com.gnnetcom.jabraservice.JabraService`. It starts on `ACL_CONNECTED` and holds the GNP connection. **[O]** KS
- An RFCOMM channel takes one client connection at a time. If Sound+ is installed and running, expect your connect to fail with `IOException`. JL's troubleshooting advice is to force-stop Sound+ and retry. **[O]** JL, with **[I]** for the exact behaviour.
- A PC on another host and Sound+ on the phone have both talked to the same earbuds in one session (KS). That works because they are separate links; it doesn't mean one phone can share the channel.
- The UX should say: "Close or force-stop Jabra Sound+ if the connection fails." Don't try to kill other apps.

### 1.4 Handshake

- **None is required.** There is no authentication or key exchange, and no special first frame. Reads work right after the socket opens. **[V]** EarCtl sends `12/02` as its first frame. JL sends a subscription first, but that step is optional.
- Recommended opening sequence (each one waits for its reply):
  1. `02/11` PID read, which picks the model profile.
  2. `02/03` firmware version. The reply is a length byte, then ASCII (`05 "4.6.0"`) **[V]** (KS). The Active 75t report shows `2.0.0` **[V]**.
  3. `0D/4C` event-subscription read, then a write (section 2.6).
  4. `12/02` battery, `13/BE 00` noise capabilities, `13/BE 01` current mode, `13/BF` loop, then the `13/9A` button reads.

---

## 2. Framing (GNP)

### 2.1 Layout

There is **no start byte, no checksum and no escaping**. **[V]** All 574 frames of the 75t capture (JL), all 1,127 frames of the Elite 8 Active capture (KS), and the Elite 10.

| Offset | Field | Phone → buds | Buds → phone |
|---|---|---|---|
| 0 | Destination address | `04` (headset), or `08` for some DSP settings (section 3.4) | `09` |
| 1 | Source address | `09` (mobile) | `04` (or `08`) |
| 2 | Sequence | 1..255. Avoid 0, which events use. | Echoes the request; **`00` in events** **[V]** KS |
| 3 | `(class << 6) \| totalLength` | | |
| 4 | Main command ("family") | | |
| 5 | Subcommand (almost always present) | | |
| 6… | Payload (selectors, then values) | | |

- **totalLength** counts the whole frame, header included. Its range is 5..63, so the frame is never longer than 63 bytes. **[V]** All captured frames match (JL, KS); the 63 limit is **[O]** (PF native encoder).
- **Class:** `0` event (unsolicited), `1` read, `2` write, `3` reply. **[V]**
- Typical type bytes: `46` is a 6-byte read with no selector, `47` a 7-byte read with one selector byte, `88` an 8-byte write, `8A` a 10-byte write, `C7` a 7-byte reply, `09` a 9-byte event. **[V]**
- Addresses come from the Sound+ address table: PC 0, HS1 4, HS2 5, HS_BT_USB/DSP 8, MOBILE 9, CRADLE 21 (`0x15`). **[O]** PF `gnp_catalogs.json`

### 2.2 Stream splitting

Buffer the RFCOMM input. While the buffer holds at least 4 bytes, set `len = buf[3] and 0x3F`. If `len < 5`, drop one byte and retry. If `buf.size < len`, wait for more data. Otherwise cut `len` bytes. Reads can split frames and can hold several frames. **[V]** EC has a test where an ACK, an event and half a frame arrive in one read.

Because there is no start byte, a bad length desyncs the stream. As an extra sanity check, accept a frame only if `buf[0] == 0x09` and `buf[1] in {0x04, 0x05, 0x08}`. Otherwise drop one byte. **[I]**

### 2.3 Replies, ACK and NACK

- **Read → reply** (class 3) with the **same main and subcommand**, then the value bytes. **Whether the reply repeats the read's selector bytes depends on the command:**
  - `13/BE` does **not** echo the selector. Reading `13 BE 01` gives `13 BE <value>`. **[V]** Active 75t and Elite 7 Active (PF), Elite 8 Active (KS), Elite 10 (JL, EC).
  - `13/9A` **does** echo the three selectors. The reply payload is `9A ctx btn gesture action`. **[V]** Active 75t (PF report).
  - `13/EF` echoes its slot (KS).
  - Rule: match replies by **sequence number**, not by content. **[V]** KS shows that replies echo the seq.
- **ACK** for a write: a reply with main **`FF`**. Its payload is the **first 5 bytes of the request** echoed. Example: write `04 09 6C 88 13 BE 01 02` → ACK `09 04 6C CA FF 04 09 6C 88 13`. **[V]** Elite 8 Active (KS), Elite 10 (EC test).
- **NACK**: main **`FE`**, subcommand = error code, then the request header echoed. Type `CB` was seen: `FE FA` followed by the echo. **[V]** JL, KS. Codes **[O]**: `F1` TRANSMIT_TIMEOUT, `F2` NO_TRANSPORT, `F3` BAD_STATE, `F4` TRANSMIT_FAILED, `F5` ILLEGAL_ADDR, `F6` UNKNOWN_CMD, `F7` FILE_NOT_FOUND, `F8` INTERNAL_ERROR, `F9` REPLY_ERROR, `FA` ILLEGAL_PARAM, `FB` OUT_OF_SEQUENCE, `FC` NO_SPACE, `FD` ACCESS_DENIED, `FE` NO_MORE_DATA, `FF` UNKNOWN_SUB_CMD. Seen on hardware: `FA` for a bad selector, `FD` for reading the write-only `13/7E` (KS).
- **Silence is possible.** Some reads without the required selector get no reply at all (Elite 8 Active `13/EF` without its slot). **[V]** KS. Use a timeout: 1 s (PF) to 3 s (EC).
- The Active 75t report also holds two unexplained frames with main `FF` (payloads `04 0B 43 87 13` and `04 0B 5A 88 13`). They look like ACK-style echoes but don't fit the 5-byte echo rule. Log them and ignore them. **[V]** that they occur; their meaning is unknown.

### 2.4 Request pacing

Sound+ queues **one request at a time** and waits for each reply. **[O]** PF. Do the same: one request in flight, a 1–3 s timeout, and about 20 ms between frames (PF).

### 2.5 Events

- They arrive unsolicited as class 0, with seq `00`, on the same socket. **[V]**
- Battery `12/02` is pushed as an event when a bud goes into or out of the case. **[V]** Elite 8 Active (KS), Elite 10 (JL, type `11`).
- Device events arrive as `0D/4C` with payload `[eventId, data…]` **[V]** (Elite 10, Elite 8 Active):
  - `09 01 <mode>`: ANC/HT sound changed. Selector 01 = the new selected mode, in `13/BE` codes. Example frame: `09 04 00 09 0D 4C 09 01 02`.
  - `04 <sub>`: config setting `<sub>` changed. Example: `04 BE` after a mode change, `04 E4`.
  - `07 OO PP`: link between the buds. `OO` = 01 linked, 00 one bud offline. `PP` = which bud holds the phone link: 01 right, 00 left. **[V]** Elite 8 Active only (KS).
- **Write echo:** right after your own `13/BE` write, the push carries the **old** value as a transition status. JL ignores pushes for 1.5 s after its own write and **reads `13/BE 01` back after about 600 ms**, as Sound+ does. **[V]** Elite 10

### 2.6 Event subscription `0D/4C`

The layout differs by firmware schema.

- **4-byte mask** (Elite 10, Elite 8 Active, 85t and 7-series schema): read `04 09 SS 46 0D 4C` → `00 00 02 96`. Write `04 09 SS 8A 0D 4C 00 00 02 96` → ACK, and then an immediate `07` link event. **[V]** KS, JL. Bit n subscribes to event id n. `0x296` = ids 1, 2, 4 (config change), 7 (link) and 9 (ANC/HT change).
- **1-byte mask** (the cached Sound+ schema for **75t and Active 75t FW 2.0.0**): `01` audio ready, `02` voice assistant released, `04` on-head, `08` jack, `10` **config change**. The event payload is `[eventId][data]`, and config change is event id `04`. **[O]** PF schema. This schema has **no** ANC/HT event id, and its snapshot doesn't list `13/BE` at all. Yet the real Active 75t **answers** `13/BE` and `13/BF` **[V]**, so the running firmware is newer than the cached schema.
- **Recommended for the 75t family [I]:** read `0D/4C` first. If the reply has 4 value bytes, write `00 00 02 96`. If it has 1 byte, write `10`. If any event arrives (`0D/4C` with ids `09` or `04 BE`, or an unsolicited frame with main 13 and sub `BE`), wait about 600 ms and then read `13 BE 01`. While the screen is visible, also poll `13 BE 01` every 2–5 s, because nobody has shown that a 75t pushes events. **[I]**

### 2.7 Kotlin skeleton (original code)

```kotlin
const val DST_HS = 0x04; const val DST_DSP = 0x08; const val SRC_APP = 0x09
enum class Cls(val v: Int) { EVENT(0), READ(1), WRITE(2), REPLY(3) }

fun frame(dst: Int, seq: Int, cls: Cls, main: Int, sub: Int, vararg data: Int): ByteArray {
    val len = 6 + data.size
    require(len <= 63)
    return byteArrayOf(dst.toByte(), SRC_APP.toByte(), seq.toByte(),
        ((cls.v shl 6) or len).toByte(), main.toByte(), sub.toByte()) +
        ByteArray(data.size) { data[it].toByte() }
}

class Splitter {
    private var buf = ByteArray(0)
    fun feed(b: ByteArray): List<ByteArray> {
        buf += b
        val out = mutableListOf<ByteArray>()
        while (buf.size >= 4) {
            val len = buf[3].toInt() and 0x3F
            if (len < 5) { buf = buf.copyOfRange(1, buf.size); continue }
            if (buf.size < len) break
            out += buf.copyOfRange(0, len); buf = buf.copyOfRange(len, buf.size)
        }
        return out
    }
}
```

---

## 3. 75t commands

### 3.1 Which noise-control form the 75t uses

There are three forms in the Jabra family:

- (a) `13/BE` ANC_HT_SOUND_SETTINGS with selectors. Newer firmware.
- (b) `13/87` legacy ANC byte: 0 off, 1 ANC, 2 HT not mixed, 3 HT mixed.
- (c) `13/76` HearThrough on/off only, used by the 65t generation.

**The 75t and Active 75t (ANC firmware) use form (a), `13/BE`.** **[V]** for the Active 75t: it answered `13/BE` selector 00 with `07 05 08 01 01 02`, and `13/BF` with `02 01 02` (PF report). It also answered the legacy `13/76` at address 8 with `00 00`. Don't use `13/76` for mode control on firmware that answers `13/BE`. **[I]**

### 3.2 `13/BE` (destination 04)

| Selector | Read | Write | Meaning |
|---|---|---|---|
| `00` | `13 BE 00` | – | Supported data: `[modesMask, htMaxLevel, ancMaxLevel, htExtSupport, ancExtSupport, balance?]` **[V]** shape |
| `01` | `13 BE 01` | `13 BE 01 MM` | **Selected mode: `01` Off, `02` HearThrough, `04` ANC** (`80` calibration, never write it) |
| `02` | `13 BE 02` | `13 BE 02 LL` | HearThrough level, **reversed: 0 = most HearThrough** |
| `03` | `13 BE 03` | `13 BE 03 LL` | ANC level, reversed: 0 = strongest |
| `04` | `13 BE 04` | `13 BE 04 XX` | HT extended settings: bit 0 = music mix, bits 7..5 = submode. Read, modify, write. |
| `05` | `13 BE 05` | `13 BE 05 XX` | ANC extended settings: bit 0 = personalisation done. Don't touch. |
| `06` | – | – | Balance, signed. Not for the 75t. |
| `FF` | – | – | All settings. Don't use. |

- Mode values: **[V]** Elite 8 Active (KS set each value and confirmed it by ear and in Sound+), Elite 10 (JL, EC). The read works on the Active 75t **[V]** (PF). **A write on a 75t has not been confirmed by any project**, so treat it as **[O]**. It uses the same command and schema, and the 75t's own capability mask `07` advertises all three modes.
- Elite 8 Active reverse-level example: steps 0..4 of the Sound+ slider (hear least to hear most) = `04 03 02 01 00`. Writing a level does not change the mode. **[V]** KS
- **Active 75t supported data `07 05 08 01 01 02` [V]** decodes as **[I]**: modes Off, HT and ANC; HT levels 0..5 (6 steps, which matches the 6-step HearThrough slider in the 75t form); ANC max 8; music-mix supported; ANC personalisation flag supported. The Elite 7 Active gave `87 04 04 01 01 02` **[V]** (bit `80` = calibration). The Elite 8 Active gave `07 04 00 21 01 00` **[V]** (ANC max 0, so no ANC level).
- **ANC level on the 75t:** the 75t form in Sound+ shows **no ANC-level control**, only the HT level. The `08` in the supported data hints that the firmware has one. It is unverified, so hide it or put it behind an "experimental" switch. **[I]**
- The Active 75t report also holds single-byte replies `01`, `00` and `05` to the reads of selectors 01..04. Because of a PF filing bug, those values can't be mapped back to their selectors. **[V]** that the values were seen; the mapping is unknown.
- HearThrough level alternative from the 75t firmware form: **`13/81` at destination `08`**, a signed byte with levels 5..0 = `04 02 00 FE FC FA`. **[O]** form; the read returned `04` on the Active 75t **[V]**. Sound+ 75t forms use this. Recommendation: offer `13/BE 02` if selector 00 reports `htMax > 0`, otherwise fall back to `13/81`. Don't write both. **[I]**
- Music mix for HT on the 75t form: `13/76` at destination `08`, byte 2: `00` music + surroundings, `01` surroundings only. Read, modify, write, keeping byte 1. **[O]** form, read seen as `00 00` **[V]**. The `13/BE 04` bit 0 is the newer equivalent **[O]**.

### 3.3 Mode loop for the button (`13/BF`)

- Read `13 BF` → `[count, mode…]` in **SDK ordinals: 00 Off, 01 HT, 02 ANC**. These differ from the `13/BE` codes. **[V]** Elite 8 Active (KS); the Active 75t read `02 01 02` = HT↔ANC **[V]** (PF).
- Write: `13 BF 03 01 02 00` (HT → ANC → Off), `13 BF 02 01 02`, or `13 BF 02 00 01`. These are the options Sound+ offers. **[V]** Elite 8 Active writes (KS); **[O]** for the 75t.
- This is what the "Sound modes" button action (`05`) cycles through.

### 3.4 Destination address per setting (75t form)

**[O]** PF SETTINGS.md, with replies seen from both addresses on the Active 75t **[V]**.

- **04:** `13/BE`, `13/BF`, `13/9A`, `13/90` sleep (5-minute units: `03 06 0C 18`, `00` off), `13/88` dedicated call, `13/3A` voice guidance, `13/1E` mute reminder (`00`/`14`), `12/02`, `02/xx`, `0D/4C`.
- **08:** `13/76` HT switch/mix, `13/81` HT level, `13/7C` sidetone (`[mute 00 on / 01 off, level]`), `13/15` in-call audio (`00` normal, `01` bass, `02` clarity), `13/83` auto pause (`00` enable, `01` disable), `13/08` language (needs config mode `0D/11`…`0D/12`; skip it).

### 3.5 Battery `12/02`

- Read with **`04 09 SS 46 12 02`** (no selector). This is what Sound+ sends to the 75t. **[V]** JL
- Reply payload after `12 02`: `flags, localLevel, adcHi, adcLo, nExtra, {addr, reserved, level} × nExtra`. **[V]** structure. Flag bits **[O]**: bit 0 charging, bit 1 low, bit 2 ADC valid, bit 3 error, bits 4–5 status, bit 6 fast charge, bit 7 extended info.
- **Active 75t, real data [V]:**
  - `A4 64 0F BA 01 15 00 64` (PF): local 100 %, one extra unit, the case (`0x15`) at 100 %.
  - `94 29 0E BF 01 15 00 64` (JL): local 41 %, case 100 %.
  - The ADC words `0x0FBA` = 4026 and `0x0EBF` = 3775 look like the battery voltage in mV. **[I]**
- **So the 75t reports one earbud level, the "local" one from the bud that holds the phone link, plus the case.** **[V]** for the shape. The second bud's level is **not** in this record. **[I]** It may appear as an extra unit with address `04`/`05` when both buds report; it does on the Elite 7 Active, `A4 53 0F 8E 02 15 00 57 05 00 64` **[V]**, and on the Elite 8 Active and Elite 10 **[V]**.
- **Left or right: the evidence conflicts.**
  - PF (native parser, **[O]**): extra unit `04` = right, `05` = left, and the local level belongs to the other side.
  - Elite 8 Active (**[V]**, KS): the header level belongs to **whichever bud holds the phone link**. The extra entry `05` is "the other bud" **by role, not by side**. The side comes from the link event `0D/4C 07 OO PP` (PP 01 = right primary, 00 = left primary). You get that event right after every subscription write.
  - JL (Elite 10, **[V]**): by experiment, `05` was the right bud, while the right bud did not hold the link. This differs from KS's model.
  - **Recommendation [I]:** label the levels "Earbud (connected)", "Other earbud" and "Case". Assign left and right only after you have seen a link event that names the primary. On the 75t, show one earbud level plus the case unless a second unit appears.
- Battery also arrives as an event (class 0) when something changes **[V]** (Elite 8 Active, Elite 10). Poll every 30–60 s as a backup **[I]**.

### 3.6 Mode changes made on the buds

- Elite 10 and Elite 8 Active: a `0D/4C` event `09 01 <mode>` and/or `04 BE`. **[V]**
- 75t: **not confirmed**. Use the subscription logic and read-back/poll fallback in section 2.6. **[I]**

### 3.7 Other identity reads (benign, `02/xx`, destination 04)

| Read | Reply | Status |
|---|---|---|
| `02 00` | Name (length + UTF-8) | **[V]** |
| `02 03` | Firmware version | **[V]** |
| `02 28 FF` | Component directory, `04 05 15` | **[V]** Elite 10, Elite 8 Active |
| `02 28 04`, `02 28 05` | Each bud's BT address | **[V]** Elite 10, Elite 8 Active |

Avoid `02 01` (serial) and `02 28 xx` in logs: they hold personal data.

---

## 4. Buttons (MyControls), `13/9A` at destination 04

### 4.1 Record

`[context, button, gesture, action]`:

- **context:** `00` music/idle, `01` incoming call, `02` ongoing call. **[V]** Active 75t, Elite 8 Active
- **button:** `00` left bud, `01` right bud. **[V]** Elite 8 Active, where the left/right meaning was confirmed by tapping in Sound+.
- **gesture:** `00` single tap, `01` double tap, `02` **triple tap**. **[V]**
- **Hold (press and hold) is not in the map.** The 75t schema defines only `00..02` **[O]**, and the Elite 8 Active confirms hold isn't there **[V]**. On the 75t, hold is fixed by firmware. From Jabra's user guide (product knowledge, **[I]**): hold right = volume up, hold left = volume down. Show it in the UI as read-only.
- Note on KS's Elite 8 Active table: the rows labelled "hold" are actually the triple-tap records. The text says there are 6 records per context, and the "R hold" value matches the stated right-triple default.

### 4.2 Reading

**Per record (works on the Active 75t, [V])**

- Request: `04 09 SS 49 13 9A cc bb gg`
- Reply: `09 04 SS CA 13 9A cc bb gg aa`

**Whole context in one read**

- Request: `04 09 SS 47 13 9A cc`
- Reply: 6 records (24 bytes). **[V]** Elite 8 Active; **[O]** schema for the 75t ("a read with only a context requests all settings in that context"). Try it first on the 75t, and fall back to 18 single reads.

**Factory defaults:** read `13/9B` with the same selectors. It is read-only (the write layout is empty). **[O]** schema for the 75t; **[V]** Elite 8 Active. To "reset", write the defaults back through `13/9A`. PF's `commands.json` labels `13/AD` as defaults, which is wrong. `13/AD` = the list of contexts the app should show: `00 01 02` on the Elite 8 Active **[V]**. `13/AD` isn't in the 75t schema.

### 4.3 Writing

- One record: `04 09 SS 8A 13 9A cc bb gg aa` → ACK `FF`. **[V]** Elite 8 Active, which wrote `00 00 01 01`, `00 01 01 05` and `00 01 01 01`, then read them back.
- **[O]** for the 75t, from the same schema (and the 75t firmware forms list all 18 records as writable).
- Several records per write are allowed **[O]**. Send one per frame to be safe. No configuration mode is needed **[O]** (the layout has an empty `configuration_mode_required`).
- Always read back after writing. Sound+ caches its labels, so the app may show stale text after an outside write. **[V]** KS

### 4.4 Actions per context on the 75t / Active 75t / 85t / 7 Active firmware forms **[O]**

The codes match the Elite 8 Active, which was verified by tapping **[V]**.

| Code | Action | Music (00) | Incoming (01) | Ongoing (02) |
|---|---|---|---|---|
| `00` | None | ✔ | ✔ | ✔ |
| `01` | Play/Pause | ✔ | | |
| `02` | Next track | ✔ | | |
| `03` | Previous/restart track | ✔ | | |
| `04` | Voice assistant | ✔ | | |
| `05` | Sound modes (cycles the `13/BF` loop) | ✔ | | |
| `06` | Reject call | | ✔ | |
| `07` | Accept/End | | ✔ | |
| `08` | Accept + hold current | | ✔ | |
| `09` | End/Resume | | | ✔ |
| `0A` | Hold/Resume | | | ✔ |
| `0B` | Mute/unmute mic | | ✔ | ✔ |
| `0C` | Sidetone on/off | | ✔ | ✔ |
| `0D` | VA_LOCKED (assistant-reserved, newer schemas) | never write | | |
| `0E` | Spotify Tap (newer schemas, not in the 75t form) | – | | |

The same options apply to both buds and all three gestures. Only write codes allowed for the context. If you read `0D`, leave that record alone (the assistant owns it).

**Active 75t map, read from hardware [V]** (PF report; it may already be user-customised):

| | Music | Incoming | Ongoing |
|---|---|---|---|
| L tap | 05 Sound modes | 0B Mute | 0B Mute |
| L double | 02 Next | 0C Sidetone | 0C Sidetone |
| L triple | 03 Prev | 00 | 00 |
| R tap | 01 Play/Pause | 07 Accept/End | 09 End/Resume |
| R double | 04 Voice assistant | 06 Reject | 0A Hold/Resume |
| R triple | 00 None | 08 Accept+Hold | 00 |

### 4.5 Keeping the UI separate from the protocol

Model buttons as data: `ButtonSlot(context, side, gesture)` → `actionCode`. Keep a per-model table of allowed codes per context, loaded from a JSON asset keyed by PID. The UI can then show any layout it likes (a grid per bud, a list or a diagram of the buds) without touching protocol code. **[I]**

---

## 5. Never send

Use an **allowlist**, not a blocklist.

**Allowed reads (class 1):**

- `02/{00,02,03,08,11,28}`
- `12/02`
- `0D/4C`
- `13/{BE,BF,9A,9B,AD,90,88,3A,1E,76,81,7C,15,83,7D}`

**Allowed writes (class 2):**

- `13/BE` selectors 01–04 only
- `13/BF`
- `13/9A`
- `0D/4C` (subscription mask)
- Optionally `13/81` and `13/76` at address 08

**Never send** **[O]** PF / Sound+ schema:

| Group | What | Why |
|---|---|---|
| Main `07` (DFU) | Whole family: firmware update over DFU/HID, `07/03` from file, `07/04` swap partition | Can brick the buds |
| Main `0F` (FWU) | Whole family, including `0F/02` SECTOR_ERASE and `0F/34` firmware-upgrade lock | Flash erase |
| `0D/13` | FACTORY_DEFAULT | Factory reset |
| `0D/17` | FACTORY_DEFAULT_NO_BOOT | Factory reset |
| `0D/16` | PREPARE_RESTART | Restart |
| `0D/15` | ENTER_MODE | |
| `0D/71` | SLEEP_MODE_TRIGGER | |
| `0D/2A` | DELETE_DB_RECORD | Removes a pairing |
| `0D/33` | MODIFY_DB_RECORD | Changes the pairing list |
| `0D/6C` | CLEAR_PAIRING | Unpairing |
| `0D/0E` | SET_PAIRING_COMMAND | |
| `0D/30`, `0D/31` | PAIR_ADDR / PAIR_SETUP | |
| `0D/2F` | LINK_REMOVE | |
| `0D/1B`, `0D/2C` | Pairing role / switch role | |
| `0D/04`, `0D/05`, `0D/24`, `0D/25` | Connect/disconnect | |
| `0D/48` | Discoverable | |
| `0D/49` | RF_CTRL | |
| `0D/38` | GET_BT_ADDR_AND_LINKKEY | Leaks link keys; never even read it |
| `0D/11`…`0D/12` | Config mode | Only for language; skip |
| Families `04`/`0C`/`10`/`1D` | HW test, BT production test, DECT test, automated test | |
| Families `06`/`19`/`22`/`23`/`03` | Debug, flash, sysmon, log, file | |
| `13/56`, `02/17` | Rename | Harmless but persistent; leave out |
| `13/BE 01 80` | Calibration | |
| `13/BE 05` | ANC personalisation flag | |
| `13/BE FF` | All settings | |

These Jabra buds have no auth layer, so any frame you send is executed.

---

## 6. Worked frames (sequence `SS` shown as a concrete byte)

| # | Purpose | Phone → buds | Expected buds → phone | Confidence |
|---|---|---|---|---|
| 1 | Read PID | `04 09 01 46 02 11` | `09 04 01 C7 02 11 CC 24`<br>(Active 75t; `A7 24` = Elite 75t) | Frame **[V]** (Elite 8 Active), values **[O]** |
| 2 | Get battery | `04 09 02 46 12 02` | `09 04 02 CE 12 02 A4 64 0F BA 01 15 00 64`<br>(local bud 100 %, case 100 %) | **[V]** Active 75t (payload from the PF report, type `CE` from the JL capture) |
| 3 | Read capabilities | `04 09 03 47 13 BE 00` | `09 04 03 CC 13 BE 07 05 08 01 01 02` | **[V]** payload, Active 75t |
| 4 | Read current mode | `04 09 04 47 13 BE 01` | `09 04 04 C7 13 BE 01` (Off) | **[V]** frame shape (Elite 10, Elite 8 Active); the 75t read works **[V]** |
| 5 | **Set ANC on** | `04 09 05 88 13 BE 01 04` | ACK `09 04 05 CA FF 04 09 05 88 13`; possibly event `09 04 00 09 0D 4C 09 01 xx` (old value) | **[V]** Elite 10 (EC test vector `04 09 00 88 13 BE 01 04`), Elite 8 Active; **[O]** on the 75t |
| 6 | **Set HearThrough** | `04 09 06 88 13 BE 01 02` | ACK `09 04 06 CA FF 04 09 06 88 13` | Same as 5 |
| 7 | Set Off | `04 09 07 88 13 BE 01 01` | ACK | Same as 5 |
| 8 | Read back after a write (wait about 600 ms) | `04 09 08 47 13 BE 01` | `09 04 08 C7 13 BE 02` (now HT) | **[V]** method (JL) |
| 9 | Set HT level to max | `04 09 09 88 13 BE 02 00` | ACK | **[V]** Elite 8 Active, **[O]** 75t |
| 10 | **Read button config** (music, right, double) | `04 09 0A 49 13 9A 00 01 01` | `09 04 0A CA 13 9A 00 01 01 04` (voice assistant) | **[V]** Active 75t (the payload `00 01 01 04` is in the PF report) |
| 11 | Read a whole context | `04 09 0B 47 13 9A 00` | `09 04 0B DE 13 9A` + 6 × 4 bytes | **[V]** Elite 8 Active, **[I]** 75t |
| 12 | Write button: music, right, triple → Sound modes | `04 09 0C 8A 13 9A 00 01 02 05` | ACK `09 04 0C CA FF 04 09 0C 8A 13` | **[V]** Elite 8 Active, **[O]** 75t |
| 13 | Set the loop to HT → ANC → Off | `04 09 0D 8A 13 BF 03 01 02 00` | ACK | **[V]** Elite 8 Active, **[O]** 75t |
| 14 | Subscribe (4-byte schema) | `04 09 0E 8A 0D 4C 00 00 02 96` | ACK, then `09 04 00 09 0D 4C 07 01 01` (link event) | **[V]** Elite 10, Elite 8 Active |
| 14b | Subscribe (1-byte 75t schema) | `04 09 0E 87 0D 4C 10` | ACK | **[I]** |

Type-byte check: in frame 5 the total length is 8, so the type is `0x80 | 8 = 0x88`. In the ACK the total length is 10, so the type is `0xC0 | 10 = 0xCA`.

---

## 7. Open questions to settle on a real 75t (logging plan)

1. Does `13 BE 01 04` / `02` / `01` switch the mode on a non-Active Elite 75t? Check by reading it back and by listening.
2. Map the `13 BE 02..05` single-byte replies to their selectors. Track them by seq.
3. Does the 75t push any event on a mode change made on the bud? Check the `0D/4C` reply length, then try both subscription forms.
4. Does a second bud level ever appear in `12/02`? Which side does the local level belong to? Take one bud out and watch.
5. Does `13 9A cc` (context-only read) work on the 75t?
6. Does `13 BE 03` change ANC strength on the 75t, even though Sound+ shows no control for it?
7. Log every frame in hex. Redact replies to `02 01`, `02 28 xx` and `0D/38` before you share a log.
