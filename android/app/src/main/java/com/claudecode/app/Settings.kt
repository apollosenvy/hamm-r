package com.claudecode.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Simple settings manager using SharedPreferences.
 */
object Settings {
    private const val PREFS_NAME = "claude_code_prefs"
    private const val KEY_SERVER_HOST = "server_host"
    private const val KEY_SERVER_PORT = "server_port"
    private const val KEY_SKIP_PERMISSIONS = "skip_permissions"

    private const val DEFAULT_HOST = "aegis.stonecat-macaroni.ts.net"
    private const val DEFAULT_PORT = 8765

    private lateinit var prefs: SharedPreferences

    private val _serverUrl = MutableStateFlow("ws://$DEFAULT_HOST:$DEFAULT_PORT")
    val serverUrl: StateFlow<String> = _serverUrl

    private val _skipPermissions = MutableStateFlow(false)
    val skipPermissions: StateFlow<Boolean> = _skipPermissions

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        updateUrl()
        _skipPermissions.value = prefs.getBoolean(KEY_SKIP_PERMISSIONS, false)
    }

    var serverHost: String
        get() = prefs.getString(KEY_SERVER_HOST, DEFAULT_HOST) ?: DEFAULT_HOST
        set(value) {
            prefs.edit().putString(KEY_SERVER_HOST, value).apply()
            updateUrl()
        }

    var serverPort: Int
        get() = prefs.getInt(KEY_SERVER_PORT, DEFAULT_PORT)
        set(value) {
            prefs.edit().putInt(KEY_SERVER_PORT, value).apply()
            updateUrl()
        }

    var skipPermissionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_SKIP_PERMISSIONS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SKIP_PERMISSIONS, value).apply()
            _skipPermissions.value = value
        }

    private fun updateUrl() {
        _serverUrl.value = "ws://$serverHost:$serverPort"
    }

    fun getWebSocketUrl(): String = _serverUrl.value
}
