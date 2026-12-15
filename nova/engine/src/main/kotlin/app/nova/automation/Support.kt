package app.nova.automation

/**
 * Merkt sich, welche Aktoren der Nutzer zuletzt selbst bedient hat. Solange ein Aktor
 * gesperrt ist, verwirft die Engine Automationsaktionen darauf (Vorrang manueller
 * Bedienung, Machbarkeitsanalyse 10.4). Das Sperren/Entsperren steuert die NØVA Bridge:
 * Meldet das Fahrzeug eine Änderung, die nicht von NØVA ausgelöst wurde, ruft sie [lock];
 * z. B. beim nächsten Fahrzeugstart ruft sie [unlockAll].
 */
class ManualOverrideRegistry {
    private val locked = HashSet<String>()

    fun lock(actuator: String) { locked += actuator }
    fun unlock(actuator: String) { locked -= actuator }
    fun unlockAll() { locked.clear() }
    fun isLocked(actuator: String): Boolean = actuator in locked
    fun lockedActuators(): Set<String> = locked.toSet()
}

/**
 * Führt Buch über Ausführungen je Automation, um [Limits] durchzusetzen:
 * Mindestabstand (cooldown) und maximale Läufe pro Stunde.
 */
class RunHistory {
    enum class Verdict { OK, COOLDOWN, RATE_LIMIT }

    private val runs = HashMap<String, MutableList<Long>>()

    fun check(automation: Automation, nowMs: Long): Verdict {
        val times = runs[automation.id].orEmpty()
        val last = times.maxOrNull()
        if (last != null && automation.limits.cooldownMillis > 0 &&
            nowMs - last < automation.limits.cooldownMillis
        ) {
            return Verdict.COOLDOWN
        }
        if (automation.limits.maxRunsPerHour != Int.MAX_VALUE) {
            val windowStart = nowMs - HOUR_MS
            val inWindow = times.count { it > windowStart }
            if (inWindow >= automation.limits.maxRunsPerHour) return Verdict.RATE_LIMIT
        }
        return Verdict.OK
    }

    fun record(automationId: String, nowMs: Long) {
        val list = runs.getOrPut(automationId) { mutableListOf() }
        list += nowMs
        // Alte Einträge außerhalb des Stundenfensters beschneiden, damit die Liste nicht wächst.
        val windowStart = nowMs - HOUR_MS
        if (list.size > 1) list.retainAll { it > windowStart || it == list.last() }
    }

    fun runCount(automationId: String): Int = runs[automationId]?.size ?: 0

    private companion object {
        const val HOUR_MS: Long = 60 * 60 * 1000
    }
}
