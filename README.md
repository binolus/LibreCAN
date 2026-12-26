# LibreCAN

[English](README.md) | [Bahasa Indonesia](README.id.md)

**A 1.19 MB native Android controller for CAN / Huawei BLE charger modules. Zero cloud telemetry, zero GPS tracking, zero mini-app bloat.**

[![Latest Release](https://img.shields.io/github/v/release/binolus/LibreCAN?style=flat-square&color=0070D5)](https://github.com/binolus/LibreCAN/releases/latest)
[![APK Size](https://img.shields.io/badge/APK_Size-1.19_MB-137333?style=flat-square)](https://github.com/binolus/LibreCAN/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-262626?style=flat-square)](#installation)
[![Telemetry](https://img.shields.io/badge/Cloud_Telemetry-None-137333?style=flat-square)](#privacy-and-permissions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-262626?style=flat-square)](LICENSE)

<p align="center">
  <a href="docs/preview/librecan-v150-portrait.mp4">
    <img src="docs/preview/librecan-v150-preview.gif" alt="LibreCAN v1.5.0 animated portrait walkthrough preview" width="300" />
  </a>
  <br />
  <sub>15-second Light Mode UI preview (sample 72-90 V / 8-30 A data). <a href="docs/preview/librecan-v150-portrait.mp4">Watch full 1080x1920 MP4 (2.0 MB)</a></sub>
</p>

---

## Why LibreCAN Exists

Static inspection of the stock `CAN-Control` Android APK (`com.cxjdwx.cancontrol` v2.2.6, **103.37 MB**) showed that only **0.63 MB** (0.6%) is the actual charger app, packaged as an unencrypted WeChat Mini Program inside a Tencent Donut/SaaA container bundled with XWeb, V8, Skia, ad runtimes, and Tencent Maps.

On launch, the stock app also:
- registers an anonymous guest ID with a remote server even without signing in,
- keeps a persistent WebSocket connection open to `cancontrol.cn`,
- reads phone GPS coordinates and injects them into raw BLE frames before uploading them, and
- declares 25 Android permissions including contacts, camera, microphone, and phone state.

**LibreCAN** is a clean-room native Kotlin + Jetpack Compose replacement built strictly around direct local BLE communication.

### Measured Comparison

| Metric | Stock App (v2.2.6) | LibreCAN (v1.9.0) |
|---|---|---|
| Architecture | WeChat Mini Program in Tencent SaaA container | Native Android (Kotlin + Jetpack Compose) |
| Release APK Size | 103.37 MB | **1.19 MB** (98.8% smaller) |
| Declared Permissions | 25 (contacts, camera, audio, phone state, etc.) | BLE Scan (`neverForLocation`), BLE Connect, optional background monitor & manual GitHub updater |
| Background Cloud / WebSocket | Always-on `wss://cancontrol.cn` | **None** |
| GPS Location Collection | Reads WGS84 GPS and uploads to server | **None** |
| Local Offline History | Cloud-only | Built-in Android SQLite (daily & hourly) + CSV export |

---

## Features

- **Direct BLE GATT Control**: Scans and connects to `CAN_`, `CEV_`, and `ODM_` modules using service `0xFFF0` (`FFF2` write, `FFF1` notify, MTU `265`, `100 ms` command pacing). Auto-unlocks with saved per-device PIN (factory default `0000`) using `FF` / `A0` handshake detection.
- **Real-Time Telemetry & Charge ETA**: Output voltage, current, power, and efficiency in tabular numerals, plus AC input V/A/W, inlet/outlet temperatures, voltage-estimated `Est. SOC`, session Ah/Wh, cumulative kWh, and dual-mode charging time estimation (Automatic `Est. SOC` + CV taper, or Motor SOC Precision calibrated against real delivered Ah).
- **Safety-First Controls**:
  - Read-Only Safety Lock enabled by default on connect (configurable in Settings).
  - Confirmation dialog before toggling output ON/OFF.
  - Slider controls with fine `-` / `+` buttons and live power preview (`V x A`) for Presets 1-4, Two-Stage charging, Power Limit, Soft Start (`5-20 s`), and Delay Shutdown (`0-600 min`). No BLE commands are sent until you press **Apply / Save**.
- **Interactive Fan Curve Editor**: Visual estimated fan curve (`LFS` 20-200, `MFS` 200-255, `UFS` 2-20, `AFS` 0.1-3.0 scaled dynamically to the connected charger's max current, and Silent Mode ceiling `MUF` 50-200) with draggable handles, temperature/current axis toggle, and 1-tap presets (Quiet, Balanced, Cool).
- **Readable Fault Decoding**: Decodes Huawei `HW48XX` and ZTE `ZX48XX` fault bitmasks into clear Indonesian/English warnings with a tab indicator badge.
- **Local Per-Session & Daily History (SQLite) + Cost Estimate**: Adaptive local recording (5 s while actively charging, 30 s in standby, immediate on fault change). Switch between **Sessions** (automatic physical charge segmentation with full-session chart, per-session delete, and CSV export) and **Daily** summaries with hourly bars (`00:00-23:59`), accurate reconnect-safe totals, local charging cost (`Rp/kWh`), and retention (`30` / `90` days / `Keep All`).
- **Optional Background Monitoring & Alerts**: Keep BLE telemetry and SQLite logging active with the screen off via a local foreground service, with alerts when charging finishes or a hard fault occurs.
- **Custom Labels, Keep Screen On, Auto-Reconnect, & Offline Diagnostics**: Save local charger aliases and Preset 1-4 names, toggle Keep Screen On and Auto-Reconnect, and copy the last 25 raw RX hex frames (no PIN/GPS) for GitHub Issue debugging.
- **Manual GitHub Updates & Bilingual Changelog (ID/EN)**: Dedicated **App Updates** card in Settings with an automatic ID/EN changelog timeline matching the app language, clickable links, download progress ring, and direct GitHub Repository button. Network is only accessed when you tap **Check Updates**.
- **Smart Back Navigation & Exit Confirmation**: Pressing Back closes detail screens first, retraces previously visited tabs (or steps back to Monitor/Devices), and asks for a second Back press via Toast before exiting.
- **Light & Dark Themes (WCAG AA) + ID/EN Language Switch**.

---

## Installation

1. Download `LibreCAN-v1.9.0.apk` from [GitHub Releases](https://github.com/binolus/LibreCAN/releases/latest).
2. Install the signed APK on Android 8.0+ (API 26 or newer).
3. Grant Bluetooth scan/connect permission when prompted (Android 12+ does not require location permission).
4. Power on your `CAN_`, `CEV_`, or `ODM_` charger module and tap **Scan Devices**.

---

## Usage Guide

> Note: The images below are Light Mode UI previews rendered with sample telemetry data (72-90 V, 8-30 A) to illustrate each screen in v1.5.0.

### 1. Scan and Connect to Your Charger

Open the **Devices** tab and tap **Scan Devices**. Modules advertising `CAN_`, `CEV_`, or `ODM_` appear at the top of the list with their MAC address and RSSI signal. Tap **Connect** to open a local BLE GATT session. If your module uses a PIN, LibreCAN unlocks it automatically using your saved per-device PIN (factory default `0000`).

<p align="center">
  <img src="docs/screenshots/01-scan-connect.png" alt="LibreCAN Devices tab showing BLE scan and active connection" width="320" />
</p>

### 2. Monitor Telemetry and Safety Lock

Switch to the **Monitor** tab to read live output voltage, current, power, conversion efficiency, AC input, temperatures, SOC, and session energy (Ah/Wh).

By default, **Read-Only Safety Lock** is turned on when you connect so accidental taps cannot change charger parameters. Turn the lock off when you are ready to toggle output power or modify settings. Turning DC output ON or OFF always asks for confirmation first.

<p align="center">
  <img src="docs/screenshots/02-monitor-safety.png" alt="LibreCAN Monitor tab showing live telemetry, Read-Only Safety Lock, output control, and presets" width="320" />
</p>

### 3. Edit Presets with Sliders and Tune the Fan Curve

Tap a preset slot (1-4) to select it, or edit its voltage and current inside the slider dialog. Use the slider or the `-` / `+` fine-step buttons while watching the live estimated power (`V x A`). No BLE write is sent while dragging; the charger only updates after you tap **Apply**.

The same apply-on-confirm workflow is used for **Two-Stage**, **Power Limit**, **Soft Start** (`5-20 s`), **Delay Shutdown** (`0-600 min`), and the **Fan Curve Editor**. Inside **Fan Curve Editor**, pick a starter profile (*Quiet*, *Balanced*, or *Cool*), switch between the temperature (`UFS`) and current (`AFS`) axes, drag the curve handles or sliders (`LFS`, `MFS`, `UFS`, `AFS`, and Silent ceiling `MUF`), then tap **Apply**.

<p align="center">
  <img src="docs/screenshots/03-sliders-fan-curve.png" alt="LibreCAN Preset slider dialog and interactive Fan Curve Editor" width="620" />
</p>

### 4. Browse Daily and Hourly History (Local SQLite)

While connected, LibreCAN records telemetry locally into an on-device SQLite database (every 5 s during active charging, every 30 s in standby, and immediately on fault changes).

Open the **History** tab to pick a recorded date, switch between `V Out`, `I Out`, `P Out`, `Temp`, and `SOC`, and tap any hourly bar (`00:00-23:59`) to inspect its line chart and timestamped samples. Use **Export CSV** to save a single day or all recorded logs through Android's file picker, or **Delete** to clear a specific date.

<p align="center">
  <img src="docs/screenshots/04-history-sqlite.png" alt="LibreCAN History tab showing daily summary, hourly breakdown, line chart, and sample log" width="320" />
</p>

### 5. Settings and Manual GitHub Updates

Open the **Settings** tab to switch between Light and Dark themes, change the app language (`ID` / `EN`), choose whether **Read-Only Lock on connect** is enabled by default, and configure SQLite log retention (`30 Days`, `90 Days`, or `Keep All`).

To check for a newer release, tap **Check Updates & Changelog**. LibreCAN stays completely offline until you press that button, then fetches release notes and signed APKs from GitHub Releases.

<p align="center">
  <img src="docs/screenshots/05-settings-updates.png" alt="LibreCAN Settings tab and Updates and Changelog screen" width="620" />
</p>

---

## Privacy and Permissions

| Permission | Purpose |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`) & `BLUETOOTH_CONNECT` | Discover and communicate with nearby BLE charger modules on Android 12+. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (`maxSdkVersion="30"`) | Legacy BLE scanning on Android 8-11 only. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS` | Optional. Used only if you enable **Background Monitor & Alerts** in Settings to keep local BLE logging active with the screen off and alert on charging completion or faults. |
| `INTERNET` & `REQUEST_INSTALL_PACKAGES` | Used **only** when you manually open **Settings -> Check Updates & Changelog** to fetch or install a signed release from `github.com/binolus/LibreCAN`. |

LibreCAN contains no analytics SDKs, no crash reporters, no remote debug hooks, and no background network activity.

---

## Building from Source

Requires JDK 21, Android SDK (API 35), and Gradle 8.10.2:

```bash
gradle testDebugUnitTest assembleRelease
```

Release signing reads `keystore.properties` (gitignored):

```properties
storeFile=signing/librecan-release.jks
storePassword=...
keyAlias=librecan
keyPassword=...
```

If `keystore.properties` is not present, release builds fall back to the debug keystore.

### Automated Releases

Pushing a tag matching `v*` triggers `.github/workflows/release.yml`, which runs unit tests, decodes the release keystore from GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), builds the signed APK, and publishes a GitHub Release.

---

## Disclaimer

LibreCAN is an independent clean-room implementation created for interoperability, privacy, and local hardware monitoring. It is not affiliated with or endorsed by Huawei or CAN-Control. Always verify voltage and current limits before enabling high-power DC output.

## License

Copyright (c) 2026 binolus. Licensed under the [GNU General Public License v3.0](LICENSE). Derivative works and redistributed binaries must remain open source under GPL-3.0.
