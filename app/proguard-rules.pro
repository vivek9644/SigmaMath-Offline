# R8 / ProGuard rules for SigmaMath Offline
# Rely on AAPT2 generated rules (Manifest Services/Receivers/Activities) and official
# AndroidX Room, Compose, CameraX, and ML Kit consumer ProGuard rules bundled in their AARs.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room Database (concrete RoomDatabase subclasses & generated _Impl)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.room.RoomDatabase$Callback
-dontwarn androidx.room.paging.**

# CameraX reflection-loaded default provider (narrow surgical keep only)
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider {
    public <init>();
}

# Strip debug/verbose/info Logcat calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
