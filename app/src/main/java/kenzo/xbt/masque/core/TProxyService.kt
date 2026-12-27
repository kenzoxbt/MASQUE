package kenzo.xbt.masque.core

/**
 * Bridge to hev-socks5-tunnel, which moves the packets of the VPN interface to the core's SOCKS5 listener.
 * The native library registers these methods on this class by its fully qualified name, so neither may be renamed
 * without rebuilding it (see native/build-hev.sh).
 */
@Suppress("FunctionName")
object TProxyService {
    init {
        System.loadLibrary("hev-socks5-tunnel")
    }

    @JvmStatic
    external fun TProxyStartService(configPath: String, fd: Int)

    @JvmStatic
    external fun TProxyStopService()

    // Required by hev-socks5-tunnel 2.9.3 JNI_OnLoad registration, even when the UI does not query tunnel stats.
    // JNI signature: ()[J
    @JvmStatic
    external fun TProxyGetStats(): LongArray
}
