-keep class com.nxc.zooz.data.nativebridge.NativePtyBridge {
    public <methods>;
    native <methods>;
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

-keepclasseswithmembernames class * {
    native <methods>;
}

-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**