package kenzo.xbt.masque.service

import android.content.Context
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import kenzo.xbt.masque.core.XrayConfigBuilder
import kenzo.xbt.masque.data.ServerConfig
import java.util.concurrent.atomic.AtomicBoolean

/** Owns Xray's native runtime independently from the Aether process and HEV tunnel. */
object XrayCoreRuntime {
    private val initialized = AtomicBoolean(false)
    private val lock = Any()

    // Xray allows at most one core instance per process: a second instance replaces the
    // outbound manager and DNS client the first one dials with, which breaks or crashes
    // the running tunnel. Every start therefore goes through this single slot, whether
    // it comes from the VPN session or from a connection test.
    private var active: CoreController? = null

    fun start(context: Context, config: ServerConfig, tunFd: Int, socksPort: Int? = null): CoreController =
        synchronized(lock) {
            check(active == null) { "Xray Core is already running; stop it before starting another." }
            initialize(context)
            val controller = Libv2ray.newCoreController(Callback())
            try {
                controller.startLoop(XrayConfigBuilder.build(config, socksPort), tunFd)
                check(controller.isRunning) { "Xray Core did not enter the running state." }
            } catch (error: Throwable) {
                runCatching { controller.stopLoop() }
                throw error
            }
            active = controller
            controller
        }

    fun stop(controller: CoreController) {
        synchronized(lock) {
            try {
                controller.stopLoop()
            } finally {
                if (active === controller) active = null
            }
        }
    }

    fun activeController(): CoreController? = synchronized(lock) { active }

    /**
     * A real request through the running core, in milliseconds. Throws when the tunnel
     * carries no traffic, so Connected is never shown for a dead Xray tunnel.
     */
    fun measureDelay(controller: CoreController): Long =
        controller.measureDelay("http://1.1.1.1/cdn-cgi/trace")

    private fun initialize(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            try {
                Seq.setContext(context.applicationContext)
                Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            } catch (error: Throwable) {
                initialized.set(false)
                throw error
            }
        }
    }

    private class Callback : CoreCallbackHandler {
        override fun startup(): Long = 0L
        override fun shutdown(): Long = 0L
        override fun onEmitStatus(code: Long, message: String?): Long = 0L
    }
}
