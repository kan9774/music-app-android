import java.io.File

plugins {
    id("com.android.application")
    // AGP 9 built-in Kotlin replaces org.jetbrains.kotlin.android (rejected since AGP 9.0).
    id("org.jetbrains.kotlin.plugin.compose")
}

// S6: optional CI keystore provided via environment (GitHub Secrets decoded by CI).
// If ANDROID_KEYSTORE_FILE is set and points to a non-empty file, the debug build is
// signed with it; otherwise the default debug signing is kept.
val ciKeystoreFile: File? = System.getenv("ANDROID_KEYSTORE_FILE")
    ?.let(::File)
    ?.takeIf { it.isFile && it.length() > 0 }

android {
    namespace = "com.kan9774.musicapp"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kan9774.musicapp"
        minSdk = 23
        targetSdk = 37
        versionCode = 20
        versionName = "1.16"
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    if (ciKeystoreFile != null) {
        signingConfigs {
            create("ciKeystore") {
                storeFile = ciKeystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (ciKeystoreFile != null) {
                signingConfig = signingConfigs.getByName("ciKeystore")
            }
        }
    }
}

// Kotlin JVM target: AGP 9 built-in Kotlin derives it from compileOptions (17 above).

dependencies {
    // Compose 2026.12.00 (UI 1.13.x, Material3 1.5.0) and core-ktx 1.20.0 require
    // minSdk 24. BOM 2026.09.00 (Compose 1.12.1, Material3 1.4.0) and core-ktx
    // 1.19.1 are the latest stable lines that still support minSdk 23.
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.19.1")
    // Media3 1.11.x is the latest stable line; 1.12 raised minSdk to 24.
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    // QR para cargar la conexión desde el celular.
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM unit tests (android.jar's org.json is only stubs).
    testImplementation("org.json:json:20261213")
    // Robolectric para lanzar la Activity en JVM y reproducir el arranque.
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
