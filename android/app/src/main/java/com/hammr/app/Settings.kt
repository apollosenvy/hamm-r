package com.hammr.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Encrypted settings manager using EncryptedSharedPreferences.
 */
object Settings {
    private const val TAG = "Settings"
    private const val PREFS_NAME = "claude_code_encrypted_prefs"
    private const val KEY_SERVER_HOST = "server_host"
    private const val KEY_SERVER_PORT = "server_port"
    private const val KEY_SKIP_PERMISSIONS = "skip_permissions"
    private const val KEY_USE_WSS = "use_wss"
    private const val KEY_AUTH_TOKEN = "auth_token"
    private const val KEY_MODEL_NAME = "model_name"

    private const val DEFAULT_HOST = "your-server.example.com"
    private const val DEFAULT_PORT = 8765
    private const val DEFAULT_MODEL = "sonnet"

    private lateinit var prefs: SharedPreferences

    private val _serverUrl = MutableStateFlow("ws://$DEFAULT_HOST:$DEFAULT_PORT")
    val serverUrl: StateFlow<String> = _serverUrl

    private val _skipPermissions = MutableStateFlow(false)
    val skipPermissions: StateFlow<Boolean> = _skipPermissions

    private val _useWss = MutableStateFlow(false)
    val useWss: StateFlow<Boolean> = _useWss

    private val _modelName = MutableStateFlow(DEFAULT_MODEL)
    val modelName: StateFlow<String> = _modelName.asStateFlow()

    fun init(context: Context) {
        prefs = try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create encrypted prefs, falling back to standard", e)
            context.getSharedPreferences(PREFS_NAME + "_fallback", Context.MODE_PRIVATE)
        }

        _useWss.value = prefs.getBoolean(KEY_USE_WSS, false)
        _skipPermissions.value = prefs.getBoolean(KEY_SKIP_PERMISSIONS, false)
        _modelName.value = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL) ?: DEFAULT_MODEL
        updateUrl()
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

    var useWssEnabled: Boolean
        get() = prefs.getBoolean(KEY_USE_WSS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_USE_WSS, value).apply()
            _useWss.value = value
            updateUrl()
        }

    var authToken: String
        get() = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_AUTH_TOKEN, value).apply()
        }

    var modelNameSetting: String
        get() = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) {
            prefs.edit().putString(KEY_MODEL_NAME, value).apply()
            _modelName.value = value
        }

    private fun updateUrl() {
        val scheme = if (_useWss.value) "wss" else "ws"
        _serverUrl.value = "$scheme://$serverHost:$serverPort"
    }

    fun getWebSocketUrl(): String = _serverUrl.value
}
