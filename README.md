# Keyboard Overlay (Scripting 404)

Aplikasi overlay keyboard & mouse mengambang yang bisa dikustomisasi penuh, untuk Android. Dibangun dari nol menggunakan bagian virtualizer keyboard/mouse dari project PulseEye Music sebagai referensi.

## Fitur utama
- 2 tab: **Home** (status overlay, mulai/berhenti, mode, indikator perangkat) dan **Setting** (semua kustomisasi).
- Overlay keyboard & mouse mengambang, dengan notifikasi aktivasi 3 tombol: **Set** (buka mode edit: geser + cubit untuk ubah ukuran), **Save** (simpan posisi & ukuran lalu kunci), **Exit** (hentikan overlay).
- Preset keyboard: Gaming (WASD), Standar Lengkap, Ringkas, Macro Pad, atau kode JSON kustom penuh (posisi, warna, label per tombol).
- Profil mouse: Standar (LMB/RMB/Wheel) atau Gaming (+2 tombol samping & indikator DPI).
- Animasi klik mouse (Flash/Ripple/Pulse/Bounce) dan animasi tombol keyboard (Instant/Fade/Scale/Glow), masing-masing dengan durasi yang bisa diatur.
- **Dukungan Shizuku opsional** untuk akurasi klik mouse penuh (tekan/lepas sungguhan + scroll), menggantikan trik "sentuhan di luar jendela" bawaan Android yang hanya bisa mendeteksi klik sebagai kedipan.
- Tema preset (AMOLED, Dark, Rainbow, Cyberpunk, Aurora, Sunset, Mono) + tema kustom dengan slider RGB bebas.
- UI fullscreen sungguhan (bukan cuma edge-to-edge) dengan immersive mode (geser dari tepi layar untuk sementara memunculkan status/navigation bar).
- Multi-bahasa: Indonesia, Inggris, Spanyol, Jepang, Mandarin, Portugis, Prancis diterjemahkan penuh; bahasa lain (Jerman, Rusia, Korea, Vietnam, Hindi, Arab, Turki, Italia) tersedia di pemilih bahasa dan otomatis memakai teks Inggris untuk string yang belum diterjemahkan.
- Kartu Info & Support dengan gaya visual tetap (tidak mengikuti tema aplikasi), menampilkan profil Linkvertise (nama, foto, followers) yang diambil secara live saat ada koneksi dan memakai data cache terakhir saat offline.

## Catatan jujur soal keterbatasan platform
- **Akurasi klik mouse tanpa Shizuku**: Android tidak mengizinkan aplikasi biasa (non-root/non-shell) membaca status tekan-lepas tombol mouse fisik secara global di luar jendela aplikasi sendiri. Tanpa Shizuku, overlay menampilkan klik sebagai kedipan berdurasi (bisa diatur), bukan status tertekan yang sungguhan.
- **Dengan Shizuku**: proses dengan hak `shell` (setara `adb shell`) bisa membaca `/dev/input` langsung lewat `getevent`, sehingga status tekan/lepas dan scroll menjadi akurat sungguhan. Aktifkan lewat Setting → "Gunakan Shizuku".
- **Linkvertise profile fetch**: halaman profil Linkvertise kemungkinan besar adalah aplikasi JavaScript (SPA), sehingga pengambilan HTML statis bisa saja tidak menemukan data followers terbaru di beberapa kondisi. Saat itu terjadi, kartu akan tetap menampilkan data cache terakhir yang berhasil diambil.
- Kode ini ditulis tanpa akses internet/Android SDK di lingkungan pengembangan, sehingga **belum pernah dikompilasi langsung** di sini. Build dan uji sesungguhnya terjadi di GitHub Actions dan di perangkat Anda.

## Build & Rilis
Build otomatis lewat GitHub Actions saat push ke `main`/`master` atau membuat tag `v*`. Gunakan `upload_termux.sh` dari Termux (yang sudah login git) untuk push ke:

`https://github.com/Scripting-404/Keyboard-Overlay`

Setelah push, build APK bisa dipantau di:
- `https://github.com/Scripting-404/Keyboard-Overlay/actions`

Dan diunduh dari rilis otomatis di:
- `https://github.com/Scripting-404/Keyboard-Overlay/releases`

## Rencana iterasi berikutnya
- Terjemahan penuh untuk bahasa yang masih fallback ke Inggris (Jerman, Rusia, Korea, Vietnam, Hindi, Arab, Turki, Italia).
- Opsi pengetatan kode (R8/ProGuard minify) — perlu pengujian build nyata sebelum diaktifkan sebagai default.
- Verifikasi API Shizuku terhadap versi `dev.rikka.shizuku` yang dipakai, karena ditulis tanpa compile-check langsung.
