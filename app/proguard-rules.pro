-keepattributes *Annotation*, Signature
-keep class com.wannlabs.wannamia.store.protocol.** { *; }

# AndroidX Security Crypto / Tink compile-only annotations
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { *; }
