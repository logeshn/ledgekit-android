# LedgeKit R8 rules — keep Room, Compose and the WebView bridge intact.
# Everything else is aggressively shrunk/obfuscated for release.

# Room
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * implements androidx.room.* { *; }
-dontwarn androidx.room.**

# Kotlin coroutines / kotlinx
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# org.json (used for Drive backup + OrderVault parsing)
-keep class org.json.** { *; }

# WebView JS bridge: methods called from JavaScript must survive R8.
-keepclassmembers class com.ledgekit.app.ui.screens.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class * implements android.webkit.JavascriptInterface { *; }

# Compose
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Google Play Services Auth
-dontwarn com.google.android.gms.**

# Strip log calls in release (AppLogger uses android.util.Log directly).
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(java.lang.String, java.lang.String);
    public static int d(java.lang.String, java.lang.String);
    public static int i(java.lang.String, java.lang.String);
}
