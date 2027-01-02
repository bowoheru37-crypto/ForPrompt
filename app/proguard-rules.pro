# Forge Studio (ForPrompt) R8 / ProGuard keep rules.
# Derived from live source reflection/serialization/Room/WebView audit (FP-16).
# Broad package-wide `-keep` rules are intentionally avoided to preserve R8 shrinking effectiveness.

# Preserve readable stack traces while hiding original source file paths.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations required by Firebase Firestore serialization and WebView JS bridges.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface

# WebView JavaScript bridge (anonymous ForgeBridge object in JsWasmSandboxRunner).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Explicit keep for @Keep-annotated Firestore DTOs (Models.kt) and their fields/constructors.
-keep @androidx.annotation.Keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}

# Room KSP-generated database implementations (ForgeDatabase_Impl).
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.example.data.local.**_Impl {
    <init>();
}

# Suppress noisy optional warning notes from OkHttp/Conscrypt/Coroutines when R8 runs.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
