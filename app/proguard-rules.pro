# Aggressive Code & Resource Shrinking Rules for FPS Monitor

# Repackage obfuscated classes into the default package to shrink DEX strings
-repackageclasses ''
-allowaccessmodification

# Preserve line numbers and source file for accurate crash reporting in CrashActivity
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve standard annotations and generic signatures for Compose and Coroutines
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Shizuku API & Provider (Binder interfaces, AIDL, and reflection)
-keep class rikka.shizuku.** { *; }
-keep interface rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-keep class dev.rikka.shizuku.** { *; }
-keep interface dev.rikka.shizuku.** { *; }
-dontwarn dev.rikka.shizuku.**

# Android Components & Background Services
-keep class com.fpsmonitor.app.service.** { *; }
-keep class com.fpsmonitor.app.overlay.** { *; }
-keep class com.fpsmonitor.app.crash.** { *; }

# Models & Settings
-keep class com.fpsmonitor.app.model.** { *; }
-keepclassmembers class com.fpsmonitor.app.viewmodel.OverlaySettings** { *; }

# AndroidX Lifecycle & ViewModel
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Compose
-dontwarn androidx.compose.**