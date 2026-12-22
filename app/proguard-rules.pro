# Keep Room entities & Gson models
-keep class com.sakana.timetable.data.** { *; }
-keep class com.sakana.timetable.domain.** { *; }
-keep class com.sakana.timetable.server.** { *; }
-keep class com.sakana.timetable.ai.** { *; }
-keep class com.sakana.timetable.sync.** { *; }
-keep class com.sakana.timetable.portal.** { *; }
-keep class com.sakana.timetable.widget.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Gson rules
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.TypeAdapter
-keep class * extends com.google.gson.TypeAdapterFactory
-keep class * extends com.google.gson.JsonSerializer
-keep class * extends com.google.gson.JsonDeserializer

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
