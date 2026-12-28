plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.barslan.magaza"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.barslan.magaza"
        minSdk = 26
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
    // Gerçek donuk cam (arkadaki içeriği bulanıklaştırır). Apache-2.0.
    implementation("dev.chrisbanes.haze:haze:1.3.1")
}

/**
 * Her uygulamanın gerçek simgesi, kendi klasöründen derleme sırasında Store'un içine kopyalanır
 * (kurulu olmayan uygulamada da harf yerine gerçek simge görünür). Yeni uygulama eklerken buraya da yaz:
 * paket adının son parçası -> klasör.
 */
val simgeler = mapOf(
    "havadurumu" to "app", "galeri" to "galeri", "dosyalar" to "dosya", "notlar" to "notlar", "video" to "video",
    "telefon" to "telefon", "kisiler" to "kisiler", "mesajlar" to "mesajlar", "takvim" to "takvim", "saat" to "saat",
    "yansitma" to "yansitma", "tvtarayici" to "tvtarayici", "hesap" to "hesap", "piyasa" to "piyasa",
    "abonelik" to "abonelik", "saglik" to "saglik", "kulaklik" to "kulaklik",
    "spamengel" to "spamengel", "sistem" to "sistem", "yedek" to "yedek", "kumanda" to "kumanda", "duvar" to "duvar",
    "sifre" to "sifre", "ankara" to "ankara", "mesai" to "mesai", "arac" to "arac", "tarayici" to "tarayici", "ev" to "ev", "sarj" to "sarj", "eposta" to "eposta", "iptv" to "iptv", "okey" to "okey", "harfiyen" to "harfiyen", "market" to "market", "kurgu" to "kurgu", "macskor" to "maclar", "klavye" to "klavye", "belge" to "belge", "magaza" to "magaza",
)
val simgeKopyala by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("simgeler"))
    simgeler.forEach { (ad, klasor) ->
        from(rootProject.file("$klasor/src/main/res/drawable")) {
            into("drawable")
            include("ic_launcher_background.xml", "ic_launcher_foreground.xml")
            rename { "uyg_${ad}_" + it.removePrefix("ic_launcher_") }
        }
        // Simgesi çizim yerine resim (webp) olan uygulamalar
        from(rootProject.file("$klasor/src/main/res/drawable-nodpi")) {
            into("drawable-nodpi")
            include("ic_launcher_background.webp", "ic_launcher_foreground.webp")
            rename { "uyg_${ad}_" + it.removePrefix("ic_launcher_") }
        }
    }
    from(rootProject.file("tv/src/main/res/drawable")) {
        into("drawable")
        include("ic_arka.xml", "ic_on.xml")
        rename { if (it == "ic_arka.xml") "uyg_anaekran_background.xml" else "uyg_anaekran_foreground.xml" }
    }
    from(rootProject.file("muziktube/mobile/src/stmobile/res/drawable-nodpi")) {
        into("drawable-nodpi")
        include("ic_launcher_default.webp")
        rename { "uyg_muziktube_foreground.webp" }
    }
}
android.sourceSets["main"].res.srcDir(layout.buildDirectory.dir("simgeler"))
tasks.named("preBuild") { dependsOn(simgeKopyala) }
