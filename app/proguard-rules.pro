# Proguard rules for Sigma Math Solver
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep data models used with Gson / Room
-keep class com.sigmamath.solver.data.model.** { *; }
-keepclassmembers class com.sigmamath.solver.data.model.** { *; }

# Room SQLite Database
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Gson
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.** { *; }

# Jetpack Compose
-keepclassmembers class * extends androidx.compose.ui.Modifier { *; }

