# Keep Kotlinx Serialization classes, objects (Navigation routes), and enums
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class com.example.gstbilling.domain.** { *; }
-keep,includedescriptorclasses class com.example.gstbilling.ui.Route* { *; }

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.gstbilling.**$$serializer { *; }
-keepclassmembers class com.example.gstbilling.** {
    *** Companion;
    *** INSTANCE;
}
-keepclasseswithmembers class com.example.gstbilling.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
