# hev-socks5-tunnel registers its native methods on this class by name.
-keep class kenzo.xbt.masque.core.TProxyService { *; }

# Xray is provided through gomobile; keep its generated Java/JNI surface intact.
-keep class libv2ray.** { *; }
-keep class go.** { *; }

# Enum names are persisted in saved configurations.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
