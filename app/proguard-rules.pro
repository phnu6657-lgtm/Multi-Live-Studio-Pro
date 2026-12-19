# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.multilivestudiopro.app.data.preset.**$$serializer { *; }
-keepclassmembers class com.multilivestudiopro.app.data.preset.** { *** Companion; }

# Keep OkHttp / TLS
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep JNI native UVC entrypoints
-keepclasseswithmembernames class com.multilivestudiopro.app.core.usb.UvcStreamBridge {
    native <methods>;
}
