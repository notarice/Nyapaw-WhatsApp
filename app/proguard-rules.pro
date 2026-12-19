# JNI entry points are resolved by their exact class and method names.
-keep class com.notarice.nyapawwhatsapp.core.NativeCore {
    native <methods>;
    *;
}

# Keep annotations used by Compose and Media3 where reflection is involved.
-keepattributes *Annotation*
