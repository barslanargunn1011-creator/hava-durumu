# Сервис клавиатуры и экран настроек вызываются системой по имени
-keep class com.expressive.keyboard.ComposeKeyboardService { *; }
-keep class com.expressive.keyboard.MainActivity { *; }

# OkHttp (через Coil) ссылается на необязательные TLS-провайдеры
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**

# Rhino (JavaScript модов): классы ищутся по имени через рефлексию
-keep class !org.mozilla.javascript.tools.**, org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**
-keep class com.expressive.keyboard.QuickJsPluginRuntime {
    native <methods>;
    byte[] dispatchHost(int, byte[]);
}
-keep class com.expressive.keyboard.NeuralSwipeNative {
    native <methods>;
}
-dontwarn java.beans.**
-dontwarn javax.lang.model.**
-dontwarn jdk.dynalink.**
-dontwarn java.awt.**
-dontwarn javax.swing.**

# Keep API 33+ AGSL shader helpers as isolated classes so R8 never merges or inlines
# RuntimeShader bytecode/signatures into classes loaded on Android 8-12 (API 26-32).
-keep class com.expressive.keyboard.KumoAgslApi33 { *; }
-keep class com.expressive.keyboard.PixelKumoWaveApi33 { *; }
-keep class com.expressive.keyboard.ModShadersApi33 { *; }
-keep class com.expressive.keyboard.GlassBridgeRenderer { *; }
-keep class com.expressive.keyboard.GlassInnerShadowShader { *; }
-keep class com.expressive.keyboard.LiquidShader { *; }
-keep class com.expressive.keyboard.GlassShader { *; }
-keep class com.expressive.keyboard.NeumorphInsetShader { *; }
