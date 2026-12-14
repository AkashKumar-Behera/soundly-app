# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class **$$serializer { *; }
-keep,includedescriptorclasses class com.zemx.soundly.**$$serializer { *; }
-keepclassmembers class com.zemx.soundly.** { *** Companion; }
# OkHttp / Okio / Coil / Media3 ship their own consumer rules; silence optional deps
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Session service is started by name from the manifest
-keep class com.zemx.soundly.player.PlaybackService { *; }
-keep class com.zemx.soundly.** extends android.app.Application { *; }

# NewPipeExtractor (on-device YouTube): uses Rhino and reflection-free parsers; keep the library as is.
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn com.google.re2j.**
