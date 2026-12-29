# Keep annotations, generic signatures, and inner class metadata needed by kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# Don't note or warn on unused kotlinx.serialization internal classes
-dontwarn kotlinx.serialization.**

# Preserve kotlinx.serialization companion serializer lookup
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve generated serializers and Companion accessors on @Serializable types
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.monarchfocus.app.**$$serializer { *; }
-keepclassmembers class com.monarchfocus.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.monarchfocus.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Monarch Focus serialized data models and planner classes across core packages
-keep class com.monarchfocus.app.core.model.** { *; }
-keep class com.monarchfocus.app.core.planner.** { *; }
-keep class com.monarchfocus.app.core.theme.** { *; }
-keep class com.monarchfocus.app.core.remote.** { *; }
