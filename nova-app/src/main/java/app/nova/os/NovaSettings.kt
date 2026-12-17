package app.nova.os

import android.content.Context
import android.content.SharedPreferences

/** Einstellungen von NØVA, die ein Neustart überlebt. Klein, nur Schalter und Zeitstempel. */
class NovaSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Intro beim Kaltstart zeigen. */
    var introEnabled: Boolean
        get() = prefs.getBoolean(KEY_INTRO, true)
        set(value) = prefs.edit().putBoolean(KEY_INTRO, value).apply()

    /** Selbst nach Updates suchen, höchstens alle [UPDATE_INTERVAL_MS]. */
    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    var lastUpdateCheckMs: Long
        get() = prefs.getLong(KEY_LAST_CHECK, 0)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECK, value).apply()

    /** Gefundene neuere Version (Tag), null wenn aktuell oder unbekannt. */
    var availableUpdate: String?
        get() = prefs.getString(KEY_AVAILABLE, null)
        set(value) = prefs.edit().putString(KEY_AVAILABLE, value).apply()

    /** Ist eine automatische Prüfung fällig? Uhr zurückgestellt zählt als fällig. */
    fun updateCheckDue(nowMs: Long): Boolean {
        if (!autoUpdateCheck) return false
        val last = lastUpdateCheckMs
        return last == 0L || nowMs < last || nowMs - last >= UPDATE_INTERVAL_MS
    }

    companion object {
        const val UPDATE_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private const val FILE = "nova"
        private const val KEY_INTRO = "intro"
        private const val KEY_AUTO_UPDATE = "auto_update"
        private const val KEY_LAST_CHECK = "last_update_check"
        private const val KEY_AVAILABLE = "available_update"
    }
}
