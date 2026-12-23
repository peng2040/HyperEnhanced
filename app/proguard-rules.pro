# Keep LSPosed XposedModule entry point, hooks, and WebView JS bridges intact
-keep class com.hyper.enhanced.hook.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class io.github.libxposed.** { *; }
-dontwarn io.github.libxposed.**

# Keep KernelSU libsu classes
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# Keep kotlinx.serialization models and generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.hyper.enhanced.**$$serializer { *; }
-keepclassmembers class com.hyper.enhanced.** {
    *** Companion;
}
-keepclasseswithmembers class com.hyper.enhanced.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.hyper.enhanced.xiaoai.** { *; }
-keep class com.hyper.enhanced.ics.** { *; }
-keep class com.hyper.enhanced.calendar.** { *; }
-keep class com.hyper.enhanced.reminder.** { *; }
-keep class com.hyper.enhanced.passkey.** { *; }

# Keep DexKit and ignore Unsafe warnings
-keep class org.luckypray.dexkit.** { *; }
-dontwarn org.luckypray.dexkit.**
-dontwarn sun.misc.Unsafe
