-keep class com.nxc.zooz.data.nativebridge.NativePtyBridge {
    public <methods>;
    native <methods>;
}

-keep class com.nxc.zooz.data.nativebridge.NativePtyBridge$* {
    <init>(...);
    *;
}

-keep class com.nxc.zooz.data.nativebridge.ZoozNativeBridge {
    public <methods>;
    native <methods>;
}

-keep class com.nxc.zooz.data.nativebridge.NativeEvents {
    public <methods>;
}

-keep class com.nxc.zooz.data.nativebridge.TerminalViewportState {
    *;
}

-keep class com.nxc.zooz.data.nativebridge.CellState {
    *;
}

-keep class com.nxc.zooz.data.nativebridge.RowState {
    *;
}

-keep class com.nxc.zooz.data.nativebridge.NativeEditorBridge { *; }
-keep class com.nxc.zooz.data.nativebridge.NativeAdblockBridge { *; }
-keep class com.nxc.zooz.data.nativebridge.NativeFsBridge { *; }
-keep class com.nxc.zooz.data.nativebridge.NativeProgressCallback { *; }
-keep class com.nxc.zooz.data.nativebridge.** { *; }

# Protect @JavascriptInterface methods (e.g. ZoozBlobDownloadBridge) for blob/data downloads under R8 minify
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.nxc.zooz.browser.engine.ZoozBlobDownloadBridge { *; }

-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep rootfs archive extractors (commons-compress & xz) safe under R8 minify
-keep class org.apache.commons.compress.archivers.** { *; }
-keep class org.apache.commons.compress.compressors.** { *; }
-keep class org.tukaani.xz.** { *; }
-dontwarn org.apache.commons.compress.**


