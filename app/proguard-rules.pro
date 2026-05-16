# Reflection-driven libraries used in this project. Without these rules R8
# strips classes the runtime later looks up by name and the release build
# crashes the moment a relevant code path executes.

# --- Room ---
# Generated *_Impl classes are referenced through reflection by Room's runtime.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-keepclassmembers class * { @androidx.room.* <methods>; }
-dontwarn androidx.room.paging.**

# --- libphonenumber ---
# Loads region metadata via Class.getResourceAsStream.
-keep class com.google.i18n.phonenumbers.** { *; }
-keepclassmembers class com.google.i18n.phonenumbers.** { *; }

# --- TensorFlow Lite ---
-keep class org.tensorflow.lite.** { *; }
-keep class org.tensorflow.lite.support.** { *; }
-dontwarn org.tensorflow.lite.**

# --- Vosk / JNA ---
# JNA pulls native bindings in by reflection.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn com.sun.jna.**
-dontwarn org.vosk.**

# --- Kotlin coroutines / serialization helpers ---
-dontwarn kotlinx.coroutines.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler

# --- Compose runtime is fine; tooling APIs are not on release classpath. ---
-dontwarn androidx.compose.ui.tooling.**
