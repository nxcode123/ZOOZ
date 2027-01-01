# ZOOZ — Linux Environment for Android

<p align="center">
  <b>Lingkungan distribusi Linux terisolasi (PRoot) di Android tanpa akses root — dibangun dengan Kotlin, Jetpack Compose, dan engine native Rust.</b>
</p>

<p align="center">
  <a href="https://github.com/nxcode123/ZOOZProject/releases/latest"><img src="https://img.shields.io/badge/version-v1.0.0-blue.svg?style=flat-square&logo=github" alt="Version"></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B%20%28API%2026–35%29-brightgreen.svg?style=flat-square&logo=android" alt="Android"></a>
  <a href="https://github.com/nxcode123/ZOOZProject"><img src="https://img.shields.io/badge/Arch-arm64--v8a%20%7C%20armeabi--v7a-orange.svg?style=flat-square" alt="Architecture"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square" alt="License"></a>
</p>

---

## 📑 Daftar Isi
- [Tentang ZOOZ](#-tentang-zooz)
- [📥 Unduhan & Rilis](#-unduhan--rilis)
- [🚀 Fitur Utama](#-fitur-utama)
- [📱 Tangkapan Layar](#-tangkapan-layar-screenshots)
- [🏗️ Arsitektur & Tech Stack](#️-arsitektur--tech-stack)
- [🛠️ Panduan Build dari Source](#️-panduan-build-dari-source)
- [⚠️ Batasan Sistem](#️-batasan-sistem)
- [🤝 Kontribusi](#-kontribusi)
- [🙏 Atribusi & Open Source](#-atribusi--open-source)
- [⚖️ Lisensi](#️-lisensi)

---

## 🌟 Tentang ZOOZ

**ZOOZ** adalah aplikasi lingkungan Linux berkinerja tinggi untuk perangkat Android. Memanfaatkan teknologi **PRoot** dalam ruang pengguna (*user-space*) dan engine native berbasis **Rust**, ZOOZ memungkinkan Anda menjalankan distribusi Linux lengkap (seperti Ubuntu, Debian, atau Alpine) secara aman tanpa memerlukan akses root. 

Dirancang dengan antarmuka modern Material 3 (Jetpack Compose) dan arsitektur modular yang bersih, ZOOZ menghadirkan pengalaman pengembangan (*development workspace*) portabel langsung dari genggaman Anda.

---

## 📥 Unduhan & Rilis

Dapatkan APK resmi ZOOZ melalui kanal terpercaya di bawah ini:

| Kanal | Tautan | Keterangan |
| :--- | :--- | :--- |
| **GitHub Releases** | [Unduh v1.0.0](https://github.com/nxcode123/ZOOZProject/releases/latest) | Biner resmi terbaru & changelog |
| **NXC Store** | [Kunjungi Toko](https://nxc-store.vercel.app) | Alternatif distribusi aplikasi |

> **⚠️ Catatan Keamanan**: Selalu unduh instalasi APK dari rilis resmi di atas untuk menjamin integritas biner native (`zooz-backend`) dan keamanan perangkat Anda.

---

## 🚀 Fitur Utama

### 1. Lingkungan Linux PRoot Tanpa Root
- Menjalankan distribusi Linux (Ubuntu, Debian, Alpine) di *user-space* tanpa membutuhkan hak akses root.
- Wizard instalasi rootfs (`.tar.xz` / `.tar.gz`) yang interaktif dengan dukungan *backup & restore* snapshot.
- Manajemen direktori dan penyimpanan berbasis Storage Access Framework (`DocumentsProvider`).
- Kustomisasi konfigurasi PRoot mendalam: `Hostname`, `DNS`, `Mount SDCard`, `Link2Symlinks`, dan pembatasan sistem `Seccomp`.

### 2. Terminal PTY Berkinerja Tinggi
- Parser ANSI berkecepatan tinggi berbasis pustaka Rust `vte` dengan ring buffer *zero-alloc* dan event polling via `nix::poll` (interval respons 16 ms).
- Manajemen multi-sesi terminal, bilah tombol khusus tambahan (*extra keys*), serta dukungan penuh untuk keyboard virtual dan eksternal.
- Eksekusi layanan latar belakang (*background service*) untuk menjaga sesi terminal tetap aktif saat aplikasi diminimalkan.

### 3. Code Editor Native
- Text buffer efisien berbasis pustaka Rust `ropey` dengan manajemen *bounded undo/redo* (hingga 500 riwayat).
- *Syntax highlighting* berbasis *viewport-only*, operasi penyimpanan atomik (*atomic save*) menggunakan `BufWriter`, *container switcher*, serta *Smart Unsaved Guard*.
- Dukungan impor ekstensi dan tema kustom (`.vsix` & `.json`).

### 4. Desktop Linux Native (VNC Client)
- Klien RFB/VNC native berperforma tinggi (`vnc-rs`) dengan *Dirty-Rect Partial Copy*, *zero-alloc render loop*, dan pengaturan *adaptive FPS*.
- Kompositor `xfwm4` yang dioptimalkan, dukungan audio PulseAudio, serta navigasi *touchpad* presisi 1/2/3 jari dengan fitur *pinch-to-zoom*.
- Pengalaman penggunaan mouse dan keyboard eksternal yang mulus tanpa kendala *double cursor*.
- 3 Varian Mode Desktop: `Standard`, `Game 2D`, dan `3D / PC [Beta]`.

### 5. Web Browser Multi-Tab
- Dilengkapi pemblokir iklan cerdas berbasis engine Rust `adblock-rust` dengan filter EasyList terintegrasi.
- DevTools native, manajemen unduhan dengan Foreground Service, serta kemampuan pemutaran media di latar belakang.

---

## 📱 Tangkapan Layar (Screenshots)

<p align="center">
  <img width="260" alt="ZOOZ Screenshot 1" src="https://github.com/user-attachments/assets/4959ac4b-5e52-45db-9bf1-9b8473f289f5" />
  <img width="260" alt="ZOOZ Screenshot 2" src="https://github.com/user-attachments/assets/183ed21b-6c00-4c60-9a76-360acd467f33" />
  <img width="260" alt="ZOOZ Screenshot 3" src="https://github.com/user-attachments/assets/09ca12e1-3d05-4f63-8f90-90cc21a54b28" />
</p>

---

## 🏗️ Arsitektur & Tech Stack

ZOOZ dibangun di atas fondasi teknologi modern untuk menjamin performa, skalabilitas, dan stabilitas:

- **Clean Architecture & Modularization**: Menerapkan *Feature-based Modularization* untuk pemisahan tanggung jawab yang jelas:
  - Core Modules: `:app`, `:core:common`, `:core:container`, `:core:nativebridge`, `:core:testing`, `:core:ui`
  - Feature Modules: `:feature:browser`, `:feature:editor`, `:feature:gui`, `:feature:home`, `:feature:settings`, `:feature:terminal`, `:feature:wizard`
- **UI & Design System**: Kotlin + Jetpack Compose Material 3 dengan palet warna *Dark Slate Glass* (`#0B0F17` / `#141A24`) yang dioptimalkan untuk kenyamanan visual dan efisiensi daya.
- **Native Backend (Rust)**: Pustaka core (`native/crates/zooz-backend`) yang dikompilasi khusus untuk arsitektur `arm64-v8a` dan `armeabi-v7a` dengan dukungan penuh *16 KB ELF page alignment*.

---

## 🛠️ Panduan Build dari Source

### Prasyarat Sistem
Pastikan perangkat pengembangan Anda telah terinstal:
- Android Studio & JDK 17
- Android SDK (`Compile SDK 35`, `Target SDK 35`, `Min SDK 26`)
- Rust Toolchain (stable) dengan target silang:
  ```bash
  rustup target add aarch64-linux-android armv7-linux-androideabi
  ```
- `cargo-ndk` dan Android NDK yang mendukung *16 KB page alignment*.

### Langkah Kompilasi & Pengujian
1. **Clone Repositori**:
   ```bash
   git clone https://github.com/nxcode123/ZOOZProject.git
   cd ZOOZProject
   ```

2. **Menjalankan Unit Test Backend Rust**:
   ```bash
   cargo test --package zooz_backend
   ```

3. **Membangun Debug APK via Gradle**:
   ```bash
   ./gradlew :app:assembleDebug
   ```

---

## ⚠️ Batasan Sistem

Karena ZOOZ beroperasi di atas lingkungan PRoot *user-space*:
- **Tidak Memerlukan Root**: Aplikasi berjalan sepenuhnya di ruang pengguna standar Android.
- **Keterbatasan Daemon**: Daemon tingkat kernel penuh seperti `systemd` standar atau container Docker (*daemon socket* langsung) tidak didukung secara penuh karena keterbatasan akses kernel Android.

---

## 🤝 Kontribusi

Kami sangat menyambut kontribusi dari komunitas pengembang! Jika Anda ingin melaporkan *bug*, mengajukan fitur, atau mengirimkan *pull request*:
1. Fork repositori ini.
2. Buat branch fitur baru (`git checkout -b feature/FiturBaru`).
3. Commit perubahan Anda (`git commit -m 'Menambahkan FiturBaru'`).
4. Push ke branch (`git push origin feature/FiturBaru`).
5. Buat Pull Request baru.

---

## 🙏 Atribusi & Open Source

ZOOZ dibangun di atas kerja keras proyek *open-source* luar biasa berikut:

| Pustaka / Komponen | Lisensi | Deskripsi |
| :--- | :--- | :--- |
| **PRoot** | GPLv2+ | User-space chroot/bind-mount utility |
| **BusyBox** | GPLv2 | Standard Unix utilities |
| **vnc-rs** | MIT / Apache-2.0 | Native Rust RFB/VNC client implementation |
| **adblock-rust** | MPL-2.0 | Fast content blocking engine |
| **ropey** | MIT | Thread-safe UTF-8 text rope library |
| **tar / flate2 / xz2** | MIT / Apache-2.0 | Rust archive & compression utilities |
| **Jetpack Compose & AndroidX** | Apache-2.0 | Modern Android UI & core libraries |
| **Apache Commons Compress** | Apache-2.0 | Java compression/archive library |
| **XZ for Java** | Public Domain | Java XZ compression library |

- **Distribusi Image Linux**: Disediakan oleh [Linux Containers](https://images.linuxcontainers.org/) dengan infrastruktur oleh [Zabbly](https://zabbly.com/).
- **Sumber Ekstensi .vsix**: [Open VSX Registry](https://open-vsx.org/) & [VSIX Download](https://vsixdownload.tech/).

---

## ⚖️ Lisensi

Proyek ini dilisensikan di bawah [GNU General Public License v3.0 (GPLv3)](LICENSE).

<p align="center">
  <b>Kabeh Dulur | All U Need | NXC Dev</b>
</p>
