<div align="center">

# 📱 PRSocial Bot (Android APK)

**Aplikasi Android berbasis Kotlin + Dual WebView + DOM Injection untuk otomatisasi tugas Follow Instagram di PR.SOCIAL — tanpa Termux, tanpa PC, dan tanpa kalibrasi koordinat layar.**

[![Download APK](https://img.shields.io/badge/Download-APK%20Terbaru-16a34a?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ariftxn/PRSocial-Bot/releases/latest)
[![Platform](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ariftxn/PRSocial-Bot)
[![License: MIT](https://img.shields.io/badge/License-MIT-f97316?style=for-the-badge)](LICENSE)

</div>

---

## ✨ Fitur Utama

| Fitur | Keterangan |
| :--- | :--- |
| **🎯 100% DOM Injection** | Mendeteksi tombol `Mulai`, `Follow`, `Periksa follow saya`, dan `Tugas berikutnya` langsung dari struktur HTML. |
| **🛡️ Anti-Intent Redirect** | Memblokir skema `intent://` agar profil Instagram selalu termuat di dalam aplikasi tanpa error `ERR_UNKNOWN_URL_SCHEME`. |
| **🔐 Persistent Cookie Login** | Cukup login satu kali di tab **1. PR.SOCIAL** dan **2. INSTAGRAM**; sesi login tersimpan otomatis. |
| **⏱️ Jeda Acak Aman** | Menambahkan jeda acak 5–8.5 detik antar-tugas untuk meminimalkan risiko pembatasan akun Instagram. |
| **⚡ Auto-Skip & Auto-Retry** | Otomatis melewati tugas jika *"Semua slot sudah terisi"* dan menekan `Periksa lagi` saat *"Sistem pemeriksaan sedang sibuk"*. |

---

## 🚀 Cara Instalasi & Penggunaan

1. **Unduh APK:** Buka halaman [**Releases Terbaru**](https://github.com/Ariftxn/PRSocial-Bot/releases/latest) dan unduh file **`PRSocial-Bot-v1.0.4.apk`**.
2. **Pasang di Android:** Ketuk file `.apk` yang sudah diunduh dan izinkan pemasangan dari sumber tidak dikenal jika diminta.
3. **Login Kedua Akun:**
   * Buka tab **`1. PR.SOCIAL`** → login ke akun pekerja PR.SOCIAL Anda, lalu atur filter ke **Instagram → Follow**.
   * Buka tab **`2. INSTAGRAM`** → login ke akun Instagram yang digunakan untuk mengerjakan tugas.
4. **Jalankan Otomatisasi:** Kembali ke tab **`1. PR.SOCIAL`** lalu tekan tombol hijau **`MULAI BOT`** di pojok kanan bawah.

---

## ⚠️ Penafian

Gunakan dengan batas wajar (disarankan maksimal 30–50 follow per sesi dengan jeda istirahat) untuk menjaga kesehatan akun Instagram Anda.
