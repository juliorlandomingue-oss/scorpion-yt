# Motor propio: QuickJS llama a estas clases y el WebView de la credencial usa @JavascriptInterface.
-keep class com.scorpiontv.yt.motor.YtJs* { *; }
-keep class com.scorpiontv.yt.motor.Credencial$Puente { *; }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
-keep class * implements com.whl.quickjs.wrapper.JSCallFunction { *; }
-keep class com.whl.quickjs.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
