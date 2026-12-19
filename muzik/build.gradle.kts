plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.muzik"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.muzik"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.8"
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
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core:1.13.1")
    // Gerçek donuk cam (arkadaki içeriği bulanıklaştırır). Apache-2.0.
    implementation("dev.chrisbanes.haze:haze:1.3.1")
}
