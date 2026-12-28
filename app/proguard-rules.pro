# Keep kotlinx.serialization generated serializers for Pulso domain models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.noctuasilens.autenticador.domain.model.**$$serializer { *; }
-keepclassmembers class com.noctuasilens.autenticador.domain.model.** { *** Companion; }
-keepclasseswithmembers class com.noctuasilens.autenticador.domain.model.** { kotlinx.serialization.KSerializer serializer(...); }

# ZXing pure Java QR decoder
-dontwarn com.google.zxing.**
