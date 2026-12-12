# LedgeKit R8 rules — keep Room, SQLCipher, Compose and the WebView bridge intact.
# Everything else is aggressively shrunk/obfuscated for release.

# Room
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**
# Keep the Room database itself.
-keep class * extends androidx.room.RoomDatabase { *; }
# Keep generated _Impl classes (AppDatabase_Impl, AppDao_Impl) — Room
# references them by naming convention at runtime. Without this, R8
# can obfuscate/delete them on minified release builds.
-keep class **.*_Impl { *; }
# Keep @Entity classes; Room reads field names during cursor hydration.
-keep @androidx.room.Entity class * { *; }
# Keep @Dao interfaces.
-keep @androidx.room.Dao interface * { *; }

# SQLCipher for Android (JNI callbacks & SupportOpenHelperFactory)
-keep,includedescriptorclasses class net.zetetic.** { *; }
-keep,includedescriptorclasses interface net.zetetic.** { *; }
-dontwarn net.zetetic.**

# Kotlin coroutines / kotlinx
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# org.json (used for Drive backup + OrderVault parsing)
-keep class org.json.** { *; }

# WebView JS bridge: methods called from JavaScript must survive R8.
-keepclassmembers class com.ledgekit.app.ui.screens.** {
    @android.webkit.JavascriptInterface <methods>;
}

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

# Swiggy Accessibility Service
-keep class com.ledgekit.app.accessibility.SwiggyAccessibilityService { *; }
