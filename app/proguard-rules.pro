# Sound Booster – ProGuard rules
# ─────────────────────────────────────────────────────────────────────────────

# Keep the main package untouched so reflection-based things still work
-keep class com.soundbooster.app.** { *; }

# AndroidX & Material
-keep class androidx.** { *; }
-keep class com.google.android.material.** { *; }

# MediaPlayer / AudioManager internals referenced by name
-keep class android.media.** { *; }

# Keep all Parcelable implementations
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Suppress notes for android SDK stubs
-dontnote android.**
-dontnote com.google.**
-dontnote androidx.**

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}
