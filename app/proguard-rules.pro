# R8 / ProGuard rules for GoW3 Nexus.

# JNI: the native layer looks these up by exact class + method name.
-keepclasseswithmembernames class com.gow3.nexus.nativebridge.NativeBridge {
    native <methods>;
}
-keep class com.gow3.nexus.nativebridge.NativeBridge { *; }

# Activities referenced from the manifest.
-keep class com.gow3.nexus.MainActivity { *; }
-keep class com.gow3.nexus.game.GameActivity { *; }

# Compose runtime reflection.
-dontwarn androidx.compose.**

# Keep annotations that Compose relies on at runtime.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
