# Start.io In-App SDK Release Keep Rules
-keepnames,allowoptimization class com.startapp.** {*;}
-keepclassmembers class com.startapp.** implements java.io.Serializable {
    <init>();
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keep class com.startapp.sdk.ads.video.VASTJson {*;}
-keep class * extends com.startapp.sdk.adsbase.adrules.AdRule
-keepclassmembers class * extends com.startapp.json.TypeParser {
    <init>();
}
-keepclassmembers class com.startapp.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers,allowobfuscation class com.google.android.gms.ads.identifier.AdvertisingIdClient {
    public static com.google.android.gms.ads.identifier.AdvertisingIdClient$Info getAdvertisingIdInfo(android.content.Context);
}
-keepclassmembers,allowobfuscation class com.google.android.gms.ads.identifier.AdvertisingIdClient$Info {
    <fields>;
}
-keepclassmembers class com.startapp.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum com.startapp.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepattributes *Annotation*
-dontwarn org.jetbrains.annotations.**
-dontwarn androidx.core.util.Consumer
-dontwarn androidx.javascriptengine.**
-dontwarn androidx.webkit.**
-dontwarn com.amazon.privacypass.**
-dontwarn com.google.common.util.concurrent.**
