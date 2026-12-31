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

# SuperLyric / SuperLyricApi / HookTool minimal rules (full rules live in :entry-xposed/consumer-rules.pro)
-keepattributes Signature,SourceFile,LineNumberTable
-keep class * extends com.hchen.hooktool.ModuleEntrance { <init>(); }
-keep class * extends com.hchen.hooktool.AbsModule { <init>(); }
-keep class com.hchen.superlyricapi.** { *; }
-keep class com.hyper.enhanced.superlyric.** { *; }
-dontwarn android.os.ServiceManager
-dontwarn de.robv.android.xposed.XposedHelpers

# Ktor IntellijIdeaDebugDetector references desktop-only JVM management classes on Android
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
