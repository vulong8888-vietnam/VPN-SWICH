package com.example.vpnswitch.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Lưu danh sách server và server đang chọn vào SharedPreferences (dạng JSON). */
class ServerRepository private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("servers", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _servers = MutableStateFlow(load())
    val servers: StateFlow<List<ServerConfig>> = _servers.asStateFlow()

    private val _selectedId = MutableStateFlow(prefs.getString(KEY_SELECTED, null))
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    fun selected(): ServerConfig? = _servers.value.firstOrNull { it.id == _selectedId.value }

    fun add(items: List<ServerConfig>) {
        if (items.isEmpty()) return
        save(_servers.value + items)
        if (_selectedId.value == null) select(items.first().id)
    }

    fun remove(id: String) {
        save(_servers.value.filterNot { it.id == id })
        if (_selectedId.value == id) select(_servers.value.firstOrNull()?.id)
    }

    fun select(id: String?) {
        _selectedId.value = id
        prefs.edit().putString(KEY_SELECTED, id).apply()
    }

    private fun save(list: List<ServerConfig>) {
        _servers.value = list
        prefs.edit().putString(KEY_LIST, json.encodeToString(list)).apply()
    }

    private fun load(): List<ServerConfig> =
        prefs.getString(KEY_LIST, null)?.let {
            runCatching { json.decodeFromString<List<ServerConfig>>(it) }.getOrNull()
        } ?: emptyList()

    companion object {
        private const val KEY_LIST = "list"
        private const val KEY_SELECTED = "selected"

        @Volatile private var instance: ServerRepository? = null
        fun get(context: Context): ServerRepository =
            instance ?: synchronized(this) {
                instance ?: ServerRepository(context).also { instance = it }
            }
    }
}
