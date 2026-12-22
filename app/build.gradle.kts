plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.scripting404.keyboardoverlay"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.scripting404.keyboardoverlay"
        minSdk = 26
        targetSdk = 36
        // CI: versionCode naik otomatis dengan nomor run (wajib untuk Play Store).
        val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
        versionCode = if (ciRun > 0) 100 + ciRun else 4
        versionName = "1.5.0"

        // Kunci tanda tangan feedback, dari secret CI. Jangan ditulis di repo.
        buildConfigField("String", "FEEDBACK_SECRET", "\"${System.getenv("FEEDBACK_SECRET").orEmpty()}\"")

        vectorDrawables {
            useSupportLibrary = true
        }

        // Hash SHA-256 (huruf besar, tanpa pemisah) sertifikat penandatanganan
        // rilis resmi. Isi lewat gradle.properties lokal/CI sebagai
        // RELEASE_SHA256=XXXX... supaya AppIntegrity bisa mendeteksi kalau
        // APK ini pernah ditandatangani ulang dengan sertifikat lain (ciri
        // umum APK bajakan/di-crack). Kosong = pengecekan ini dilewati.
        buildConfigField(
            "String",
            "EXPECTED_SIGNATURE_SHA256",
            "\"${(project.findProperty("RELEASE_SHA256") as String?).orEmpty()}\""
        )
    }

    flavorDimensions += "dist"
    productFlavors {
        // APK langsung (GitHub): keyboard dibaca lewat Shizuku, plus layanan
        // aksesibilitas opsional sebagai cadangan dan pemindai keamanan penuh.
        create("direct") {
            dimension = "dist"
            buildConfigField("boolean", "ACCESSIBILITY_FALLBACK", "true")
            buildConfigField("boolean", "FULL_APP_SCANNER", "true")
        }
        // Varian Google Play: tanpa AccessibilityService, tanpa QUERY_ALL_PACKAGES,
        // tanpa izin pengecualian baterai. Input dibaca lewat Shizuku.
        create("play") {
            dimension = "dist"
            buildConfigField("boolean", "ACCESSIBILITY_FALLBACK", "false")
            buildConfigField("boolean", "FULL_APP_SCANNER", "false")
        }
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "scripting404"
                keyAlias = System.getenv("KEY_ALIAS") ?: "keyboardoverlay"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "scripting404"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ksPath = System.getenv("KEYSTORE_PATH")
            signingConfig = if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.google.mlkit:translate:17.0.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
