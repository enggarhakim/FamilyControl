# Family Guard

[![CI](https://github.com/enggarhakim/FamilyControl/actions/workflows/ci.yml/badge.svg)](https://github.com/enggarhakim/FamilyControl/actions/workflows/ci.yml)
[![Lisensi: Apache 2.0](https://img.shields.io/badge/lisensi-Apache%202.0-blue.svg)](LICENSE)

Family Guard adalah aplikasi Android sumber terbuka untuk mendampingi anak memakai HP. Pendampingan dilakukan secara terbuka: anak tahu bahwa aplikasi ini terpasang, siapa yang terhubung, dan data apa yang dibagikan.

Satu APK memuat dua peran, yaitu **Orang Tua** dan **Anak**. Peran dipilih saat aplikasi pertama kali dibuka, tetapi akses baru diberikan setelah orang tua masuk ke akunnya atau HP anak dihubungkan dengan kode undangan.

> [!IMPORTANT]
> **Proyek ini masih berupa demo.** Semua data di aplikasi hanya contoh. Versi demo tidak meminta izin Android, tidak membaca data pemakaian HP, dan tidak mengirim apa pun ke internet. Fitur masuk dengan Google, penghubungan HP, pembacaan pemakaian, dan server sudah ditulis dan lulus uji otomatis, tetapi belum dipasang di server sungguhan dan belum diuji di HP fisik. Rinciannya ada di [status proyek](docs/STATUS.md).

![Kumpulan tangkapan layar versi demo Family Guard](docs/screenshots/overview.png)

## Yang bisa dicoba di versi demo

**Sebagai orang tua**

- Melihat contoh ringkasan pemakaian HP hari ini, selama 7 hari terakhir, dan per aplikasi.
- Mengatur batas harian dan waktu istirahat malam. Aturan ini hanya pengingat dan tidak memblokir aplikasi.
- Melihat daftar HP yang terhubung, membuat kode persetujuan, dan mencabut akses HP anak.
- Mencoba alur penghapusan akun beserta data keluarga.

**Sebagai anak**

- Melihat ringkasan pemakaian dan aturan yang berlaku.
- Memeriksa data yang dibagikan kepada orang tua dan data yang tidak pernah diambil.

Pembacaan data pemakaian yang sebenarnya sudah ditulis untuk versi `prod`, tetapi baru bisa dipakai setelah server dipasang. Berbagi layar dan bantuan jarak jauh belum tersedia. Tahap pengembangannya dapat dibaca di [rencana pengembangan](docs/IMPLEMENTATION_PLAN.md).

## Mengunduh APK

APK demo dibuat otomatis setiap kali ada perubahan di cabang `main`.

1. Masuk ke akun GitHub Anda.
2. Buka [halaman CI](https://github.com/enggarhakim/FamilyControl/actions/workflows/ci.yml?query=branch%3Amain), lalu pilih proses terbaru yang bertanda centang hijau.
3. Pada bagian **Artifacts**, unduh `family-guard-debug-apk`.
4. Ekstrak berkas ZIP tersebut untuk mendapatkan `app-demo-debug.apk`.

Aplikasi ini membutuhkan Android 8.0 (API 26) atau yang lebih baru. Jika APK terbaru gagal dipasang, hapus dulu versi lamanya karena setiap APK demo ditandatangani dengan kunci yang berbeda.

## Mencoba di dua HP

1. Salin `app-demo-debug.apk` ke kedua HP, lalu pasang. Android akan meminta Anda mengizinkan pemasangan aplikasi dari sumber tersebut.
2. Di HP pertama, pilih **Saya Orang Tua**, setujui penjelasannya, lalu ketuk **Masuk dengan akun demo**.
3. Di HP kedua, pilih **Saya Anak**, setujui penjelasannya, lalu masukkan kode undangan demo.
4. Ketuk **Ubah keadaan** pada bilah kuning untuk melihat tampilan saat data lengkap, sedang dimuat, kosong, gagal dimuat, tanpa izin, atau tanpa koneksi.
5. Untuk mengganti peran, pilih **Lepas tautan dan ganti peran**. HP anak memerlukan kode persetujuan dari orang tua.

| Kode demo | Kegunaan |
|---|---|
| `482913` | Kode undangan untuk menghubungkan HP anak |
| `111111` | Contoh kode undangan yang sudah kedaluwarsa |
| `246810` | Kode persetujuan untuk melepas tautan HP anak |

Pada versi demo, kedua HP tidak benar-benar terhubung satu sama lain. Untuk menghubungkannya diperlukan server yang disiapkan menurut [panduan server](docs/BACKEND_SETUP.md).

## Privasi

- Family Guard tidak dirancang untuk mengambil isi pesan, kontak, kata sandi, notifikasi, lokasi, riwayat penelusuran, berkas, kamera, atau mikrofon.
- Aplikasi ini tidak memuat iklan atau analitik, dan data pengguna tidak dijual.
- Tidak ada mode tersembunyi. HP anak yang terhubung menampilkan notifikasi tetap.
- Pemakaian HP hanya dibaca setelah anak menyalakan izinnya di pengaturan Android, dan tidak mencakup waktu sebelum HP dihubungkan.
- Ringkasan pemakaian dan riwayat dihapus otomatis setelah 30 hari.
- Jika fitur berbagi layar nanti tersedia, setiap sesinya harus disetujui anak lebih dahulu.

Penjelasan lengkapnya ada di dokumen [privasi](docs/PRIVACY.md) dan [keamanan](docs/SECURITY.md).

## Membangun dari kode sumber

Anda memerlukan JDK 17 atau yang lebih baru (CI memakai JDK 21) dan Android SDK. Keduanya tersedia melalui Android Studio. Di Windows, ganti `./gradlew` dengan `gradlew.bat`.

```bash
git clone https://github.com/enggarhakim/FamilyControl.git
cd FamilyControl
./gradlew :app:assembleDemoDebug
```

APK tersimpan di `app/build/outputs/apk/demo/debug/app-demo-debug.apk`.

`demo` dan `prod` adalah lingkungan aplikasi, bukan peran pengguna. Versi `prod` menolak pendaftaran selama layanannya belum dikonfigurasi.

### Menjalankan pengujian

```bash
./gradlew :core:domain:test             # aturan inti
./gradlew :app:testDemoDebugUnitTest    # alur tampilan dan izin aplikasi, tanpa HP
./gradlew :app:testProdDebugUnitTest    # klien server dan daftar izin
./gradlew :app:lintDemoDebug            # pemeriksaan kode Android
```

Pengujian server dan aturan Firestore memerlukan Node.js 24 dan Java 25:

```bash
cd backend
npm ci
npm test
```

## Teknologi

| Bagian | Teknologi |
|---|---|
| Aplikasi | Kotlin, Jetpack Compose, Material 3, Coroutines, DataStore |
| Server | Cloudflare Workers, Firebase Authentication, Cloud Firestore |
| Target Android | API 36 |
| ID aplikasi | `id.nggr.familycontrol` |

## Struktur proyek

| Folder | Isi |
|---|---|
| `app/` | Aplikasi Android, termasuk versi `demo` dan `prod` |
| `core/domain/` | Aturan inti dalam Kotlin murni |
| `backend/` | Server Cloudflare Workers, aturan Firestore, dan pengujiannya |
| `docs/` | Dokumentasi dan tangkapan layar |

## Dokumentasi

Dokumen teknis berikut masih ditulis dalam bahasa Inggris.

| Dokumen | Isi |
|---|---|
| [Status](docs/STATUS.md) | Bagian yang sudah selesai dan yang belum diuji |
| [Rencana pengembangan](docs/IMPLEMENTATION_PLAN.md) | Tahapan proyek dan syarat setiap tahap |
| [Arsitektur](docs/ARCHITECTURE.md) | Susunan kode, peran, dan server |
| [Keputusan teknis](docs/DECISIONS.md) | Pilihan teknis beserta alasannya |
| [Privasi](docs/PRIVACY.md) | Data yang disimpan, tujuannya, dan masa simpannya |
| [Keamanan](docs/SECURITY.md) | Ancaman, pengamanan, dan keterbatasan |
| [Pengujian](docs/TESTING.md) | Uji otomatis dan uji manual di dua HP |
| [Panduan server](docs/BACKEND_SETUP.md) | Penyiapan Firebase dan Cloudflare |
| [Rilis](docs/RELEASE.md) | Langkah merilis aplikasi |
| [Referensi](docs/REFERENCES.md) | Sumber yang dipakai |

## Lisensi

Proyek ini memakai [Lisensi Apache 2.0](LICENSE). Anda boleh memakai, mengubah, dan menyebarluaskannya, termasuk untuk keperluan komersial, selama menyertakan lisensi dan atribusi dalam berkas [NOTICE](NOTICE). Atribusi tersebut mencantumkan Enggar Hakim ([@enggarhakim](https://github.com/enggarhakim)) dan repositori ini sebagai sumbernya.
