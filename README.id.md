# LibreCAN

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Aplikasi Android native 1,19 MB untuk mengontrol modul charger BLE CAN / Huawei. Tanpa telemetri cloud, tanpa pelacakan GPS, tanpa bloat mini-app.**

[![Rilis Terbaru](https://img.shields.io/github/v/release/binolus/LibreCAN?style=flat-square&color=0070D5)](https://github.com/binolus/LibreCAN/releases/latest)
[![Ukuran APK](https://img.shields.io/badge/Ukuran_APK-1.19_MB-137333?style=flat-square)](https://github.com/binolus/LibreCAN/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26)-262626?style=flat-square)](#cara-pasang)
[![Telemetri](https://img.shields.io/badge/Telemetri_Cloud-Nihil-137333?style=flat-square)](#privasi-dan-izin)
[![Lisensi: GPL v3](https://img.shields.io/badge/Lisensi-GPLv3-262626?style=flat-square)](LICENSE)

<p align="center">
  <a href="docs/preview/librecan-v150-portrait.mp4">
    <img src="docs/preview/librecan-v150-preview.gif" alt="Pratinjau animasi portrait LibreCAN v1.5.0" width="300" />
  </a>
  <br />
  <sub>Pratinjau UI Mode Terang 15 detik (data contoh 72-90 V / 8-30 A). <a href="docs/preview/librecan-v150-portrait.mp4">Tonton MP4 penuh 1080x1920 (2,0 MB)</a></sub>
</p>

---

## Latar Belakang

Hasil analisis statis terhadap APK asli `CAN-Control` (`com.cxjdwx.cancontrol` v2.2.6, **103,37 MB**) menunjukkan bahwa hanya **0,63 MB** (0,6%) yang merupakan kode aplikasi charger. Sisanya adalah kontainer WeChat Mini Program (Tencent Donut/SaaA) yang membawa mesin XWeb, V8, Skia, runtime iklan, dan aset Tencent Maps.

Saat dibuka, aplikasi asli tersebut juga:
- membuat akun tamu anonim ke server jarak jauh meski pengguna tidak pernah login,
- menjaga koneksi WebSocket tetap terbuka ke `cancontrol.cn`,
- mengambil koordinat GPS ponsel lalu menyisipkannya ke paket data BLE sebelum diunggah, serta
- meminta 25 izin Android termasuk kontak, kamera, mikrofon, dan status telepon.

**LibreCAN** ditulis ulang dari nol (clean-room) memakai Android native Kotlin + Jetpack Compose, berfokus penuh pada komunikasi BLE lokal.

### Perbandingan Terukur

| Aspek | Aplikasi Asli (v2.2.6) | LibreCAN (v1.9.0) |
|---|---|---|
| Arsitektur | WeChat Mini Program di kontainer Tencent SaaA | Android Native (Kotlin + Jetpack Compose) |
| Ukuran APK Release | 103,37 MB | **1,19 MB** (98,8% lebih kecil) |
| Izin Android | 25 izin (kontak, kamera, mikrofon, status telepon, dll.) | BLE Scan (`neverForLocation`), BLE Connect, pantau latar opsional, dan updater GitHub manual |
| Koneksi Cloud / WebSocket | Selalu terhubung ke `wss://cancontrol.cn` | **Tidak ada** |
| Pengumpulan Lokasi GPS | Mengambil GPS WGS84 dan mengunggah ke server | **Tidak ada** |
| Riwayat Pengisian | Tersimpan di server cloud | SQLite lokal bawaan Android (per hari & per jam) + ekspor CSV |

---

## Fitur Utama

- **Kontrol BLE GATT Langsung**: Memindai dan terhubung ke modul `CAN_`, `CEV_`, dan `ODM_` lewat service `0xFFF0` (`FFF2` write, `FFF1` notify, MTU `265`, jeda antrean `100 ms`). Mendukung auto-login PIN tersimpan per perangkat (default pabrik `0000`) dengan deteksi prefix `FF` / `A0` otomatis.
- **Telemetri Real-Time & Estimasi Waktu Cas (ETA)**: Tampilan angka tabular untuk tegangan, arus, daya, dan efisiensi output, ditambah input AC (V/A/W), suhu keluar/masuk, `Est. SOC` tegangan modul, energi sesi (Ah/Wh), total kWh, serta estimasi waktu selesai dual-mode (Otomatis dengan kompensasi fase CV maupun Presisi berbasis SOC awal motor dikurangi Ah riil masuk).
- **Kontrol Berbasis Keselamatan**:
  - **Kunci Baca-Saja** aktif otomatis saat baru terhubung (bisa diatur di Setelan).
  - Dialog konfirmasi sebelum menyalakan atau mematikan output DC.
  - **Slider dengan tombol halus `-` / `+`** dan preview daya otomatis (`V x A`) untuk Preset 1-4, pengisian **Two-Stage**, **Batas Daya**, **Soft Start** (`5-20 detik`), dan **Tunda Mati** (`0-600 min`). Tidak ada perintah BLE yang terkirim selama menggeser; perubahan hanya dikirim saat tombol **OK / Terapkan** ditekan.
- **Editor Kurva Kipas Interaktif**: Grafik estimasi kurva kipas (`LFS` 20-200, `MFS` 200-255, `UFS` 2-20, `AFS` 0.1-3.0 dengan sumbu arus dinamis mengikuti batas modul, dan plafon Mode Hening `MUF` 50-200) dengan titik yang bisa digeser, pilihan sumbu Suhu/Arus, serta preset 1-tap (*Hening*, *Standar*, *Dingin*).
- **Decoder Peringatan Fault**: Menerjemahkan bitmask gangguan Huawei `HW48XX` dan ZTE `ZX48XX` menjadi teks peringatan bahasa Indonesia/Inggris yang jelas beserta dot indikator di tab Monitor.
- **Riwayat Lokal Per Sesi Charge & Harian (SQLite) + Estimasi Biaya**: Perekaman adaptif lokal (tiap 5 detik saat mengisi aktif, 30 detik saat standby, dan segera saat status fault berubah). Beralih antara tampilan **Per Sesi** (segmentasi sesi fisik otomatis dengan grafik 1 sesi penuh, hapus & ekspor CSV per sesi) dan **Harian** (`00:00-23:59`, anti double-count saat reconnect), estimasi biaya listrik (`Rp/kWh`), serta retensi (`30 Hari` / `90 Hari` / `Semua`).
- **Pantau di Latar & Notifikasi (Opsional)**: Layanan foreground lokal agar log SQLite tetap berjalan saat layar mati, disertai notifikasi saat pengisian selesai/cut-off atau muncul gangguan.
- **Label Kustom, Keep Screen On, Auto-Reconnect, & Diagnostik BLE**: Simpan alias charger dan nama Preset 1-4 di HP, aktifkan layar tetap menyala dan sambung otomatis, serta salin 25 frame hex RX terakhir (tanpa PIN/GPS) untuk laporan bug.
- **Pembaruan GitHub Manual & Changelog Bilingual (ID/EN)**: Kartu **Pembaruan Aplikasi** terpisah di tab **Setelan** dengan timeline changelog otomatis mengikuti bahasa aplikasi (ID/EN), link klik langsung, tombol **Buka Repositori GitHub**, dan indikator unduhan. Internet hanya dipakai saat kamu menekan **Cek Pembaruan & Changelog**.
- **Navigasi Tombol Back Pintar & Konfirmasi Keluar**: Tombol Back menutup layar detail lebih dulu, menelusuri riwayat tab sebelumnya (atau kembali ke Monitor/Perangkat), lalu menampilkan konfirmasi Toast tekan kembali sekali lagi sebelum menutup aplikasi.
- **Tema Terang & Gelap (WCAG AA) + Pilihan Bahasa ID/EN**.

---

## Cara Pasang

1. Unduh `LibreCAN-v1.9.0.apk` dari halaman [GitHub Releases](https://github.com/binolus/LibreCAN/releases/latest).
2. Pasang APK bertanda tangan di Android 8.0 ke atas (API 26+).
3. Berikan izin Bluetooth saat diminta (di Android 12+ tidak meminta izin lokasi).
4. Nyalakan modul charger `CAN_`, `CEV_`, atau `ODM_` lalu tekan **Pindai Perangkat**.

---

## Panduan Pemakaian

> Catatan: Gambar di bawah ini adalah pratinjau antarmuka Mode Terang dengan data contoh (72-90 V, 8-30 A) untuk menggambarkan alur pemakaian LibreCAN v1.5.0.

### 1. Pindai dan Hubungkan ke Charger

Buka tab **Perangkat** lalu tekan **Pindai Perangkat**. Modul dengan nama `CAN_`, `CEV_`, atau `ODM_` akan tampil di daftar atas lengkap dengan alamat MAC dan kekuatan sinyal (dBm). Tekan **Hubungkan** untuk membuka koneksi BLE lokal. Jika modul memakai PIN, LibreCAN akan login otomatis memakai PIN tersimpan per perangkat (default pabrik `0000`).

<p align="center">
  <img src="docs/screenshots/01-scan-connect.png" alt="Tab Perangkat LibreCAN menampilkan pemindaian BLE dan status terhubung" width="320" />
</p>

### 2. Pantau Telemetri dan Kunci Keselamatan

Buka tab **Monitor** untuk melihat tegangan, arus, daya, efisiensi konversi, input AC, suhu, SOC, dan energi sesi (Ah/Wh) secara real-time.

Secara bawaan, **Kunci Baca-Saja** aktif saat baru terhubung agar sentuhan tidak sengaja tidak mengubah setelan charger. Matikan kunci ini ketika kamu siap menyalakan/mematikan output atau mengubah parameter. Tombol nyalakan/matikan output DC juga selalu meminta konfirmasi sebelum mengirim perintah.

<p align="center">
  <img src="docs/screenshots/02-monitor-safety.png" alt="Tab Monitor LibreCAN menampilkan telemetri real-time, Kunci Baca-Saja, tombol output, dan preset" width="320" />
</p>

### 3. Atur Preset dengan Slider dan Editor Kurva Kipas

Tekan salah satu slot preset (1-4) untuk memilihnya, atau ubah tegangan dan arusnya melalui dialog slider. Geser slider atau gunakan tombol halus `-` / `+` sambil memantau estimasi daya (`V x A`). Tidak ada perintah BLE yang terkirim saat kamu menggeser; perubahan baru dikirim ke charger saat tombol **Apply / Terapkan** ditekan.

Alur konfirmasi yang sama berlaku untuk **Two-Stage**, **Batas Daya**, **Soft Start** (`5-20 detik`), **Tunda Mati** (`0-600 min`), serta **Editor Kurva Kipas**. Di dalam **Editor Kurva Kipas**, pilih profil cepat (*Hening*, *Standar*, atau *Dingin*), ganti sumbu suhu (`UFS`) atau arus (`AFS`), geser titik grafik atau slider (`LFS`, `MFS`, `UFS`, `AFS`, dan batas Mode Hening `MUF`), lalu tekan **Apply / Terapkan**.

<p align="center">
  <img src="docs/screenshots/03-sliders-fan-curve.png" alt="Dialog slider Preset dan Editor Kurva Kipas interaktif di LibreCAN" width="620" />
</p>

### 4. Lihat Riwayat Per Hari dan Per Jam (SQLite Lokal)

Selama terhubung, LibreCAN mencatat telemetri langsung ke database SQLite lokal di ponsel (tiap 5 detik saat mengisi aktif, 30 detik saat standby, dan langsung saat status fault berubah).

Buka tab **Riwayat** untuk memilih tanggal, mengganti metrik (`V Out`, `I Out`, `P Out`, `Temp`, `SOC`), lalu tekan batang jam mana saja (`00:00-23:59`) untuk melihat grafik garis serta log per sampelnya. Gunakan **Export CSV** untuk menyimpan log harian atau keseluruhan ke penyimpanan ponsel, atau **Delete** untuk menghapus satu tanggal.

<p align="center">
  <img src="docs/screenshots/04-history-sqlite.png" alt="Tab Riwayat LibreCAN menampilkan ringkasan harian, rincian per jam, grafik garis, dan log sampel" width="320" />
</p>

### 5. Setelan dan Pembaruan GitHub Manual

Buka tab **Setelan** untuk mengganti tema Terang/Gelap, memilih bahasa (`ID` / `EN`), mengatur apakah **Kunci Baca-Saja saat konek** aktif otomatis, serta menentukan retensi log SQLite lokal (`30 Hari`, `90 Hari`, atau `Semua`).

Untuk memeriksa versi terbaru, tekan **Cek Pembaruan & Changelog**. LibreCAN tetap offline sepenuhnya sampai kamu menekan tombol tersebut untuk memeriksa rilis dan memasang APK bertanda tangan dari GitHub Releases.

<p align="center">
  <img src="docs/screenshots/05-settings-updates.png" alt="Tab Setelan LibreCAN dan layar Pembaruan serta Changelog" width="620" />
</p>

---

## Privasi dan Izin

| Izin | Kegunaan |
|---|---|
| `BLUETOOTH_SCAN` (`neverForLocation`) & `BLUETOOTH_CONNECT` | Memindai dan berkomunikasi dengan modul charger BLE di Android 12+. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (`maxSdkVersion="30"`) | Khusus kompatibilitas pemindaian BLE di Android 8-11. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS` | Opsional. Dipakai hanya jika kamu mengaktifkan **Pantau di Latar & Notifikasi** di Setelan agar log BLE tetap terekam saat layar mati serta memberi notifikasi selesai/fault. |
| `INTERNET` & `REQUEST_INSTALL_PACKAGES` | Dipakai **hanya** saat kamu membuka **Setelan -> Cek Pembaruan & Changelog** untuk memeriksa atau memasang rilis resmi dari `github.com/binolus/LibreCAN`. |

LibreCAN tidak menyertakan SDK analitik, pelapor crash, remote debug hook, maupun koneksi jaringan di latar belakang.

---

## Build dari Source Code

Membutuhkan JDK 21, Android SDK (API 35), dan Gradle 8.10.2:

```bash
gradle testDebugUnitTest assembleRelease
```

Signing release membaca file lokal `keystore.properties` (diabaikan oleh Git):

```properties
storeFile=signing/librecan-release.jks
storePassword=...
keyAlias=librecan
keyPassword=...
```

Jika `keystore.properties` tidak tersedia, build release otomatis menggunakan keystore debug.

### Rilis Otomatis via GitHub Actions

Push tag dengan format `v*` akan memicu `.github/workflows/release.yml` untuk menjalankan unit test, mendekode keystore dari GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), membangun APK bertanda tangan, dan menerbitkan GitHub Release.

---

## Catatan

LibreCAN adalah implementasi clean-room independen untuk interoperabilitas, privasi, dan pemantauan hardware lokal. Aplikasi ini tidak berafiliasi dengan Huawei maupun CAN-Control. Selalu periksa batas tegangan dan arus baterai sebelum mengaktifkan output daya tinggi.

## Lisensi

Hak cipta (c) 2026 binolus. Dilisensikan di bawah [GNU General Public License v3.0](LICENSE). Karya turunan dan distribusi ulang aplikasi wajib tetap terbuka (open source) di bawah lisensi GPL-3.0.
