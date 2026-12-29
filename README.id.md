# LibreCAN

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Aplikasi Android native 1,30 MB untuk charger EV Huawei (`CAN-Control` & `HW Smart Charger`). 100% BLE lokal, tanpa telemetri cloud, tanpa GPS.**

[![Rilis Terbaru](https://img.shields.io/github/v/release/binolus/LibreCAN?style=flat-square&color=0070D5)](https://github.com/binolus/LibreCAN/releases/latest)
[![Ukuran APK](https://img.shields.io/badge/Ukuran_APK-1.30_MB-137333?style=flat-square)](https://github.com/binolus/LibreCAN/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-262626?style=flat-square)](#cara-pasang)
[![Telemetri](https://img.shields.io/badge/Telemetri_Cloud-Nihil-137333?style=flat-square)](#privasi-dan-izin)
[![Lisensi: GPL v3](https://img.shields.io/badge/Lisensi-GPLv3-262626?style=flat-square)](LICENSE)

<p align="center">
  <a href="docs/preview/librecan-v150-portrait.mp4">
    <img src="docs/preview/librecan-v150-preview.gif" alt="Pratinjau UI portrait LibreCAN" width="280" />
  </a>
  <br />
  <sub>Pratinjau UI 15 detik. <a href="docs/preview/librecan-v150-portrait.mp4">Tonton MP4 penuh 1080x1920 (2,0 MB)</a></sub>
</p>

---

## Kenapa LibreCAN

Aplikasi bawaan modul BLE charger Huawei umumnya berat, mengirim telemetri ke server, atau repot saat menyambung ulang. LibreCAN ditulis ulang dari nol dengan Kotlin + Jetpack Compose khusus untuk kontrol BLE lokal.

| | CAN-Control (v2.2.6) | HW Smart Charger | LibreCAN (v2.3) |
|---|---|---|---|
| **Ukuran APK** | 103,37 MB (WeChat Mini Program) | 9,46 MB (Flutter + HMS ScanKit) | **1,30 MB** (Native Kotlin) |
| **Cloud / GPS** | WebSocket `cancontrol.cn` + unggah GPS | Panggil API `niub.cc` | **Tidak ada** |
| **Koneksi** | Pindai BLE (`FFF0`) | Harus scan QR layar tiap buka app | **Auto-deteksi BLE + Auto-Reconnect** (opsional tempel MAC/QR) |
| **Izin** | 25 izin (kamera, kontak, mik, GPS) | Kamera, penyimpanan, Bluetooth | BLE saja (+ notif/updater opsional) |
| **Riwayat** | Cloud saja | Tidak ada | **SQLite lokal** (per sesi & harian) + CSV |

---

## Fitur Utama

- **BLE Multi-Protokol**: Mendeteksi otomatis `CAN-Control` (`CAN_`, `CEV_`, `ODM_` di `0xFFF0`) dan `HW Smart Charger` (`HWCDQBLE_NIUB` / Mfg `0x6666` di `0xFFE1`), serta membaca batas tegangan, arus, dan daya langsung dari firmware charger.
- **Telemetri Live & kWh DC/AC**: Tegangan, arus, daya, frekuensi, efisiensi, dua suhu, `Est. SOC` + visual baterai animasi, akumulasi **kWh DC & AC**, estimasi biaya listrik (`Rp/kWh` berbasis AC), serta **Est. Selesai** (Otomatis atau Presisi SOC motor yang tetap tersimpan saat reconnect).
- **Kontrol Aman**: **Kunci Baca-Saja** aktif saat konek, konfirmasi bottom sheet sebelum nyala/mati output, serta bottom sheet slider berskala penggaris (*apply-on-confirm*) untuk **Preset 1-4**, **Two-Stage**, **Batas Daya**, **Soft Start**, dan **Mati Otomatis Saat Cutoff** (jalan mandiri di firmware charger).
- **Decoder Fault & Riwayat Lokal**: Peringatan `HW48XX`/`ZX48XX` yang mudah dibaca (kuning untuk status wajar seperti `E5`/`E11`, merah untuk gangguan hardware), grafik interaktif geser/ketuk mode **Per Sesi** & **Harian**, perekaman latar belakang opsional + notifikasi selesai/fault, dan ekspor CSV.
- **Lainnya**: Label kustom perangkat & preset, Editor Kurva Kipas PWM opsional (CAN-Control), salin log diagnostik BLE, tema Terang/Gelap, bahasa ID/EN, dan updater GitHub Releases di dalam aplikasi.

---

## Cara Pasang

1. Unduh `LibreCAN-v2.3.apk` di [GitHub Releases](https://github.com/binolus/LibreCAN/releases/latest).
2. Pasang di Android 8.0+ (API 26+) dan izinkan Bluetooth (Android 12+ tidak meminta izin lokasi).
3. Nyalakan charger `CAN_`/`CEV_`/`ODM_` atau `HWCDQBLE_NIUB`, lalu tekan **Pindai Perangkat** (atau tempel alamat MAC / teks QR lewat **Hubungkan via MAC / Teks QR**).

<details>
<summary><strong>Tangkapan Layar & Panduan Singkat</strong></summary>

<br />

1. **Pindai & Hubungkan**: Buka tab **Perangkat** -> **Pindai Perangkat**, lalu pilih modul `CAN` atau `HWCDQ`. PIN (`0000` default) atau sandi MD5 terbuka otomatis; aktifkan **Auto-Reconnect** di Setelan agar langsung sambung otomatis berikutnya.
<p align="center"><img src="docs/screenshots/01-scan-connect.png" alt="Tab Perangkat" width="280" /></p>

2. **Monitor & Kunci Baca-Saja**: Pantau V/A/W, kWh DC/AC, suhu, dan estimasi selesai. Matikan **Kunci Baca-Saja** saat ingin menyalakan/mematikan output atau mengubah setelan.
<p align="center"><img src="docs/screenshots/02-monitor-safety.png" alt="Tab Monitor" width="280" /></p>

3. **Slider & Kurva Kipas Opsional**: Ketuk Preset (1-4) atau Mode Pengisian untuk mengatur lewat slider dan tombol `-`/`+`. Perintah BLE baru dikirim saat tombol **OK / Simpan** ditekan.
<p align="center"><img src="docs/screenshots/03-sliders-fan-curve.png" alt="Slider Preset dan Editor Kurva Kipas" width="560" /></p>

4. **Riwayat Lokal SQLite**: Pilih tampilan **Per Sesi** atau **Harian**, geser/ketuk grafik, cek detail status/fault, atau ekspor CSV.
<p align="center"><img src="docs/screenshots/04-history-sqlite.png" alt="Tab Riwayat" width="280" /></p>

5. **Setelan & Pembaruan**: Atur tema Terang/Gelap, bahasa ID/EN, Auto-Reconnect, tarif listrik, pantau latar, serta pembaruan dari GitHub Releases.
<p align="center"><img src="docs/screenshots/05-settings-updates.png" alt="Tab Setelan dan Layar Pembaruan" width="560" /></p>

</details>

---

## Privasi dan Izin

| Izin | Kegunaan |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` | Pemindaian dan kontrol BLE lokal (Android 12+). |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (`<= API 30`) | Khusus pemindaian BLE di Android 8-11. |
| `FOREGROUND_SERVICE*`, `POST_NOTIFICATIONS` | Opsional untuk perekaman latar belakang dan notifikasi selesai/fault/update. |
| `INTERNET`, `REQUEST_INSTALL_PACKAGES` | Hanya untuk cek rilis dan pemasangan APK resmi dari `github.com/binolus/LibreCAN`. |

Tanpa analitik, tanpa pelapor crash, tanpa izin kamera, dan tanpa unggah telemetri.

---

## Build & Lisensi

Membutuhkan JDK 21, Android SDK 35, dan Gradle 8.10.2:

```bash
gradle testDebugUnitTest assembleRelease
```

Signing release membaca `keystore.properties` lokal (diabaikan Git); push tag `v*` otomatis memicu rilis lewat `.github/workflows/release.yml`.

Proyek clean-room independen, tidak berafiliasi dengan Huawei, CAN-Control, maupun HW Smart Charger. Selalu pastikan batas tegangan dan arus aman sebelum menyalakan output DC daya tinggi.

Lisensi [GPL-3.0](LICENSE) © 2026 binolus.
