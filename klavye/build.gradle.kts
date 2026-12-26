import java.io.File

buildscript {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
    // AGP 8.7.3 içindeki R8, KeyboardSettings'in büyük kurucusunu bozuyor (telefonda VerifyError)
    dependencies { classpath("com.android.tools:r8:8.9.35") }
}
plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

/** Burak Store sürümü: bu klasöre dokunan commit sayısı + 1000 (öbür uygulamalarla aynı kural). */
val sayi = runCatching {
    val p = ProcessBuilder("git", "rev-list", "--count", "HEAD", "--", ".").directory(projectDir).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText().trim()
    if (p.waitFor() == 0) out.toInt() else 0
}.getOrDefault(0)

android {
    // Kod Expressive Keyboard'dan (MIT) geldiği için paket adları özgün haliyle; uygulama kimliği bizim
    namespace = "com.expressive.keyboard"
    compileSdk = 36
    ndkVersion = "28.2.13676358"
    externalNativeBuild { ndkBuild { path = file("src/main/jni/Android.mk") } }
    defaultConfig {
        applicationId = "com.barslan.klavye"
        minSdk = 29
        targetSdk = 35
        versionCode = 1000 + sayi
        versionName = "1.$sayi"
        resourceConfigurations += listOf("tr", "en")
        // Kendi güncelleyicisi ve ekran görüntüsü izni kapalı: güncellemeler Burak Store'dan
        buildConfigField("boolean", "IS_PLAY_BUILD", "true")
        buildConfigField("String", "KLIPY_API_KEY", "\"\"")
        buildConfigField("String", "GIPHY_API_KEY", "\"\"")
        buildConfigField("String", "CLOUD_AUTH_BLOB", "\"\"")
        // Öykünücü için: -Px86
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a"); if (project.hasProperty("x86")) abiFilters += "x86_64" }
    }
    val anahtar = file("../signing/debug.keystore")
    if (anahtar.exists()) signingConfigs.getByName("debug").storeFile = anahtar
    buildTypes {
        release {
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    // Yedekle uygulamasının yedek kapısı (yedekbag/)
    sourceSets.getByName("main").java.srcDir("../yedekbag/src/main/java")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += listOf("bin", "ttf") }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint { checkReleaseBuilds = false; abortOnError = false }
    packaging {
        jniLibs.useLegacyPackaging = true
        resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "DebugProbesKt.bin") }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha13")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.android.material:material:1.12.0")
    // Öneri çubuğunda şifre önerileri (Şifreler uygulamamız dahil)
    implementation("androidx.autofill:autofill:1.1.0")
    implementation("com.google.mlkit:genai-proofreading:1.0.0-beta1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-gif:2.6.0")
    implementation("org.mozilla:rhino:1.7.15")
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
    testImplementation("junit:junit:4.13.2")
}
