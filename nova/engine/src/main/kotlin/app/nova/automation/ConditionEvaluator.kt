package app.nova.automation

/** Dreiwertiges Ergebnis einer Bedingungsauswertung. */
enum class Tri { TRUE, FALSE, UNKNOWN }

/**
 * Wertet einen [Condition]-Baum gegen einen [SignalSnapshot] aus.
 *
 * Grundregel (Sicherheit vor Komfort): Ein Vergleich, dessen Signal nicht die Qualität
 * [Quality.OK] hat oder fehlt, ergibt [Tri.UNKNOWN]. UNKNOWN wird von der Engine wie
 * „Bedingung nicht erfüllt“ behandelt, damit eine Automation nie auf veralteten oder
 * ungültigen Fahrzeugdaten feuert.
 *
 * Verknüpfung (Kleene-Logik):
 *  - All: FALSE sobald ein Zweig FALSE; sonst UNKNOWN wenn einer UNKNOWN; sonst TRUE.
 *  - Any: TRUE sobald ein Zweig TRUE; sonst UNKNOWN wenn einer UNKNOWN; sonst FALSE.
 *  - Not: kehrt TRUE/FALSE um, UNKNOWN bleibt UNKNOWN.
 */
object ConditionEvaluator {

    fun evaluate(condition: Condition, snapshot: SignalSnapshot): Tri {
        return when (condition) {
        is Condition.Always -> Tri.TRUE
        is Condition.Compare -> evaluateCompare(condition, snapshot)
        is Condition.Not -> when (evaluate(condition.of, snapshot)) {
            Tri.TRUE -> Tri.FALSE
            Tri.FALSE -> Tri.TRUE
            Tri.UNKNOWN -> Tri.UNKNOWN
        }
        is Condition.All -> {
            if (condition.of.isEmpty()) return Tri.TRUE
            var sawUnknown = false
            for (c in condition.of) {
                when (evaluate(c, snapshot)) {
                    Tri.FALSE -> return Tri.FALSE
                    Tri.UNKNOWN -> sawUnknown = true
                    Tri.TRUE -> {}
                }
            }
            if (sawUnknown) Tri.UNKNOWN else Tri.TRUE
        }
        is Condition.Any -> {
            if (condition.of.isEmpty()) return Tri.FALSE
            var sawUnknown = false
            for (c in condition.of) {
                when (evaluate(c, snapshot)) {
                    Tri.TRUE -> return Tri.TRUE
                    Tri.UNKNOWN -> sawUnknown = true
                    Tri.FALSE -> {}
                }
            }
            if (sawUnknown) Tri.UNKNOWN else Tri.FALSE
        }
        }
    }

    private fun evaluateCompare(c: Condition.Compare, snapshot: SignalSnapshot): Tri {
        val sample = snapshot.sample(c.signal)
        if (sample == null || sample.quality != Quality.OK || sample.value == null) {
            return Tri.UNKNOWN
        }
        val actual = sample.value
        return when (c.op) {
            Op.EQ -> fromBool(valuesEqual(actual, c.value))
            Op.NE -> fromBool(!valuesEqual(actual, c.value))
            Op.LT, Op.LE, Op.GT, Op.GE -> compareNumeric(actual, c.op, c.value)
        }
    }

    /** Zahlvergleich. Nur [SignalValue.Num] auf beiden Seiten ist vergleichbar, sonst UNKNOWN. */
    private fun compareNumeric(actual: SignalValue, op: Op, expected: SignalValue): Tri {
        val a = (actual as? SignalValue.Num)?.value ?: return Tri.UNKNOWN
        val e = (expected as? SignalValue.Num)?.value ?: return Tri.UNKNOWN
        val result = when (op) {
            Op.LT -> a < e
            Op.LE -> a <= e
            Op.GT -> a > e
            Op.GE -> a >= e
            else -> return Tri.UNKNOWN
        }
        return fromBool(result)
    }

    private fun valuesEqual(a: SignalValue, b: SignalValue): Boolean = when {
        a is SignalValue.Num && b is SignalValue.Num -> a.value == b.value
        a is SignalValue.Bool && b is SignalValue.Bool -> a.value == b.value
        a is SignalValue.Text && b is SignalValue.Text -> a.value == b.value
        a is SignalValue.Enum && b is SignalValue.Enum -> a.value == b.value
        else -> false
    }

    private fun fromBool(b: Boolean): Tri = if (b) Tri.TRUE else Tri.FALSE
}
