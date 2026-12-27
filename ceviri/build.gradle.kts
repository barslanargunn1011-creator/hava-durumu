plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.ceviri"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.ceviri"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Yazı okuma kitaplığı bütün işlemciler için gelmesin; telefonlar arm64
        ndk { abiFilters += "arm64-v8a" }
    }
    val keystore = rootProject.file("signing/debug.keystore")
    if (keystore.exists()) signingConfigs.getByName("debug").storeFile = keystore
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
    // Çevrimdışı çeviri modelleri (ML Kit, 58 dil)
    implementation("com.google.mlkit:translate:17.0.3")
    // Kameradan yazı okuma (Latin, Çince, Japonca, Korece, Devanagari)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:language-id:17.0.6")
}

dependencies { implementation(project(":yedekbag")) }
