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

## v1.6.0 — Rencana Berikutnya

- [ ] **Link ke Repositori GitHub**: Tambahkan tombol/tautan klik langsung menuju `https://github.com/binolus/LibreCAN` di tab **Setelan** (membuka browser via `Intent.ACTION_VIEW`), serta tautan klik langsung untuk URL **Full Changelog** di layar `Pembaruan & Changelog`.
- [ ] **Skala Sumbu Arus Kurva Kipas Dinamis**: Sesuaikan batas atas sumbu X mode Arus (`AFS`) pada `FanCurveEditor` mengikuti `cfg.limits.maxCurrent` dari charger yang terhubung (tidak statis `0-30 A`).
- [ ] **Sinkronisasi Nilai Awal Batas Daya dari Charger**: Perbarui tampilan `state.powerLimitW` di layar Monitor secara otomatis mengikuti nilai batas daya aktual dari frame `FF`/`FC` charger saat pertama terhubung.
