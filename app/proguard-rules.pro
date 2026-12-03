-keepattributes Signature
-keepattributes *Annotation*

-keep class com.ximanta.reelvault.** { *; }

-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.json.**

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
