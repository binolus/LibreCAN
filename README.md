# LibreCAN

Clean-room, lightweight native Android controller (Kotlin + Jetpack Compose) for `CAN_`, `CEV_`, and `ODM_` BLE charger modules (72–90 V / 8–30 A default profile).

Built to replace bloated mini-app wrappers with a fast, transparent, telemetry-free native app (~1.1 MB signed release APK).

## Features

- **Direct BLE GATT control**: connects to service `0xFFF0` (`FFF2` write / `FFF1` notify, MTU `265`, 100 ms command pacing) with zero cloud relay.
- **72–90 V / 8–30 A live telemetry**: output V/A/W/efficiency, AC input V/A/W, temperatures, SOC, session Ah/Wh, and total kWh.
- **Fault bitmask decoder**: human-readable Huawei `HW48XX` and ZTE `ZX48XX` warnings (never color-only) plus tab badge indicator.
- **Safety-first UX**: Read-Only Safety Lock enabled by default on connect, confirmation dialog before output toggle, and bounded preset editing.
- **Two-Stage Charging & Soft Start**: slider controls (`F858`/`F857` two-stage and `F961` soft start 5-20 s) applying only on OK/Save.
- **Interactive Fan Curve Editor**: visual estimated curve (`LFS` 20-200, `MFS` 200-255, `UFS` 2-20, `AFS` 0.1-3.0, Silent `MUF` 50-200) with draggable handles, 1-tap presets, and Apply confirmation.
- **Local SQLite Daily/Hourly History & CSV Export**: persistent `SQLiteOpenHelper` log grouped by local calendar day and hour (`00:00-23:59`), retention controls, and Android SAF CSV export.
- **Dedicated Settings & Real-link style GitHub Updater**: 4-tab layout (`Devices`, `Monitor`, `History`, `Settings`) with a standalone **App Updates** card opening the changelog timeline and animated download ring.
- **Light & Dark themes (WCAG AA) + ID/EN language switcher**.

## Permissions

- `BLUETOOTH_SCAN` (`neverForLocation`) and `BLUETOOTH_CONNECT` (Android 12+)
- Legacy `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` capped at `maxSdkVersion="30"`
- `INTERNET` and `REQUEST_INSTALL_PACKAGES` used **solely** when the user opens **Updates & Changelog** to check/download a signed release from GitHub Releases.

No GPS upload, no analytics, no remote debug hooks, no third-party ad/map SDKs.

## Local Build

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

If `keystore.properties` is absent, release builds fall back to the debug keystore.

## GitHub Release Automation

Push a tag matching `v*` to trigger `.github/workflows/release.yml`, which runs unit tests, builds a signed APK, and publishes a GitHub Release.

Required repository secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## License & Notice

Clean-room interoperability implementation. Not affiliated with Huawei or CAN-Control.
