# Proguard rules for Sigma Math Solver
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep data models used with Room
-keep class com.sigmamath.solver.data.model.** { *; }
-keepclassmembers class com.sigmamath.solver.data.model.** { *; }

# Room SQLite Database
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Jetpack Compose
-keepclassmembers class * extends androidx.compose.ui.Modifier { *; }

# Strip debug/verbose/info Logcat calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# CameraX & Camera2 Interop (prevent R8 from stripping reflection-loaded CameraXConfig providers)
-keep class androidx.camera.** { *; }
-keep interface androidx.camera.** { *; }
-dontwarn androidx.camera.**

# ML Kit Vision (Text Recognition + Digital Ink)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**


