# Azura Linux APK

APK WebView native Kotlin untuk Azura Linux: dasbor Flask Azura (`:5000`) dan terminal web Ubuntu proot via ttyd (`:7681`) dalam satu aplikasi Android.

- Package / namespace: `com.r9k.azuralinux`
- Label: **Azura Linux**
- Version: `2.0` (versionCode 2)
- minSdk: 26
- compileSdk / targetSdk: 34
- Kotlin: 2.0.21
- Android Gradle Plugin: 8.5.2
- Gradle: 8.7
- JDK: 17
- Ikon adaptif neon hexagon + prompt `>_` (foreground, monochrome, background)

## Fitur

- State machine native Kotlin: `BOOT -> CONNECT -> DASHBOARD / OFFLINE`.
- `goBoot`, `goConnect`, `goOffline`, `goDashboard`.
- Memeriksa `http://127.0.0.1:5000/` dan `http://127.0.0.1:7681/` dengan `HttpURLConnection`.
- 3 retry dengan jeda 1,2 detik per percobaan.
- Halaman aset: `boot.html` (animasi kode campuran C++, Python, Rust, JS, Go, Bash), `connect.html`, `offline.html`.
- `AndroidBridge` untuk `openTermux()` dan `retry()`.
- Handler skema `azura://open-termux` dan `azura://retry` (bridge JS + `WebViewClient`).
- WebView fullscreen dengan JavaScript, DOM storage, dan cleartext HTTP untuk layanan lokal.

## Build via GitHub Actions

Workflow: **Build Azura Linux APK** (`.github/workflows/build.yml`).

1. Buka tab **Actions** di repositori ini.
2. Pilih workflow **Build Azura Linux APK**.
3. Klik **Run workflow**.
4. Setelah selesai, unduh artifact **azura-linux-apk**.
5. Ekstrak untuk mendapatkan `app-debug.apk`.

Workflow memakai `ubuntu-latest`, JDK 17 (Temurin), `ANDROID_HOME` dan `ANDROID_SDK_ROOT` di `/usr/local/lib/android/sdk`, `gradle/actions/setup-gradle@v3` dengan Gradle 8.7, dan perintah `gradle :app:assembleDebug --no-daemon`. Workflow tidak memakai `android-actions/setup-android@v3`.

## Rilis

- APK v2.0: https://github.com/amf85656-coder/azura-linux-apk/releases/download/v2.0/AzuraLinux.apk
- APK v1.0: https://github.com/amf85656-coder/azura-linux-apk/releases/download/v1.0/AzuraLinux.apk
- Server & dashboard: https://github.com/amf85656-coder/azura-linux

## Cara pakai

1. Siapkan server di Termux (lihat repositori `azura-linux`):
   ```bash
   curl -fsSL https://raw.githubusercontent.com/amf85656-coder/azura-linux/main/setup.sh -o ~/setup-azura-linux.sh
   bash ~/setup-azura-linux.sh
   bash ~/start-linux.sh
   ```
2. Pastikan `ttyd` :7681 dan Flask :5000 mengembalikan HTTP 200.
3. Install `AzuraLinux.apk`.
4. Buka **Azura Linux**; aplikasi akan melewati boot, memeriksa layanan lokal, lalu membuka dasbor Azura di `http://127.0.0.1:5000/`.
5. Pilih kategori **LINUX** lalu tile **Terminal Linux** untuk membuka terminal Ubuntu layar penuh di `http://127.0.0.1:7681/`.
6. Pilih kategori **LINUX TOOLS** untuk menjalankan tool Linux (nmap, sqlmap, nikto, nuclei, hydra, msfconsole, dll) langsung di dalam proot Ubuntu dengan streaming output.
7. Jika muncul halaman offline, tekan **BUKA TERMUX**, jalankan `bash ~/start-linux.sh`, kembali ke aplikasi, lalu tekan **COBA LAGI**.
