# Amar Hishab ProGuard / R8 Keep Rules

# Keep annotations and line numbers for diagnostics
-keepattributes *Annotation*

# Google Mobile Ads (AdMob) & Advertising ID
-keepclassmembers,allowobfuscation class com.google.android.gms.ads.identifier.AdvertisingIdClient {
    public static com.google.android.gms.ads.identifier.AdvertisingIdClient$Info getAdvertisingIdInfo(android.content.Context);
}
-keepclassmembers,allowobfuscation class com.google.android.gms.ads.identifier.AdvertisingIdClient$Info {
    <fields>;
}

# Google User Messaging Platform (UMP)
-keep class com.google.android.ump.** { *; }

# Google Play In-App Updates (Play Core)
-keep class com.google.android.play.core.appupdate.** { *; }
-keep class com.google.android.play.core.install.** { *; }

# Suppress harmless optional dependency warnings
-dontwarn org.jetbrains.annotations.**
-dontwarn androidx.core.util.Consumer
-dontwarn androidx.javascriptengine.**
-dontwarn androidx.webkit.**
-dontwarn com.amazon.privacypass.**
-dontwarn com.google.common.util.concurrent.**
