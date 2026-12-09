# Proguard rules for Sigma Math Solver
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep data models and Room entities
-keep class com.sigmamath.solver.data.model.** { *; }
-keepclassmembers class com.sigmamath.solver.data.model.** { *; }
-keep class com.sigmamath.solver.data.local.** { *; }
-keepclassmembers class com.sigmamath.solver.data.local.** { *; }

# Keep Manifest-registered Services, Tiles, and Widgets for R8 release builds
-keep class com.sigmamath.solver.widget.DailyFormulaWidgetProvider { *; }
-keep class com.sigmamath.solver.lens.SmartLensTileService { *; }
-keep class com.sigmamath.solver.lens.FloatingSmartLensService { *; }
-keep class com.sigmamath.solver.lens.SmartLensAccessibilityService { *; }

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

# ML Kit Vision (Text Recognition — Latin + Devanagari)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**


