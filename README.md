# ZOOZ — Linux Environment for Android

Lingkungan distribusi Linux terisolasi (PRoot) di Android tanpa akses root — dibangun dengan Kotlin, Jetpack Compose, dan engine native Rust.

[[https://img.shields.io/badge/version-v1.0.0-blue.svg]](https://github.com/nxcode123/ZOOZProject/releases/latest)
[[https://img.shields.io/badge/Android-8.0%2B%20%28API%2026–35%29-brightgreen.svg]](https://developer.android.com)
[[https://img.shields.io/badge/Arch-arm64--v8a%20%7C%20armeabi--v7a-orange.svg]](https://github.com/nxcode123/ZOOZProject)
[[https://img.shields.io/badge/License-GPLv3-blue.svg]](LICENSE)

## 📥 Unduhan

Dapatkan APK resmi ZOOZ melalui tautan di bawah ini:
- **GitHub Releases**: [https://github.com/nxcode123/ZOOZProject/releases/latest](https://github.com/nxcode123/ZOOZProject/releases/latest)
- **NXC Store**: [https://nxc-store.vercel.app](https://nxc-store.vercel.app)

> **Catatan Penting**: Selalu unduh aplikasi dari rilis resmi di atas untuk memastikan keamanan dan integritas biner native yang dikompilasi.

## 🚀 Fitur Utama

1. **Lingkungan Linux PRoot Tanpa Root**
   - Menjalankan distribusi Linux (Ubuntu/Debian/Alpine) di ruang pengguna (user-space) tanpa memerlukan akses root.
   - Instalasi arsip rootfs (`.tar.xz` / `.tar.gz`) dengan wizard interaktif, fitur backup & restore snapshot, serta Storage Access Framework (`DocumentsProvider`).
   - Kustomisasi konfigurasi PRoot: `Hostname`, `DNS`, `Mount SDCard`, `Link2Symlinks`, dan `Seccomp`.

2. **Terminal PTY Berkinerja Tinggi**
   - Parser ANSI berbasis Rust (`vte`) dengan ring buffer zero-alloc dan event polling menggunakan `nix::poll` (interval 16 ms).
   - Dukungan multi-sesi terminal, bilah tombol khusus tambahan (extra keys), serta dukungan penuh untuk keyboard virtual dan eksternal.
   - Sesi terminal tetap berjalan di latar belakang (background service).

3. **Code Editor Native**
   - Text buffer berbasis pustaka Rust `ropey` dengan sistem bounded undo/redo (hingga 500 riwayat).
   - Syntax highlighting viewport-only yang sangat efisien, atomic save menggunakan `BufWriter`, container switcher, serta Smart Unsaved Guard.
   - Mendukung impor ekstensi dan tema kustom (`.vsix` & `.json`).

4. **Desktop Linux Native**
   - Klien RFB/VNC native (`vnc-rs`) dengan *Dirty-Rect Partial Copy*, zero-alloc render loop, dan pengaturan *adaptive FPS*.
   - Kompositor `xfwm4` dioptimalkan, dukungan audio PulseAudio, touchpad presisi 1/2/3 jari beserta fitur *pinch-to-zoom*.
   - Penggunaan mouse dan keyboard eksternal tanpa masalah *double cursor*.
   - 3 Varian Mode Desktop: `Standard`, `Game 2D`, dan `3D / PC [Beta]`.

5. **Web Browser Multi-Tab**
   - Dilengkapi pemblokir iklan berbasis engine Rust `adblock-rust` dengan filter EasyList.
   - DevTools native terintegrasi, manajemen unduhan via Foreground Service, serta kemampuan pemutaran media di latar belakang.

## 📱 Tangkapan Layar (Screenshots)

<p align="center">
  <img width="260" alt="ZOOZ Screenshot 1" src="https://github.com/user-attachments/assets/4959ac4b-5e52-45db-9bf1-9b8473f289f5" />
  <img width="260" alt="ZOOZ Screenshot 2" src="https://github.com/user-attachments/assets/183ed21b-6c00-4c60-9a76-360acd467f33" />
  <img width="260" alt="ZOOZ Screenshot 3" src="https://github.com/user-attachments/assets/09ca12e1-3d05-4f63-8f90-90cc21a54b28" />
</p>

## 📱 Tangkapan Layar (Screenshots)

<p align="center">
  <img width="260" alt="ZOOZ Screenshot 1" src="https://github.com/user-attachments/assets/4959ac4b-5e52-45db-9bf1-9b8473f289f5" />
  <img width="260" alt="ZOOZ Screenshot 2" src="https://github.com/user-attachments/assets/183ed21b-6c00-4c60-9a76-360acd467f33" />
  <img width="260" alt="ZOOZ Screenshot 3" src="https://github.com/user-attachments/assets/09ca12e1-3d05-4f63-8f90-90cc21a54b28" />
</p>

---

## 🏗️ Arsitektur & Tech Stack

- **Multi-Module Clean Architecture**: Berbasis Feature-based Modularization (`:app`, `:core:common`, `:core:container`, `:core:nativebridge`, `:core:testing`, `:core:ui`, `:feature:browser`, `:feature:editor`, `:feature:gui`, `:feature:home`, `:feature:settings`, `:feature:terminal`, `:feature:wizard`).
- **UI Framework**: Kotlin + Jetpack Compose Material 3 dengan palet warna *Dark Slate Glass* (`#0B0F17` / `#141A24`) dan performa optimal tanpa efek *blur* berat.
- **Native Backend**: Pustaka Rust (`native/crates/zooz-backend`) yang dikompilasi khusus untuk arsitektur `arm64-v8a` dan `armeabi-v7a` dengan *16 KB ELF page alignment*.

## 🛠️ Cara Build dari Source

### Prasyarat
- Android Studio / JDK 17
- Android SDK (Compile SDK 35, Target SDK 35, Min SDK 26)
- Rust toolchain (stable) dengan target `aarch64-linux-android` dan `armv7-linux-androideabi`
- `cargo-ndk` dan Android NDK dengan dukungan 16 KB page alignment.

### Perintah Build & Testing
1. **Menjalankan Unit Test Backend Rust**:
   ```bash
   cargo test --package zooz_backend
   ```
2. **Build Debug APK**:
   ```bash
   ./gradlew :app:assembleDebug
   ```

---

## ⚖️ Batasan & Lisensi

### Batasan PRoot
ZOOZ berjalan di atas lingkungan PRoot user-space. Oleh karena itu, aplikasi tidak mendukung daemon level kernel penuh seperti `systemd` standar atau modul kernel Docker secara langsung.

### Atribusi Open-Source
ZOOZ menggunakan berbagai pustaka dan komponen open-source pihak ketiga:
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

- **Distribusi Image Linux**: Disediakan oleh [Linux Containers](https://images.linuxcontainers.org/) dengan infrastruktur yang disponsori oleh [Zabbly](https://zabbly.com/).
- **Sumber Ekstensi .vsix**: [Open VSX Registry](https://open-vsx.org/) & [VSIX Download](https://vsixdownload.tech/).

---

**Kabeh Dulur | All U Need | NXC Dev** — Lisensi [GNU GPL-3.0](LICENSE).
