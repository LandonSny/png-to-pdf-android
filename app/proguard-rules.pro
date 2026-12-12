# Keep JNI bridge and callback invoked from Rust (libpdf_engine.so)
-keep class com.localpdf.png2pdf.rust.RustPdfBridge {
    *;
}
-keep class com.localpdf.png2pdf.rust.RustProgressCallback {
    *;
}
-keepclassmembers class * implements com.localpdf.png2pdf.rust.RustProgressCallback {
    public void onProgress(int, int, java.lang.String);
    public void onLog(java.lang.String, java.lang.String);
    public boolean isCancelled();
}

# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.localpdf.png2pdf.**$$serializer { *; }
-keepclassmembers class com.localpdf.png2pdf.** {
    *** Companion;
}
