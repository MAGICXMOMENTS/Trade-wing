# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in ${sdk.dir}/tools/proguard/proguard-android.txt.

# Preserve @Keep annotated models & reflection targets (Firestore POJOs, etc.)
-keep class * {
    @androidx.annotation.Keep *;
}
-keep @androidx.annotation.Keep class * { *; }

# Keep Trade Wing Firestore DTOs & enums intact if minification is enabled
-keep class com.example.data.model.** { *; }

# Firebase Firestore & Auth reflection/serialization safety
-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepclassmembers class * extends com.google.firebase.firestore.DocumentSnapshot { *; }

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
