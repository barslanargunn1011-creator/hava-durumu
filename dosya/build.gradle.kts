plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.dosyalar"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.dosyalar"
        minSdk = 30
        targetSdk = 35
        versionCode = 22
        versionName = "1.21"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Yazı tanıma kitaplığı her işlemci için ayrı dosya taşır; telefonlar için yalnız ARM yeter
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
    packaging { resources { excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/*.kotlin_module") } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core:1.13.1")
    implementation("com.github.junrar:junrar:7.5.5")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation("com.google.zxing:core:3.5.3") // QR kod
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") // PDF araçları ve PDF içinde arama
    implementation("com.google.mlkit:text-recognition:16.0.1") // fotoğraftaki yazı (cihazda)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1") // arka plan silme
}

dependencies { implementation(project(":yedekbag")) }
