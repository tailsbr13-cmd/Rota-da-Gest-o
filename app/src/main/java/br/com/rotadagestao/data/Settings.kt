package br.com.rotadagestao.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val label: String) { DARK("Escuro"), LIGHT("Claro"), SYSTEM("Igual ao celular") }

data class SettingsState(
    val theme: ThemeMode = ThemeMode.DARK,
    val notifications: Boolean = true,
    val askedNotificationPermission: Boolean = false,
    val lastTruckId: Long? = null
)

/** Preferências simples guardadas no próprio aparelho. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("rota_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state

    private fun read() = SettingsState(
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", ThemeMode.DARK.name)!!) }.getOrDefault(ThemeMode.DARK),
        notifications = prefs.getBoolean("notifications", true),
        askedNotificationPermission = prefs.getBoolean("asked_notif", false),
        lastTruckId = prefs.getLong("last_truck", -1L).takeIf { it > 0 }
    )

    fun setTheme(t: ThemeMode) { prefs.edit().putString("theme", t.name).apply(); _state.value = read() }
    fun setNotifications(on: Boolean) { prefs.edit().putBoolean("notifications", on).apply(); _state.value = read() }
    fun setAskedNotificationPermission() { prefs.edit().putBoolean("asked_notif", true).apply(); _state.value = read() }
    fun setLastTruck(id: Long) { prefs.edit().putLong("last_truck", id).apply(); _state.value = read() }

    /** Exporta as preferências para o backup. */
    fun toMap(): Map<String, Any?> = mapOf(
        "theme" to _state.value.theme.name,
        "notifications" to _state.value.notifications
    )

    fun restore(map: Map<String, Any?>) {
        (map["theme"] as? String)?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull()?.let { prefs.edit().putString("theme", it.name).apply() } }
        (map["notifications"] as? Boolean)?.let { prefs.edit().putBoolean("notifications", it).apply() }
        _state.value = read()
    }

    companion object {
        @Volatile private var instance: Settings? = null
        fun get(context: Context): Settings = instance ?: synchronized(this) {
            instance ?: Settings(context).also { instance = it }
        }
    }
}
