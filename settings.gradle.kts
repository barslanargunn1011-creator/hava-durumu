pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "hava-durumu"
include(":app", ":galeri", ":dosya", ":notlar", ":mac", ":piyasa", ":video", ":muzik", ":telefon", ":kisiler", ":mesajlar", ":launcher")
