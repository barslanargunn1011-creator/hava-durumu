plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.ankara"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.ankara"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Haritanın yerel kütüphaneleri: yalnızca telefon işlemcileri. Öykünücü için: -Px86
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a"); if (project.hasProperty("x86")) abiFilters += "x86_64" }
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // 3B vektör harita. BSD-2-Clause. (12+ sürümleri daha yeni Kotlin istiyor)
    implementation("org.maplibre.gl:android-sdk:11.8.0")
    testImplementation("junit:junit:4.13.2")
}

dependencies { implementation(project(":yedekbag")) }
