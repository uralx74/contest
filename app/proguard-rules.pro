# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.contest.net.data.**$$serializer { *; }
-keepclassmembers class com.contest.net.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.contest.net.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
