# Keep Kotlinx Serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.gstbilling.**$$serializer { *; }
-keepclassmembers class com.example.gstbilling.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.gstbilling.** {
    kotlinx.serialization.KSerializer serializer(...);
}
