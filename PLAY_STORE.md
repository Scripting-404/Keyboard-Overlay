# Panduan Publikasi Google Play (varian `play`)

Varian `play` sudah disiapkan terpisah dari APK GitHub (`direct`):

| Hal | direct (GitHub) | play (Google Play) |
|---|---|---|
| Keyboard/mouse | Shizuku + layanan aksesibilitas cadangan | Shizuku saja |
| AccessibilityService | ada | tidak ada (kebijakan Play membatasinya untuk alat aksesibilitas) |
| QUERY_ALL_PACKAGES | ada (pemindai aplikasi tersembunyi) | tidak ada (izin dibatasi Play) |
| Izin pengecualian baterai | tidak ada | tidak ada |
| targetSdk | 36 | 36 (wajib untuk app baru/update sejak 31 Agu 2026) |

## 1. Kunci upload (sekali saja, jangan hilang)
Jalankan di Termux, lalu simpan file `upload.jks` dan kata sandinya di tempat aman:

    pkg install -y openjdk-17 gh
    keytool -genkeypair -v -keystore ~/upload.jks -alias keyboardoverlay -keyalg RSA -keysize 2048 -validity 10000
    gh secret set KEYSTORE_BASE64 -R Scripting-404/Keyboard-Overlay < <(base64 -w0 ~/upload.jks)
    gh secret set KEYSTORE_PASSWORD -R Scripting-404/Keyboard-Overlay
    gh secret set KEY_PASSWORD -R Scripting-404/Keyboard-Overlay
    gh secret set KEY_ALIAS -R Scripting-404/Keyboard-Overlay

Setelah secret terisi, GitHub Actions membuat `Keyboard-Overlay-play-v1.4.N.aab` (di Artifacts, tidak dipublikasikan) dan APK GitHub ikut memakai kunci yang sama sehingga bisa di-update di atas versi lama.

## 2. Play Console
1. Buat aplikasi baru, aktifkan Play App Signing, unggah AAB dari Artifacts.
2. Kebijakan Privasi: wajib punya URL publik (contoh isi di bawah).
3. Data safety:
   - Ketikan keyboard/mouse: diproses di perangkat untuk ditampilkan di layar, tidak disimpan, tidak dibagikan.
   - Pesan ke developer (menu masukan): dikirim ke server developer jika pengguna menekan Kirim. Deklarasikan sebagai "pesan pengguna".
   - Logo Linkvertise/profil: permintaan jaringan publik tanpa data pribadi.
4. Deklarasi izin/FGS:
   - `SYSTEM_ALERT_WINDOW`: fungsi inti aplikasi (overlay keyboard & mouse).
   - `FOREGROUND_SERVICE_SPECIAL_USE`: isi subtipe "Customizable keyboard and mouse cursor visual overlay" dan jelaskan layanan harus tetap berjalan agar overlay tampil di atas aplikasi lain.
5. Aksesibilitas: tidak perlu deklarasi karena varian `play` tidak memakainya.
6. Rating konten, kategori (Alat/Tools), tangkapan layar, ikon 512x512, feature graphic 1024x500.
7. Akun developer pribadi baru biasanya wajib uji tertutup (12 penguji selama 14 hari) sebelum produksi. Cek syarat terbaru di Play Console.

## 3. Catatan risiko ditinjau
- Aplikasi menampilkan penekanan tombol keyboard fisik. Jelaskan jelas di deskripsi dan kebijakan privasi bahwa data tidak disimpan/dikirim.
- Tautan dukungan Linkvertise (halaman iklan) bisa dianggap mengarahkan ke iklan pihak ketiga. Jika ditolak, sembunyikan card itu di varian `play`.
- Aplikasi bergantung pada Shizuku (aplikasi pihak ketiga). Cantumkan itu di deskripsi singkat supaya reviewer paham.

## 4. Contoh Kebijakan Privasi (sesuaikan nama/kontak)
Keyboard Overlay (Scripting 404) menampilkan tombol keyboard dan mouse yang Anda tekan sebagai overlay di layar. Data penekanan tombol hanya diproses di perangkat Anda secara real-time, tidak disimpan, tidak dikirim, dan tidak dibagikan. Aplikasi meminta izin Shizuku agar dapat membaca perangkat input. Jika Anda mengirim pesan melalui menu masukan, isi pesan Anda dikirim ke developer agar dapat dibaca. Aplikasi tidak memakai iklan, pelacak, atau analitik. Kontak: (isi email Anda).

## Data safety: fitur Send Message (v1.5.0)

Perbarui formulir Data safety dan kebijakan privasi sebelum mengirim rilis:

- Data dikirim hanya saat pengguna menekan Send: isi pesan, model perangkat, versi Android, versi aplikasi, dan ID acak per pemasangan.
- Tujuan: server developer (Cloudflare Worker) lalu diteruskan ke Discord. Koneksi HTTPS.
- Server juga mencatat alamat IP dan negara untuk mencegah spam.
- Pesan di server disimpan 7 hari. Salinan di Discord tidak terhapus otomatis.
