# WTR-Lab Listener

Aplikasi Android tidak resmi (fan app) untuk mendengarkan novel dari
[wtr-lab.com](https://wtr-lab.com) dengan nyaman di mata, baterai, dan kuota.
Dibuat untuk HP kentang (diuji target: Android 10, RAM kecil), APK cuma
sekitar 826 KB.

> **Disclaimer:** Aplikasi ini tidak berafiliasi dengan WTR-Lab. Semua novel
> dan konten adalah milik situs dan penerjemahnya masing-masing. Aplikasi ini
> hanya pembungkus WebView dengan fitur kenyamanan tambahan. Tidak ada token
> login yang ditanam di aplikasi — login selalu dilakukan sendiri oleh pengguna.

## Fitur

- **WebView wtr-lab.com** layar penuh dengan cookie login tersimpan.
- **Login tempel link (paste-link):** menu ⋮ → "Tempel Link Login", tempel
  magic link dari email (Gmail sering membuka link di browser bawaannya
  sendiri, jadi cara ini yang paling andal). Hanya link HTTPS wtr-lab.com
  yang diterima. Aplikasi juga menawarkan membuka link login yang baru
  disalin ke clipboard.
- **TTS bridge:** situs WTR-Lab sudah punya text-to-speech sendiri; aplikasi
  ini menyediakan jembatan `speechSynthesis` ke mesin TTS Android karena
  WebView tidak punya Web Speech API. Suara mengikuti suara TTS bawaan HP,
  bisa dipilih lewat menu ⋮ → "Pilih Suara TTS".
- **Adblock gaya Brave:** daftar EasyList + EasyPrivacy + Brave, sekitar
  20 ribu host diblokir, popup diblokir, selector kosmetik untuk
  menyembunyikan sisa iklan.
- **Chapter offline:** download chapter saat online, lalu dengarkan offline
  dengan TTS HP. Player offline lengkap: kalimat sebelumnya/berikutnya,
  chapter sebelumnya/berikutnya, play/pause lanjut dari kalimat terakhir,
  kecepatan 0,5x–2x, highlight kalimat + auto-scroll, lanjut otomatis ke
  chapter berikutnya, dan prompt untuk melanjutkan posisi terakhir.
- **Mode hemat baterai & nyaman mata:** tema sepia gelap hangat, teks krem,
  font lebih besar dan spasi lebih lebar, filter cahaya biru, kecerahan
  diturunkan, gambar dimatikan, WebView dijeda di background sementara TTS
  offline tetap jalan.
- **Sleep timer:** mati otomatis 15/30/60 menit.
- **Auto-download WiFi:** setelah download manual, 2 chapter berikutnya
  ikut terdownload saat tersambung WiFi (bisa dimatikan).
- **Kontrol notifikasi/layar kunci:** play/pause dan stop saat TTS offline
  bermain.
- **Novel Saya:** bookmark novel dengan posisi terakhir per novel.
- **Slider ukuran font & kecerahan** di dalam aplikasi.
- Mengingat novel/chapter terakhir dan posisi scroll saat aplikasi dibuka
  lagi. URL login (mengandung `token=` atau `/auth/`) tidak pernah disimpan
  sebagai halaman terakhir.
- Hapus per chapter atau hapus semua chapter offline.

## Izin (permissions)

- `INTERNET` — membuka wtr-lab.com.
- `ACCESS_NETWORK_STATE` — hanya untuk mengecek WiFi pada fitur
  auto-download.

## Install

Download APK dari halaman
[Releases](https://github.com/fauazi/wtr-lab-listener/releases), lalu izinkan
"Install unknown apps" untuk Chrome/File Manager (APK ini debug-signed,
bukan dari Play Store). Minimal Android 5.0 (API 21), target Android 14
(API 34).

Login: minta magic link di situs seperti biasa, salin link dari email,
lalu di aplikasi buka menu ⋮ → "Tempel Link Login" dan tempel di sana.
Jangan pernah membagikan magic link kamu ke siapa pun.

## Build dari source

Butuh JDK 17 dan Android SDK (platform android-34, build-tools 34.0.0).

Cara manual (tanpa Gradle daemon), pakai script yang disediakan:

```bash
export JAVA_HOME=/path/ke/jdk-17
export ANDROID_SDK=/path/ke/android-sdk
export KEYSTORE=/path/ke/debug.keystore   # buat sendiri, lihat di bawah
./build_apk.sh
```

Buat keystore debug sendiri (password `android` adalah bawaan Android
untuk debug, bukan rahasia):

```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android \
  -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 \
  -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

Atau buka folder ini di Android Studio dan build seperti proyek biasa
(`app/build.gradle` sudah disiapkan).

## Lisensi

MIT — lihat [LICENSE](LICENSE).
