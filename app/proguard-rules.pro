# Gson & Retrofit serialization models
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.fh.multimedia.data.model.** { *; }
-keep class com.fh.multimedia.data.remote.** { *; }
-keep class com.fh.multimedia.data.sync.** { *; }
-keep class sun.misc.Unsafe { *; }
-keep class com.google.gson.** { *; }

# Sherpa-ONNX JNI classes
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Tesseract4Android JNI classes
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# Jsoup HTML parser
-keep class org.jsoup.** { *; }

# ML Kit & Credential Manager
-keep class com.google.mlkit.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# OkHttp / Conscrypt optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
