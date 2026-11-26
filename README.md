# HakiOS — POCO X6 5G (`garnet`) iOS 16.5

Darwin / XNU (iOS 16.5 `arm64`) port for **Xiaomi POCO X6 5G (`garnet`, Snapdragon 7s Gen 2 / `SM7435-AB`)** via `xnuloader`. Supports both **100% RAM-only boot** (`boot.bat` / `boot.sh`) and **Experimental PC-free Split-Storage Dual-Boot** (`HakiOS-Switcher.apk` + `garnet-dualboot.img`).

## 1. Download `system.apfs` (2.32 GiB)

`userland/system.apfs` is too large for Git and must be downloaded separately:

- **Download:** [`system.apfs` (Google Drive)](https://drive.google.com/drive/folders/1Y-K-KpTB9W_ciMqKAiWjXcV79APk6QmJ?usp=sharing)
- **Place at:** `userland/system.apfs`
- **Size:** `2,492,203,008` bytes
- **SHA256:** `ccfdbc0a8c7f3166eed76ca6e14fe9a1060d58884cda408aca2354447d7c55e7`

## 2. Option A: RAM-Only Boot (Universal, Zero Flash Writes)

Requires an unlocked bootloader, USB data cable, and Android USB Debugging enabled (or the phone already in Fastboot via `Volume Down + Power`). Nothing is flashed to UFS; hold the Power button for 10–15 seconds to reboot back into Android.

**Windows:** run `boot.bat` (`adb.exe` and `fastboot.exe` are bundled in `tools/platform-tools/`).

**Linux / macOS:** install `android-tools`, then run:

```bash
chmod +x boot.sh
./boot.sh
```

Menu options:
- `[1] Apple Metal Native` — Full boot (`system.apfs` + Native Metal 120 Hz + Haptics + Touch + ADSP + Torch payload).
- `[2] OpenGL ES` — Full boot with Mesa Freedreno / EAGL OpenGL ES 120 Hz payload (same kernel & drivers, `gl=1`).
- `[3]` / `[4]` **Fast Swap** — Uploads only the kernel payload when switching between Metal and OpenGL ES while `xnuloader` already has `system.apfs` in RAM.

For reliable Adreno 710 GMU init, boot from Android (`adb reboot bootloader`) or a fresh Fastboot session instead of looping soft resets in `xnuloader`.

## 3. Option B: PC-Free Split-Storage Dual-Boot (Experimental)

> [!WARNING]
> **Disclaimer — Custom / Port ROMs Only:**
> Split-Storage Dual-Boot is **experimental** and intended for **rooted (`Magisk` / `KernelSU`) Custom or Port ROMs on active slot `_a`** where factory partitions `cust` (`2048 MiB`), `opcust` (`400 MiB`), and `rawdump` (`300 MiB`) are completely unused.
> - **Do NOT use this on Stock HyperOS / MIUI** if your ROM mounts or stores regional files in `/cust` (`install-dualboot.py` checks `/proc/mounts`, `/vendor/etc/fstab*`, and non-zero `cust` headers and aborts automatically if `cust` is in use).
> - Flashing `garnet-dualboot.img` to `recovery_a` replaces your recovery partition until restored (normal Power-on still always boots Android `boot_a`; `userdata` and GPT tables are **never** modified).
> - **Proceed at your own risk.** Always keep the `recovery_a_orig.img` backup created by the installer.

### How Split-Storage Dual-Boot Works
- **0% GPT / `userdata` / `boot_a` changes:** `system.apfs` (`2.32 GiB`) is stored read-only across `cust` (`2048 MiB`) + `opcust[0..336 MiB)`, `dualboot-ufs-payload.bin` sits in `opcust+336 MiB`, and `rawdump` (`300 MiB`) is formatted as **Case-Sensitive Journaled HFS+** for persistent `/private/var` (Notes, settings, Files *"On My iPhone"*).
- **+2.38 GiB extra free RAM** in iOS compared to RAM-boot (`system.apfs` streams directly from internal UFS).
- **`HakiOS-Switcher.apk`** (source in `tools/hakios-switcher/`) lets you **Boot to iOS 16.5** in one tap from Android (and syncs Android's live real-time clock via `opcust` LBA `102399`), **Restore Original Recovery**, or use a **Quick Settings Tile**. Hold Power for ~10 seconds in iOS to return to Android.

### Setup Steps
1. Stage `system.apfs` + `dualboot-ufs-payload.bin` and back up `recovery_a` (`100 MiB`):
   ```bash
   python tools/install-dualboot.py --stage
   ```
2. **Test from RAM first** (before touching `recovery_a`):
   ```bash
   fastboot boot garnet-dualboot.img
   ```
3. Once standalone UFS boot is confirmed working, flash the PC-free `recovery_a` trigger and install `HakiOS-Switcher.apk`:
   ```bash
   python tools/install-dualboot.py --enable-trigger
   ```

## Status

| Feature | State | Notes |
|---|---|---|
| Display & GPU | Works | **Real Hardware 120 Hz** (`garnet_120hz=1`, `fb_hz=120`, `fb_intf=0x0ae36000` hardware-beam phase-locked VSync) + **Native Metal (`metal=1`)** on Adreno 710 @ 940 MHz (`fbscale=2`, `anim_max=1`, `fb_queue=2`, `fb_threads=7`) |
| Persistent Storage | Works (Dual-Boot) | Internal UFS Split-Storage (`/dev/ufs_garnet_sys` read-only `system.apfs` + `/dev/ufs_darwin_data` Journaled HFSX `/private/var` on `rawdump`) |
| System Daemons | Updated | Authentic stock iOS 16.5 LaunchDaemons (`configd`, `mDNSResponder`, `mediaserverd`, `bluetoothd`, `securityd`, `trustd`, `nsurlsessiond`, `FileProvider`, etc.) |
| Haptics & Torch | Works | PM8350B HV-Haptics (`haptic=5`) + PM6150L 3-channel torch (`torch=3`) |
| Touch & Buttons | Works | FocalTech `FT3683G` (`touch_poll_us=500`, ~2.4 MHz SPI); Power & Volume keys |
| Wi-Fi | In Progress / WIP | WCN3990 / Adrastea SNOC (`wifi=1`) + `configd`/`mDNSResponder` running; internet/TLS debugging ongoing |
| Cellular | Works | **LTE, signal bars, mobile data (`en1` via IPA 5.2), USSD, and Phone keypad calls** (`modem=1 ufs=2`, reads `modem_a` FAT16 directly from UFS with 0 MB extra image size). Reboot phone after a session with the modem. |
| Bluetooth | Works | WCN3991 controller (`bt=3`, `bluetoothd` + `libhakios.bt.dylib`), toggles & scans in Settings |
| Audio & ADSP | Partial | ADSP (`adsp=1`) + `battmgr` telemetry active; Garnet AudioReach/SPF speaker path active via `HakiosAudio` |
| Other Peripherals | Missing | Camera (not yet ported to SM7435), GPS, WPA3 |

## Included Files

| File | Size | Notes |
|---|---:|---|
| `garnet-boot.img` | `2.51 MiB` | RAM-only `xnuloader` + UEFI (`fastboot boot`, auto-detects 8/12 GB RAM) |
| `garnet-dualboot.img` | `2.51 MiB` | Autonomous UFS `xnuloader` + UEFI for `recovery_a` (reads `opcust+336 MiB`, live `HKTM` clock sync, write-gated strictly to `rawdump`) |
| `HakiOS-Switcher.apk` | `25 KiB` | Rooted Android 1-tap Dual-Boot switcher + Quick Settings tile (`tools/hakios-switcher/`) |
| `payloads/run-metal-fixed-payload.bin` | `54.22 MiB` | XNU kernel + APFS ramdisk (Native Metal 120 Hz, stock iOS 16.5 LaunchDaemons) |
| `payloads/opengles_payload.bin` | `54.22 MiB` | XNU kernel + APFS ramdisk (OpenGL ES 120 Hz, stock iOS 16.5 LaunchDaemons) |
| `payloads/dualboot-ufs-payload.bin` | `54.22 MiB` | XNU kernel + APFS ramdisk for Split-Storage UFS Dual-Boot (`sys_ufs=1 var_hfs=1`) |
| `boot.bat` / `boot.sh` | — | Windows & Unix RAM boot scripts (`tools/stage.ps1` transfer monitor) |
| `tools/install-dualboot.py` | — | Safe Split-Storage Dual-Boot installer & `recovery_a` backup tool |
| `tools/platform-tools/` | — | Bundled Windows `adb` & `fastboot` (`Apache-2.0`, `NOTICE.txt`) |

## Credits & Licenses

- [`oosexgang/hakios-xnu-kernel`](https://github.com/oosexgang/hakios-xnu-kernel), `hakios-xnu-userland`, `hakios-metal` — XNU port, `xnuloader`, Mesa/Metal stack
- [`Project-Silicium/Mu-Silicium`](https://github.com/Project-Silicium/Mu-Silicium) — Qualcomm UEFI base
- Licenses: [`LICENSE.APSL`](LICENSE.APSL) (`APSL-2.0`), [`LICENSE`](LICENSE) (`MIT`), [`LEGAL.md`](LEGAL.md)
