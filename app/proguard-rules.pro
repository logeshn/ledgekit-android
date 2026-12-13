# LedgeKit R8/ProGuard rules.
# Compose, Room, Kotlin Coroutines, and WorkManager ship their own consumer rules;
# org.json is part of the Android framework SDK. Only narrow app-specific rules live here.

# Room: keep AppDatabase and its KSP-generated *_Impl constructor looked up via reflection
# by Room.databaseBuilder(AppDatabase::class.java).
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.ledgekit.app.data.*_Impl {
    <init>(...);
}

# SQLCipher for Android: native libsqlcipher.so invokes Java/Kotlin callbacks via JNI,
# so class names and method descriptor signatures must stay intact.
-keep,includedescriptorclasses class net.zetetic.** { *; }
-keep,includedescriptorclasses interface net.zetetic.** { *; }
-dontwarn net.zetetic.**

# WebView JS bridge (OrderVaultScreen anonymous object & future named bridges):
# preserve the @JavascriptInterface runtime annotation and annotated bridge methods.
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Swiggy Accessibility Service: instantiated by the Android framework from AndroidManifest.xml
# and queried by ComponentName in SwiggyCaptureController.
-keep class com.ledgekit.app.accessibility.SwiggyAccessibilityService { *; }
-keep class com.ledgekit.app.notifications.UpiNotificationCaptureService { *; }

# Google Play Services (Auth + unbundled ML Kit OCR): silence optional transitive warnings.
-dontwarn com.google.android.gms.**

# Strip verbose/debug/info Log calls in release builds (AppLogger writes via android.util.Log).
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(java.lang.String, java.lang.String);
    public static int d(java.lang.String, java.lang.String);
    public static int i(java.lang.String, java.lang.String);
}
