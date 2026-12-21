plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}

/**
 * Burak Store için otomatik sürüm: her uygulamanın sürüm numarası, o uygulamanın klasörüne dokunan commit sayısı + 1000.
 * Böylece sürüm yalnızca o uygulama değişince artar; Burak Store da hangi uygulamanın güncellendiğini buradan anlar.
 * (CI tam geçmişle çeker; geçmiş yoksa modülün kendi versionCode'u kalır.)
 */
fun commitCount(dir: File): Int = runCatching {
    val p = ProcessBuilder("git", "rev-list", "--count", "HEAD", "--", ".").directory(dir).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText().trim()
    if (p.waitFor() == 0) out.toInt() else 0
}.getOrDefault(0)

subprojects {
    plugins.withId("com.android.application") {
        val count = commitCount(projectDir)
        if (count > 0) extensions.configure<com.android.build.api.variant.ApplicationAndroidComponentsExtension> {
            onVariants { v -> v.outputs.forEach { o -> o.versionCode.set(1000 + count); o.versionName.set("1.$count") } }
        }
    }
}
