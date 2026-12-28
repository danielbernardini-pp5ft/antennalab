package br.org.antennalab.data

import android.content.Context
import java.util.UUID

/** Preferências simples do aplicativo (arquivo privado SharedPreferences). */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("antennalab_settings", Context.MODE_PRIVATE)

    var diagnosticsAutoSend: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SEND, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SEND, value).apply()

    var updateAutoCheck: Boolean
        get() = prefs.getBoolean(KEY_UPDATE_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_UPDATE_AUTO, value).apply()

    var updateLastCheckMs: Long
        get() = prefs.getLong(KEY_UPDATE_LAST_CHECK, 0)
        set(value) = prefs.edit().putLong(KEY_UPDATE_LAST_CHECK, value).apply()

    var updateAvailableJson: String
        get() = prefs.getString(KEY_UPDATE_AVAILABLE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_UPDATE_AVAILABLE, value).apply()

    var firstLaunchMs: Long
        get() = prefs.getLong(KEY_FIRST_LAUNCH, 0)
        set(value) = prefs.edit().putLong(KEY_FIRST_LAUNCH, value).apply()

    var lastOpenMs: Long
        get() = prefs.getLong(KEY_LAST_OPEN, 0)
        set(value) = prefs.edit().putLong(KEY_LAST_OPEN, value).apply()

    /** Identificador aleatório da instalação; não é ligado a conta nem a dados pessoais. */
    val installationId: String
        get() {
            val existing = prefs.getString(KEY_INSTALL_ID, null)
            if (existing != null) return existing
            val created = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_INSTALL_ID, created).apply()
            return created
        }

    var preferredUsbKey: String
        get() = prefs.getString(KEY_PREFERRED_USB, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PREFERRED_USB, value).apply()

    companion object {
        private const val KEY_AUTO_SEND = "diagnostics_auto_send"
        private const val KEY_UPDATE_AUTO = "update_auto_check"
        private const val KEY_UPDATE_LAST_CHECK = "update_last_check_ms"
        private const val KEY_UPDATE_AVAILABLE = "update_available_json"
        private const val KEY_FIRST_LAUNCH = "first_launch_ms"
        private const val KEY_LAST_OPEN = "last_open_ms"
        private const val KEY_INSTALL_ID = "installation_id"
        private const val KEY_PREFERRED_USB = "preferred_usb_key"
    }
}
