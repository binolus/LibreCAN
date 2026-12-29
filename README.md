# LibreCAN

[English](README.md) | [Bahasa Indonesia](README.id.md)

**A 1.30 MB native Android controller for Huawei EV chargers (`CAN-Control` & `HW Smart Charger`). Local BLE only, zero cloud telemetry, zero GPS tracking.**

[![Latest Release](https://img.shields.io/github/v/release/binolus/LibreCAN?style=flat-square&color=0070D5)](https://github.com/binolus/LibreCAN/releases/latest)
[![APK Size](https://img.shields.io/badge/APK_Size-1.30_MB-137333?style=flat-square)](https://github.com/binolus/LibreCAN/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-262626?style=flat-square)](#installation)
[![Telemetry](https://img.shields.io/badge/Cloud_Telemetry-None-137333?style=flat-square)](#privacy-and-permissions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-262626?style=flat-square)](LICENSE)

<p align="center">
  <a href="docs/preview/librecan-v150-portrait.mp4">
    <img src="docs/preview/librecan-v150-preview.gif" alt="LibreCAN portrait UI preview" width="280" />
  </a>
  <br />
  <sub>15-second UI walkthrough. <a href="docs/preview/librecan-v150-portrait.mp4">Watch full 1080x1920 MP4 (2.0 MB)</a></sub>
</p>

---

## Why LibreCAN

Stock companion apps for Huawei EV charger BLE modules carry heavy runtimes, remote telemetry, or annoying reconnect friction. LibreCAN is a clean-room native Kotlin + Jetpack Compose replacement built strictly for local BLE control.

| | CAN-Control (v2.2.6) | HW Smart Charger | LibreCAN (v2.3) |
|---|---|---|---|
| **APK Size** | 103.37 MB (WeChat Mini Program) | 9.46 MB (Flutter + HMS ScanKit) | **1.30 MB** (Native Kotlin) |
| **Cloud / GPS** | Always-on `cancontrol.cn` + GPS upload | Calls `niub.cc` API | **None** |
| **Connection** | BLE scan (`FFF0`) | Must scan LCD QR every launch | **Auto-detect BLE + Auto-Reconnect** (optional MAC/QR paste) |
| **Permissions** | 25 (camera, contacts, mic, GPS) | Camera, storage, Bluetooth | BLE only (+ optional notif/updater) |
| **History** | Cloud-only | None | **Local SQLite** (session & daily) + CSV |

---

## Features

- **Multi-Protocol BLE**: Auto-detects `CAN-Control` (`CAN_`, `CEV_`, `ODM_` via `0xFFF0`) and `HW Smart Charger` (`HWCDQBLE_NIUB` / Mfg `0x6666` via `0xFFE1`), reading hardware voltage, current, and power limits directly from the module.
- **Live Telemetry & DC/AC kWh**: Output/input V, A, W, Hz, efficiency, dual temps, `Est. SOC` + toggleable animated battery gauge, session/total **DC & AC `kWh`**, AC-based electricity cost (`Rp/kWh`), and persistent **Charge ETA** (Auto or Motor SOC Precision).
- **Safety-First Controls**: Default **Read-Only Safety Lock**, bottom-sheet ON/OFF confirmation, and tactile ruler-tick bottom-sheet sliders (apply-on-confirm) for **Presets 1-4**, **Two-Stage**, **Power Limit**, **Soft Start**, and native hardware **Auto-Shutdown on Cutoff**.
- **Fault Decoding & Local History**: Readable `HW48XX`/`ZX48XX` fault warnings (color-coded amber for routine events like `E5`/`E11` and red for hardware faults), interactive tap/scrub charts in **Sessions** and **Daily** views, optional background logging + finish/fault alerts, and CSV export.
- **Extras**: Custom device & preset labels, optional External PWM Fan Curve editor (CAN-Control), raw BLE diagnostic log copy, Light/Dark themes, ID/EN language switch, and in-app GitHub Releases updater.

---

## Installation

1. Download `LibreCAN-v2.3.apk` from [GitHub Releases](https://github.com/binolus/LibreCAN/releases/latest).
2. Install on Android 8.0+ (API 26+) and grant Bluetooth permission (no location needed on Android 12+).
3. Power on your `CAN_`/`CEV_`/`ODM_` or `HWCDQBLE_NIUB` charger and tap **Scan Devices** (or paste a MAC / QR URL via **Connect via MAC / QR Text**).

<details>
<summary><strong>Screenshots & Usage Guide</strong></summary>

<br />

1. **Scan & Connect**: Open **Devices** -> **Scan Devices**, tap your `CAN` or `HWCDQ` module. Saved PIN (`0000` default) or local MD5 password unlocks automatically; enable **Auto-Reconnect** in Settings to skip scanning next time.
<p align="center"><img src="docs/screenshots/01-scan-connect.png" alt="Devices tab" width="280" /></p>

2. **Monitor & Safety Lock**: View live V/A/W, DC/AC `kWh`, temperatures, and ETA. Turn off **Read-Only Safety Lock** when you want to toggle DC output or edit settings.
<p align="center"><img src="docs/screenshots/02-monitor-safety.png" alt="Monitor tab" width="280" /></p>

3. **Sliders & Optional Fan Curve**: Tap any Preset (1-4) or Charging Mode to adjust with sliders and `-`/`+` buttons. Nothing is sent over BLE until you tap **Apply / Save**.
<p align="center"><img src="docs/screenshots/03-sliders-fan-curve.png" alt="Preset slider and Fan Curve Editor" width="560" /></p>

4. **Local SQLite History**: Switch between **Sessions** and **Daily** summaries, scrub charts, inspect decoded status/fault notes, or export CSV.
<p align="center"><img src="docs/screenshots/04-history-sqlite.png" alt="History tab" width="280" /></p>

5. **Settings & Updates**: Switch Light/Dark theme, ID/EN language, Auto-Reconnect, electricity tariff, background monitor, and GitHub Releases updates.
<p align="center"><img src="docs/screenshots/05-settings-updates.png" alt="Settings and Updates screen" width="560" /></p>

</details>

---

## Privacy and Permissions

| Permission | Purpose |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` | Local BLE discovery and control (Android 12+). |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (`<= API 30`) | Legacy BLE scan on Android 8-11 only. |
| `FOREGROUND_SERVICE*`, `POST_NOTIFICATIONS` | Optional background logging and finish/fault/update alerts. |
| `INTERNET`, `REQUEST_INSTALL_PACKAGES` | Used only for GitHub Releases update checks and APK installs (`github.com/binolus/LibreCAN`). |

No analytics, no crash reporters, no camera permission, and zero telemetry upload.

---

## Build & License

Requires JDK 21, Android SDK 35, and Gradle 8.10.2:

```bash
gradle testDebugUnitTest assembleRelease
```

Release signing uses local `keystore.properties` (gitignored); pushing a `v*` tag triggers automated GitHub Releases via `.github/workflows/release.yml`.

Independent clean-room project, not affiliated with Huawei, CAN-Control, or HW Smart Charger. Always verify voltage/current limits before enabling high-power DC output.

Licensed under [GPL-3.0](LICENSE) © 2026 binolus.
