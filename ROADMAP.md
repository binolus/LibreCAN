# LibreCAN Roadmap

Daftar rencana pengembangan UI/UX dan fitur.

---

## v1.5.0 — UI, Navigasi, Kurva Kipas, Slider, & Riwayat SQLite (Selesai)

- [x] **1. Format Penulisan Rentang Nilai (`-` bukan `..`)** — Seluruh label rentang di UI dan dialog menggunakan `-` (`72-90 V`, `8-30 A`, `300-2700 W`, `5-20 detik`, `0-600 min`, `20-200`, `200-255`, `2-20`, `0.1-3.0`, `50-200`).
- [x] **2. Tab Settings Terpisah** — 4 tab navigasi bawah (`Perangkat`, `Monitor`, `Riwayat`, `Pengaturan`) dengan tema, bahasa, default Kunci Baca-Saja, retensi data lokal, dan info versi.
- [x] **3. Pembaruan Aplikasi Terpisah (Gaya Real-link)** — Kartu & tombol khusus **Pembaruan Aplikasi** di tab Pengaturan yang membuka layar changelog timeline & download ring.
- [x] **4. Editor Kurva Kipas Interaktif** — Grafik `Canvas` dengan titik awal (`LFS`) & puncak (`MFS`) yang bisa digeser, toggle sumbu Suhu (`UFS`) / Arus (`AFS`), plafon Mode Hening (`MUF`), preset 1-tap (*Hening*, *Standar*, *Dingin*), dan tombol **Terapkan**.
- [x] **5. Slider Tegangan, Arus, & Parameter (Apply Saat Klik OK)** — Slider + tombol halus `-` / `+` + preview daya otomatis (`V × A`) pada Preset, Two-Stage, Batas Daya, Soft Start, dan Tunda Mati.
- [x] **6. Riwayat Lokal Per Hari & Per Jam (SQLite)** — Penyimpanan persisten `SQLiteOpenHelper` dengan sampling adaptif, ringkasan harian, bar/tap per jam (`00:00-23:59`), grafik & log detail per jam, retensi otomatis, hapus per tanggal, dan ekspor CSV per hari/semua.

---

## v1.6.0 — Utilitas Harian, Dinamika Modul, & Diagnostik

- [x] **Link ke Repositori GitHub & Full Changelog**: Tombol langsung ke `https://github.com/binolus/LibreCAN` di tab **Setelan** dan tautan klik langsung untuk URL di layar `Pembaruan & Changelog`.
- [x] **Skala Sumbu Arus Kurva Kipas Dinamis**: Batas atas sumbu X mode Arus (`AFS`) pada `FanCurveEditor` mengikuti `cfg.limits.maxCurrent` dari charger yang terhubung.
- [x] **Sinkronisasi Nilai Awal Batas Daya dari Charger**: `state.powerLimitW` di layar Monitor otomatis mengikuti nilai batas daya aktual dari frame `FF`/`FC` saat pertama terhubung.
- [x] **Tampilan Batas Hardware Terdeteksi di Monitor**: Menampilkan rentang aktual modul (`minV-maxV V · minA-maxA A · maxW W`) langsung di header Monitor.
- [x] **Layar Tetap Menyala & Auto-Reconnect**: Toggle Keep Screen On dan sambung otomatis ke charger terakhir di tab **Setelan**.
- [x] **Label Kustom Charger & Preset 1-4**: Alias per alamat MAC charger dan nama kustom tiap slot Preset 1-4 tersimpan lokal di ponsel.
- [x] **Perekaman Background (Foreground Service) + Notifikasi Selesai & Fault**: Layanan latar belakang opsional agar perekaman SQLite tetap berjalan saat layar mati, ditambah notifikasi saat charging cut-off/selesai atau muncul fault.
- [x] **Estimasi Biaya Listrik Lokal (Rp/kWh)**: Pengaturan tarif listrik per kWh di **Setelan** untuk menghitung estimasi biaya per sesi di Monitor dan per hari di Riwayat tanpa internet.
- [x] **Mode Diagnostik BLE (Salin Frame Mentah)**: Ring buffer 25 frame RX terakhir di memori dengan tombol salin log hex aman (tanpa PIN/data pribadi) untuk membantu debugging modul lain di GitHub Issues.

---

## v1.7.0 — Rencana Berikutnya

- [ ] **Navigasi Tombol Back Pintar + Konfirmasi Keluar (Double-Back Toast)**:
  - Saat berada di layar detail (misal `Pembaruan & Changelog`), tombol Back kembali ke tab sebelumnya (`Setelan`) tanpa menutup aplikasi.
  - Saat berpindah antar-tab, tombol Back menelusuri riwayat tab sebelumnya (atau kembali ke `Monitor` saat terhubung / `Perangkat` saat belum terhubung).
  - Saat sudah di layar paling awal (mentok), tekan Back pertama menampilkan Toast `"Tekan kembali sekali lagi untuk keluar"` (`"Press back again to exit"`); tekan Back kedua dalam 2 detik baru menutup aplikasi.
- [ ] **Changelog Bilingual Otomatis Sesuai Bahasa Aplikasi (ID / EN)**:
  - Format catatan rilis GitHub mendukung bagian Bahasa Indonesia dan Bahasa Inggris (serta tautan `Full Changelog` bersama di bawah).
  - Layar `Pembaruan & Changelog` di aplikasi otomatis menampilkan versi **ID** saat bahasa aplikasi Indonesia dan versi **EN** saat bahasa Inggris (tetap fallback rapi untuk rilis lama yang hanya satu bahasa).
