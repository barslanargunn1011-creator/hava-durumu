plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.arac"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.arac"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Yazı okuma kitaplığı bütün işlemciler için gelmesin; telefonlar arm64
        ndk { abiFilters += "arm64-v8a" }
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
    implementation("androidx.compose.material:material-icons-extended")
    // Yakıt fişini telefonda okur (ML Kit, Notlar ile aynı sürüm)
    implementation("com.google.mlkit:text-recognition:16.0.1")
}

dependencies { implementation(project(":yedekbag")) }
