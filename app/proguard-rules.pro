# WebRTC's native code looks its Java side up by name, and the library brings no rules of its own.
-keep class org.webrtc.** { *; }
-keep class org.jni_zero.** { *; }
# Only used when WebRTC is loaded by an unusual class loader, and missing from the library.
-dontwarn org.jni_zero.JniZeroJni
