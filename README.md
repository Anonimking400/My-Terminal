# My Terminal

**Terminal Linux, Ubuntu (proot), VS Code, dan AI lokal (llama.cpp) dalam satu aplikasi Android.**
Berbasis bootstrap Termux, dengan antarmuka sendiri: menu burger, tab, tema, dan tampilan yang responsif di semua HP.

> Proyek tidak resmi dan tidak berafiliasi dengan Termux. Nama aplikasi bisa diganti di
> `app/src/main/res/values/strings.xml` (`app_name`).

<!-- Tambahkan tangkapan layar di docs/screenshots/ lalu tampilkan di sini:
![Terminal](docs/screenshots/terminal.png) -->

## Fitur

Tanda 🧪 berarti masih eksperimental dan belum diuji di banyak perangkat.

### Terminal
- Emulator terminal asli Termux (PTY, 256 warna, aplikasi layar penuh seperti `nano`, `vim`, `htop`)
- Banyak tab dengan nama otomatis (Termux, Ubuntu, SSH, ...). Tekan lama sebuah tab untuk menutupnya
- **Tombol ekstra yang bisa diatur sendiri**: nama tombol, `C-c`, `F1`..`F12`, atau teks bebas
- Tombol volume sebagai Ctrl (Vol Bawah) dan Fn (Vol Atas) seperti Termux
- Mode kursor aplikasi, jadi panah berfungsi di menu `dialog`, `nano`, `vim`
- 9 tema warna dengan palet ANSI penuh: Dracula, Solarized Dark, Nord, Gruvbox, Monokai, Tokyo Night, dan lainnya
- Font terminal: JetBrains Mono, DejaVu Sans Mono, IBM Plex Mono, atau file `.ttf` sendiri
- Cubit layar untuk mengubah ukuran huruf, salin dan tempel

### Sistem dan Linux
- Bootstrap Termux dipasang otomatis saat pertama dibuka
- **Ubuntu lewat proot-distro** dengan satu ketukan di menu
- Layanan latar belakang (notifikasi, wake lock, abaikan optimasi baterai) supaya sesi tidak dimatikan Android
- Akses penyimpanan HP lewat `~/storage` (downloads, dcim, pictures, ...)
- Pintasan layar utama: **Ubuntu** dan **Terminal baru**
- Perintah penghubung ke HP 🧪: `termux-open`, `termux-open-url`, `termux-clipboard-get/set`, `termux-toast`, `termux-vibrate`, `termux-share`

### Alat
- **Alat pengembang**: pasang Python, Node.js, Git, compiler (clang/gcc, make, cmake), Neovim, ripgrep/fzf/tmux di Termux atau Ubuntu
- **SSH server** 🧪 (port 8022) dengan petunjuk alamat dan perintah login
- **VS Code (code-server)** 🧪 di dalam aplikasi lewat WebView
- **AI lokal dengan llama.cpp** 🧪
  - pasang `llama-cpp` dari repo Termux
  - katalog model GGUF dengan **rekomendasi otomatis sesuai RAM HP** (Qwen, Gemma, Llama, Phi)
  - unduh dari Hugging Face (bisa dilanjutkan), atau tambah dari link / `user/repo:Q4_K_M`
  - chat di terminal atau lewat server web yang tampil di dalam aplikasi

### Data
- Cadangkan dan pulihkan home Termux + data Ubuntu, plus cadangan otomatis mingguan 🧪
- Ekspor dan impor paket lengkap Termux + Ubuntu. Paket bisa dimasukkan ke APK sehingga langsung siap pakai tanpa unduhan

### Tampilan
- Menu burger (drawer) yang rapi: Sesi, Alat, Tampilan, Pengaturan, Data
- Responsif untuk HP kecil, tablet, landscape, split-screen, dan ukuran font sistem yang besar

## Cara build

Prasyarat: **Android Studio** atau aplikasi **CodeAssist** di HP.

