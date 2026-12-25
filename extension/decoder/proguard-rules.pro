# JNI entry points and the cancel flag native code reads by name.
-keepclasseswithmembernames class com.luchangcs.swan.decoder.NativeDecoder { native <methods>; }
-keep class com.luchangcs.swan.decoder.NativeDecoder$Cancel { *; }
