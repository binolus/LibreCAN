# LibreCAN

[English](README.md) | [Bahasa Indonesia](README.id.md)

**A 1.14 MB native Android controller for CAN / Huawei BLE charger modules. Zero cloud telemetry, zero GPS tracking, zero mini-app bloat.**

[![Latest Release](https://img.shields.io/github/v/release/binolus/LibreCAN?style=flat-square&color=0070D5)](https://github.com/binolus/LibreCAN/releases/latest)
[![APK Size](https://img.shields.io/badge/APK_Size-1.14_MB-137333?style=flat-square)](https://github.com/binolus/LibreCAN/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-262626?style=flat-square)](#installation)
[![Telemetry](https://img.shields.io/badge/Cloud_Telemetry-None-137333?style=flat-square)](#privacy-and-permissions)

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

| Metric | Stock App (v2.2.6) | LibreCAN (v1.5.0) |
|---|---|---|
| Architecture | WeChat Mini Program in Tencent SaaA container | Native Android (Kotlin + Jetpack Compose) |
| Release APK Size | 103.37 MB | **1.14 MB** (98.9% smaller) |
| Declared Permissions | 25 (contacts, camera, audio, phone state, etc.) | BLE Scan (`neverForLocation`), BLE Connect, optional manual GitHub updater |
| Background Cloud / WebSocket | Always-on `wss://cancontrol.cn` | **None** |
| GPS Location Collection | Reads WGS84 GPS and uploads to server | **None** |
| Local Offline History | Cloud-only | Built-in Android SQLite (daily & hourly) + CSV export |

---

## Features

- **Direct BLE GATT Control**: Scans and connects to `CAN_`, `CEV_`, and `ODM_` modules using service `0xFFF0` (`FFF2` write, `FFF1` notify, MTU `265`, `100 ms` command pacing). Auto-unlocks with saved per-device PIN (factory default `0000`) using `FF` / `A0` handshake detection.
- **Real-Time Telemetry**: Output voltage, current, power, and efficiency in tabular numerals, plus AC input V/A/W, inlet/outlet temperatures, SOC, session Ah/Wh, and cumulative kWh.
- **Safety-First Controls**:
  - Read-Only Safety Lock enabled by default on connect (configurable in Settings).
  - Confirmation dialog before toggling output ON/OFF.
  - Slider controls with fine `-` / `+` buttons and live power preview (`V x A`) for Presets 1-4, Two-Stage charging, Power Limit, Soft Start (`5-20 s`), and Delay Shutdown (`0-600 min`). No BLE commands are sent until you press **Apply / Save**.
- **Interactive Fan Curve Editor**: Visual estimated fan curve (`LFS` 20-200, `MFS` 200-255, `UFS` 2-20, `AFS` 0.1-3.0, and Silent Mode ceiling `MUF` 50-200) with draggable handles, temperature/current axis toggle, and 1-tap presets (Quiet, Balanced, Cool).
- **Readable Fault Decoding**: Decodes Huawei `HW48XX` and ZTE `ZX48XX` fault bitmasks into clear Indonesian/English warnings with a tab indicator badge.
- **Local Daily & Hourly History (SQLite)**: Adaptive local recording (5 s while actively charging, 30 s in standby, immediate on fault change). Browse by calendar day, inspect hourly bars (`00:00-23:59`), view per-hour line charts and sample logs, set retention (`30` / `90` days / `Keep All`), and export CSV via Android Storage Access Framework.
- **Manual GitHub Updates**: Dedicated **App Updates** card in Settings with a changelog timeline and download progress ring. Network is only accessed when you tap **Check Updates**.
- **Light & Dark Themes (WCAG AA) + ID/EN Language Switch**.

---

## Installation

1. Download `LibreCAN-v1.5.0.apk` from [GitHub Releases](https://github.com/binolus/LibreCAN/releases/latest).
2. Install the signed APK on Android 8.0+ (API 26 or newer).
3. Grant Bluetooth scan/connect permission when prompted (Android 12+ does not require location permission).
4. Power on your `CAN_`, `CEV_`, or `ODM_` charger module and tap **Scan Devices**.

---

## Privacy and Permissions

| Permission | Purpose |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`) & `BLUETOOTH_CONNECT` | Discover and communicate with nearby BLE charger modules on Android 12+. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (`maxSdkVersion="30"`) | Legacy BLE scanning on Android 8-11 only. |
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
