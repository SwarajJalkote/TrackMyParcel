-keepattributes *Annotation*
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-dontwarn io.ktor.**
-dontwarn kotlinx.serialization.**
-keepclassmembers class dev.trackmyparcel.core.model.** { *; }
-keepclassmembers class dev.trackmyparcel.core.parser.** { *; }
-keepclassmembers class dev.trackmyparcel.core.eta.** { *; }
-keepclassmembers class dev.trackmyparcel.core.provider.** { *; }
-keepclassmembers class dev.trackmyparcel.core.data.** { *; }
-keep,includedescriptorclasses class dev.trackmyparcel.**$$serializer { *; }
-keepclassmembers class dev.trackmyparcel.** {
    *** Companion;
}
-keepclasseswithmembers class dev.trackmyparcel.** {
    kotlinx.serialization.KSerializer serializer(...);
}
