package kenzo.xbt.masque.data

import android.content.Context
import android.content.SharedPreferences
import kenzo.xbt.masque.core.SecureStore
import org.json.JSONArray
import org.json.JSONException
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the saved configurations and the selected one in the app's private preferences. */
object ConfigRepository {
    private const val PREFS = "masque_configs"
    private const val KEY_LIST = "list"
    private const val KEY_ACTIVE = "active"

    private lateinit var prefs: SharedPreferences
    private val _configs = MutableStateFlow<List<ServerConfig>>(emptyList())
    private val _activeId = MutableStateFlow<String?>(null)

    val configs: StateFlow<List<ServerConfig>> = _configs
    val activeId: StateFlow<String?> = _activeId

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _configs.value = readList()
        if (_configs.value.isEmpty()) {
            val first = ServerConfig(id = newId(), remark = "My Config")
            _configs.value = listOf(first)
            persist()
        }
        val saved = prefs.getString(KEY_ACTIVE, null)
        _activeId.value = saved?.takeIf { id -> _configs.value.any { it.id == id } } ?: _configs.value.first().id
    }

    fun active(): ServerConfig? = _configs.value.firstOrNull { it.id == _activeId.value }

    fun find(id: String): ServerConfig? = _configs.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString()

    fun select(id: String) {
        if (find(id) == null) return
        _activeId.value = id
        prefs.edit().putString(KEY_ACTIVE, id).apply()
    }

    fun save(config: ServerConfig) {
        val list = _configs.value
        _configs.value = if (list.any { it.id == config.id }) {
            list.map { if (it.id == config.id) config else it }
        } else {
            list + config
        }
        persist()
    }

    /** Moves a saved configuration without changing the selected configuration. */
    fun move(fromId: String, toId: String) {
        val current = _configs.value
        val fromIndex = current.indexOfFirst { it.id == fromId }
        val toIndex = current.indexOfFirst { it.id == toId }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return

        val reordered = current.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)
        _configs.value = reordered
        persist()
    }

    /** Removes a configuration; the last one cannot be removed, so there is always something to connect with. */
    fun delete(id: String) {
        val list = _configs.value
        if (list.size <= 1) return
        _configs.value = list.filterNot { it.id == id }
        if (_activeId.value == id) select(_configs.value.first().id)
        persist()
    }

    private fun persist() {
        val array = JSONArray()
        _configs.value.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_LIST, SecureStore.encrypt(array.toString())).apply()
    }

    private fun readList(): List<ServerConfig> {
        val text = SecureStore.decrypt(prefs.getString(KEY_LIST, null) ?: return emptyList())
        return try {
            val array = JSONArray(text)
            List(array.length()) { ServerConfig.fromJson(array.getJSONObject(it)) }
        } catch (e: JSONException) {
            emptyList()
        }
    }
}
