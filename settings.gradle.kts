pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "hava-durumu"
include(":app", ":galeri", ":dosya", ":notlar", ":video", ":muzik", ":telefon", ":kisiler", ":mesajlar", ":takvim", ":tv", ":kulaklik", ":reklamengel", ":abonelik", ":spamengel")
