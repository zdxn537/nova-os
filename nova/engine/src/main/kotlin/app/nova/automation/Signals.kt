package app.nova.automation

/**
 * Typisierte Lesezugriffe auf einen [SignalSnapshot] mit Qualitätsschranke.
 *
 * Grundregel wie im [ConditionEvaluator] (Sicherheit vor Komfort): Ein Signal, das fehlt oder
 * nicht die Qualität [Quality.OK] trägt, liefert null. Abgeleitete Schichten (Energy, Pet) sollen
 * so niemals auf veralteten oder ungültigen Fahrzeugdaten rechnen.
 */
object Signals {

    private fun okValue(snapshot: SignalSnapshot, key: String): SignalValue? {
        val sample = snapshot.sample(SignalKey(key))
        return if (sample != null && sample.quality == Quality.OK) sample.value else null
    }

    fun num(snapshot: SignalSnapshot, key: String): Double? =
        (okValue(snapshot, key) as? SignalValue.Num)?.value

    fun bool(snapshot: SignalSnapshot, key: String): Boolean? =
        (okValue(snapshot, key) as? SignalValue.Bool)?.value

    /** Liest [SignalValue.Enum] oder [SignalValue.Text] als String. */
    fun text(snapshot: SignalSnapshot, key: String): String? = when (val v = okValue(snapshot, key)) {
        is SignalValue.Enum -> v.value
        is SignalValue.Text -> v.value
        else -> null
    }
}
