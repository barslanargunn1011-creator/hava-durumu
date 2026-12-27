plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.iptv"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.iptv"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Çeviri kitaplığı yerel kod içerir; TV'lerin bir bölümü 32 bit
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // Film ayrıntıları (afiş, konu, oyuncular) için; yoksa yalnızca listenin kendi bilgisi gösterilir
        buildConfigField("String", "TMDB_TOKEN", "\"${System.getenv("TMDB_TOKEN").orEmpty().trim()}\"")
    }
    val keystore = rootProject.file("signing/debug.keystore")
    if (keystore.exists()) signingConfigs.getByName("debug").storeFile = keystore
    // Hata ayıklama kipi TV işlemcisinde Compose'u belirgin yavaşlatır
    buildTypes { debug { isDebuggable = false } }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17"; freeCompilerArgs += "-opt-in=androidx.media3.common.util.UnstableApi,androidx.compose.foundation.ExperimentalFoundationApi,androidx.compose.foundation.layout.ExperimentalLayoutApi,androidx.compose.ui.ExperimentalComposeUiApi" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    val media3 = "1.5.0"
    for (m in listOf("exoplayer", "exoplayer-hls", "exoplayer-dash", "exoplayer-rtsp", "ui", "session")) implementation("androidx.media3:media3-$m:$media3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.zxing:core:3.5.3") // eşleştirme karesi
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0") // telefonda kare okuma
    implementation("com.google.mlkit:translate:17.0.3") // altyazı çevirisi, cihazda çalışır
    implementation("com.google.mlkit:language-id:17.0.6")
    testImplementation("junit:junit:4.13.2")
}

dependencies { implementation(project(":yedekbag")) }
