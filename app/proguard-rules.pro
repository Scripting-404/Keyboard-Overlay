# === Scripting 404 - KeyboardOverlay: pengerasan build rilis ===
#
# Catatan desain (jangan dikembalikan ke versi lama tanpa alasan kuat):
# Dulu ada "-keep class ...model.** { *; }" dan "-keep class ...shizuku.** { *; }"
# yang menahan SELURUH kelas + anggotanya tanpa diobfuskasi/di-shrink, plus
# isMinifyEnabled = false di build.gradle.kts -> artinya APK rilis sebelumnya
# nyaris tidak terobfuskasi sama sekali dan gampang dibongkar lewat decompiler.
#
# Semua parsing data di app ini dilakukan MANUAL lewat org.json (lihat
# KeyboardLayouts.kt & AppPrefs.parseKeysFromJson), bukan lewat reflection
# (Gson/Moshi), jadi paket "model" tidak perlu nama kelas/field asli.
# Semua komponen yang dideklarasikan di AndroidManifest.xml (MainActivity,
# VirtualizerOverlayService, HardwareKeyAccessibilityService, Application)
# sudah otomatis dipertahankan oleh proguard-android-optimize.txt bawaan AGP.
# Interface AIDL (IMouseInputService/IMouseEventCallback di paket "shizuku")
# aman diobfuskasi: binder transact() memakai kode transaksi yang dibuat
# compiler, bukan reflection berbasis nama kelas, dan ComponentName untuk
# Shizuku.UserServiceArgs dibentuk dari literal "MouseInputServiceImpl::class.java.name"
# (bukan string manual) sehingga tetap konsisten walau nama kelasnya diacak.

# Buang semua panggilan Log.* di build rilis supaya tidak ada info yang
# bocor lewat Logcat (pesan debug, status internal, dsb).
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Kaburkan struktur paket (semua kelas hasil obfuskasi diratakan ke satu
# paket tanpa nama bermakna) dan izinkan R8 menyesuaikan modifier akses
# supaya penggabungan/optimasi kelas bisa lebih agresif.
-repackageclasses ''
-allowaccessmodification
-optimizationpasses 5

# Tetap simpan nomor baris (perlu untuk mapping crash internal lewat
# mapping.txt), tapi hilangkan nama file sumber asli dari stack trace.
-keepattributes LineNumberTable
-renamesourcefileattribute ""

-dontwarn rikka.shizuku.**
-dontwarn dev.rikka.shizuku.**
-dontwarn com.google.mlkit.**
