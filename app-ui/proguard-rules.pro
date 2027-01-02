# Preserve line numbers, signatures, annotations, and inner classes for R8 / stack traces
-keepattributes *Annotation*, InnerClasses, Signature, SourceFile, LineNumberTable

# Keep enum helpers used by Compose / serialization / reflection
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep kotlinx.serialization models and generated serializers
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

# Ignore desktop/internal Unsafe warnings pulled in by transitive dependencies
-dontwarn sun.misc.Unsafe
