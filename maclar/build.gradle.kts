plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.maclar"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.macskor" // eski Maçlar com.barslan.maclar idi; telefonda kaldıysa çakışmasın
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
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
    implementation("androidx.core:core:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0") // logolar ve oyuncu fotoğrafları
    implementation("io.coil-kt:coil-svg:2.7.0") // NBA logoları
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("com.google.mlkit:translate:17.0.3") // yabancı haberler Türkçeye telefonda çevrilir
    implementation(project(":yedekbag"))
}
