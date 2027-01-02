# Keep LSPosed XposedModule entry point (referenced by META-INF/xposed/java_init.list)
-keep class com.hyper.enhanced.hook.HyperEnhancedHookEntry { *; }
-keep class com.hyper.enhanced.hook.HyperEnhancedHookCatalog { *; }
-keep class io.github.libxposed.** { *; }
-dontwarn io.github.libxposed.**

# Keep WebView JS bridge methods intact
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep first-party system L2 Hook feature plugins and coordinators ONLY
-keep class com.hyper.enhanced.calendar.hook.** { *; }
-keep class com.hyper.enhanced.xiaoai.hook.** { *; }
-keep class com.hyper.enhanced.reminder.hook.** { *; }
-keep class com.hyper.enhanced.systemtweaks.** { *; }
-keep class com.hyper.enhanced.systemuiicons.** { *; }
-keep class dev.lackluster.mihelper.** { *; }
-keep class com.hyper.enhanced.passkey.** { *; }
-keep class com.hyper.enhanced.superlyric.** { *; }
-keep class com.hyper.enhanced.intentresolver.hook.** { *; }

# Keep DexKit and ignore Unsafe warnings
-keep class org.luckypray.dexkit.** { *; }
-dontwarn org.luckypray.dexkit.**
-dontwarn sun.misc.Unsafe

# Keep SuperLyric system service / SuperLyricApi / HookTool minimal rules
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable
-keep class com.hchen.hooktool.** { *; }
-keep class * extends com.hchen.hooktool.ModuleEntrance { <init>(); }
-keep class * extends com.hchen.hooktool.AbsModule { <init>(); }
-keep class com.hchen.superlyric.core.** { *; }
-keep class com.hchen.superlyricapi.** { *; }
-dontwarn android.os.ServiceManager
-dontwarn de.robv.android.xposed.XposedHelpers
