// Maven Central bazen "çok istek" (429) veriyor: önce Google'ın aynası
pluginManagement { repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() } }
rootProject.name = "klavye"
