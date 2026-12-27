plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.galeri"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.galeri"
        minSdk = 30
        targetSdk = 35
        versionCode = 21
        versionName = "1.20"
    }
    val keystore = rootProject.file("signing/debug.keystore")
    if (keystore.exists()) signingConfigs.getByName("debug").storeFile = keystore
    // Hata ayıklama kipi uygulamayı belirgin yavaşlatır; Store bu APK'yı dağıtıyor
    buildTypes { getByName("debug") { isDebuggable = false } }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.core:core:1.13.1")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    // Arka planı ayırma: telefonda çalışır, modeli Play Hizmetleri indirir
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    implementation("com.google.android.gms:play-services-base:18.5.0")
}

dependencies { implementation(project(":yedekbag")) }
