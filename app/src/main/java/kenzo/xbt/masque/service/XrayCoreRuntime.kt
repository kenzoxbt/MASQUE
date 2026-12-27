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

    fun start(context: Context, config: ServerConfig, tunFd: Int, socksPort: Int? = null): CoreController {
        initialize(context)
        val controller = Libv2ray.newCoreController(Callback())
        try {
            controller.startLoop(XrayConfigBuilder.build(config, socksPort), tunFd)
            check(controller.isRunning) { "Xray Core did not enter the running state." }
            return controller
        } catch (error: Throwable) {
            runCatching { controller.stopLoop() }
            throw error
        }
    }

    fun stop(controller: CoreController) {
        controller.stopLoop()
    }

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
