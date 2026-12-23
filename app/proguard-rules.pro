# StockRender Release ProGuard / R8 Rules
# Note: When you are ready for obfuscated release APKs, switch isMinifyEnabled = true
# in app/build.gradle.kts release buildType and verify the signed release APK on a device.

# Hide original source file names while keeping line numbers for crash debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Room database entities and generated DAOs
-keep class com.example.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep Media3 / Transformer codecs & effects
-keep class androidx.media3.** { *; }

# Keep JSON / enum serialization stability
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep BuildConfig constants used by license & config checks
-keep class com.example.BuildConfig { *; }

# Strip verbose/debug logs in optimized release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
