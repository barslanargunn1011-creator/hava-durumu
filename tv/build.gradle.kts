plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.tv"
    compileSdk = 35
    defaultConfig {
        // Eski "Ana Ekran" ile aynı kimlik: üstüne kurulur, eskisi kendiliğinden gider.
        applicationId = "com.barslan.anaekran"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "2.5"
        // TMDB anahtarı TMDB_TOKEN repo sırrından; yoksa izleme kartları uygulamanın kendi görselini kullanır.
        buildConfigField("String", "TMDB_TOKEN", "\"${System.getenv("TMDB_TOKEN").orEmpty().trim()}\"")
    }
    val keystore = rootProject.file("signing/debug.keystore")
    if (keystore.exists()) signingConfigs.getByName("debug").storeFile = keystore
    // TV'nin zayıf işlemcisi için: geliştirici sürümü Compose'da belirgin yavaş, dağıtılan APK bu.
    // İmza aynı kaldığı için eski sürümün üstüne kurulur.
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    lint { checkReleaseBuilds = false }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
}

dependencies { implementation(project(":yedekbag")) }
