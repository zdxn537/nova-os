package app.nova.os

import android.content.Context

/** Versionsangaben der installierten App (für Anzeige und Update-Vergleich). */
object BuildInfo {
    @Suppress("DEPRECATION")
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "0.0.0"
}