1. Clone repo ini.
2. **Unduh bootstrap Termux** (`bootstrap-aarch64.zip`) dari halaman rilis
   [termux/termux-packages](https://github.com/termux/termux-packages/releases) dan letakkan di:
   `app/src/main/assets/bootstrap-aarch64.zip`
   (berkas ini tidak disertakan di repo karena ukurannya besar dan berlisensi campuran).
3. Pastikan dependensi terminal tersedia di `app/build.gradle`:
   ```gradle
   repositories {
       google()
       mavenCentral()
       maven { url 'https://jitpack.io' }
   }
   dependencies {
       implementation 'com.github.termux.termux-app:terminal-view:v0.118.0'
       implementation 'com.github.termux.termux-app:terminal-emulator:v0.118.0'
   }
   ```
   Kalau pakai cara manual, letakkan `terminal-view.jar` dan `terminal-emulator.jar` di `app/libs/`
   serta `libtermux.so` di `app/src/main/jniLibs/arm64-v8a/`.
4. Build dan install:
   ```
   ./gradlew assembleDebug
   ```

Pengaturan penting:
- `applicationId` / package harus **`com.termux`**. Bootstrap Termux menyimpan path ini di dalam biner.
- `targetSdk 28` supaya Android 10+ mengizinkan menjalankan program dari folder data aplikasi
  (cara yang sama dipakai Termux). Konsekuensinya aplikasi ini tidak bisa diunggah ke Play Store.
- Hanya arsitektur **arm64-v8a**.

### Paket siap pakai (opsional)
Setelah Ubuntu dan alat yang kamu mau terpasang, buka menu → **Ekspor paket**. Hasilnya
`Download/payload.tar.xz` dapat ditaruh di `app/src/main/assets/payload.tar.xz` lalu APK dibangun ulang.
Saat pertama dibuka, aplikasi mengekstraknya otomatis. Ukuran APK akan besar (ratusan MB).

## Struktur proyek

```
app/src/main/
├── java/com/termux/
│   ├── MainActivity.java   terminal, tab, menu burger, tombol ekstra, tema, font, cadangan
│   ├── TermService.java    layanan latar belakang + penghubung termux-open/clipboard/dll
│   ├── CodeActivity.java   WebView untuk VS Code dan server web llama.cpp
│   └── AiActivity.java     pengelola model AI lokal
├── assets/
│   ├── bridge/             skrip termux-open, termux-clipboard-*, dst.
│   ├── ai/ai-download.sh   pengunduh model dari Hugging Face
│   └── fonts/              JetBrains Mono, DejaVu Sans Mono, IBM Plex Mono + lisensi
└── res/                    ikon, pintasan, string
```

## Keterbatasan
- Tidak bisa dipasang bersamaan dengan Termux resmi (package name sama) dan tidak kompatibel dengan
  Termux:API, Termux:X11, atau Termux:Boot.
- `termux-setup-storage`, `termux-wake-lock`, dan `termux-reload-settings` bawaan bootstrap tidak berfungsi.
  Gunakan menu **Akses penyimpanan** dan saklar **Cegah tidur**.
- VS Code dan model AI berat: butuh RAM besar, ruang penyimpanan, dan baterai. Kecepatan model berjalan
  di CPU, jadi jauh lebih lambat daripada layanan AI online.

## Kredit dan lisensi
- [Termux](https://github.com/termux) untuk bootstrap dan pustaka `terminal-view` / `terminal-emulator`
- [proot-distro](https://github.com/termux/proot-distro), [code-server](https://github.com/coder/code-server),
  [llama.cpp](https://github.com/ggml-org/llama.cpp)
- Font: JetBrains Mono dan IBM Plex Mono (SIL OFL 1.1), DejaVu Sans Mono. Berkas lisensi ada di `app/src/main/assets/fonts/`
- Bootstrap Termux berisi banyak paket dengan lisensi berbeda (termasuk GPL). Perhatikan ketentuannya
  kalau kamu membagikan APK yang memuatnya.

Lisensi kode proyek ini: lihat berkas `LICENSE`.

---

## English summary

An all-in-one Android terminal app built on the Termux bootstrap: multi-tab shell with a custom
burger-menu UI, Ubuntu via proot-distro, VS Code (code-server) in a WebView, and local LLMs with
llama.cpp (model catalog with RAM-based recommendations, Hugging Face downloader, chat and web UI).
Includes configurable extra keys, 9 color themes, bundled monospace fonts, background service,
backups, and a responsive layout for phones and tablets. Unofficial; not affiliated with Termux.
Build requires the Termux `bootstrap-aarch64.zip` in `app/src/main/assets/` and the package name must stay `com.termux`.
