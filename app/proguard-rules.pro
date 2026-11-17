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

