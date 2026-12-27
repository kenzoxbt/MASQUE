package kenzo.xbt.masque.ui

import android.content.Context
import kenzo.xbt.masque.core.ConnectionTester
import kenzo.xbt.masque.data.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface TestStatus {
    data object Running : TestStatus
    data class Done(val ok: Boolean, val pingMs: Long, val detail: String) : TestStatus
}

/** Runs the connection tests and keeps their outcome per configuration, so a test outlives the screen that began it. */
object TestController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val jobs = mutableMapOf<String, Job>()
    private val _status = MutableStateFlow<Map<String, TestStatus>>(emptyMap())

    val status: StateFlow<Map<String, TestStatus>> = _status

    fun run(context: Context, config: ServerConfig) {
        if (_status.value[config.id] is TestStatus.Running) return
        val appContext = context.applicationContext
        _status.update { it + (config.id to TestStatus.Running) }
        jobs[config.id] = scope.launch {
            val result = ConnectionTester.test(appContext, config)
            jobs.remove(config.id)
            _status.update { it + (config.id to TestStatus.Done(result.ok, result.pingMs, result.detail)) }
        }
    }

    /** Stops a running test and clears its outcome; the core it started is ended by the test itself. */
    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        _status.update { it - id }
    }

    fun forget(id: String) {
        cancel(id)
    }
}
