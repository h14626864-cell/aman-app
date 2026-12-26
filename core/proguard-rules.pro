# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# --- Aman: reflection and JNI entry points that R8 must not rename or strip ---

# ONNX Runtime's Java API reaches its native library through fixed class and method names.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# libadb-android builds its TLS context and pairing messages reflectively.
-keep class io.github.muntashirakon.adb.** { *; }
-dontwarn io.github.muntashirakon.adb.**
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# The audio helper is started by name: app_process ... com.example.shell.ShellAudioMain <port>
-keep class com.example.shell.ShellAudioMain { public static void main(java.lang.String[]); }
-keep class com.example.shell.ShellEnv { *; }

# Room's generated implementations are looked up by name.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }

# Kotlin metadata is used by the Compose runtime and coroutines.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
