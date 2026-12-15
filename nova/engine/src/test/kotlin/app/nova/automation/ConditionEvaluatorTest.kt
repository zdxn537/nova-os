package app.nova.automation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConditionEvaluatorTest {

    private fun snap(vararg entries: Pair<String, SignalValue>) =
        MapSignalSnapshot.of(1_000, *entries)

    @Test
    fun `numeric comparison true and false`() {
        val snap = snap("temp.outside" to SignalValue.Num(-3.0))
        val lte0 = Condition.Compare(SignalKey("temp.outside"), Op.LE, SignalValue.Num(0.0))
        val gt0 = Condition.Compare(SignalKey("temp.outside"), Op.GT, SignalValue.Num(0.0))
        assertEquals(Tri.TRUE, ConditionEvaluator.evaluate(lte0, snap))
        assertEquals(Tri.FALSE, ConditionEvaluator.evaluate(gt0, snap))
    }

    @Test
    fun `missing signal is unknown`() {
        val snap = snap("temp.outside" to SignalValue.Num(5.0))
        val c = Condition.Compare(SignalKey("temp.inside"), Op.GT, SignalValue.Num(20.0))
        assertEquals(Tri.UNKNOWN, ConditionEvaluator.evaluate(c, snap))
    }

    @Test
    fun `stale or invalid quality is unknown`() {
        val stale = MapSignalSnapshot(
            mapOf(SignalKey("soc") to Sample(SignalValue.Num(50.0), 0, Quality.STALE)),
        )
        val invalid = MapSignalSnapshot(
            mapOf(SignalKey("soc") to Sample(SignalValue.Num(50.0), 0, Quality.INVALID)),
        )
        val c = Condition.Compare(SignalKey("soc"), Op.GE, SignalValue.Num(20.0))
        assertEquals(Tri.UNKNOWN, ConditionEvaluator.evaluate(c, stale))
        assertEquals(Tri.UNKNOWN, ConditionEvaluator.evaluate(c, invalid))
    }

    @Test
    fun `all is false if one branch false even with unknown present`() {
        val snap = snap("a" to SignalValue.Num(1.0)) // b fehlt -> unknown
        val cond = Condition.All(
            listOf(
                Condition.Compare(SignalKey("a"), Op.EQ, SignalValue.Num(2.0)), // false
                Condition.Compare(SignalKey("b"), Op.EQ, SignalValue.Num(1.0)), // unknown
            ),
        )
        assertEquals(Tri.FALSE, ConditionEvaluator.evaluate(cond, snap))
    }

    @Test
    fun `all is unknown if no false but an unknown`() {
        val snap = snap("a" to SignalValue.Num(2.0)) // b fehlt -> unknown
        val cond = Condition.All(
            listOf(
                Condition.Compare(SignalKey("a"), Op.EQ, SignalValue.Num(2.0)), // true
                Condition.Compare(SignalKey("b"), Op.EQ, SignalValue.Num(1.0)), // unknown
            ),
        )
        assertEquals(Tri.UNKNOWN, ConditionEvaluator.evaluate(cond, snap))
    }

    @Test
    fun `any is true if one branch true`() {
        val snap = snap("a" to SignalValue.Num(2.0))
        val cond = Condition.Any(
            listOf(
                Condition.Compare(SignalKey("b"), Op.EQ, SignalValue.Num(1.0)), // unknown
                Condition.Compare(SignalKey("a"), Op.EQ, SignalValue.Num(2.0)), // true
            ),
        )
        assertEquals(Tri.TRUE, ConditionEvaluator.evaluate(cond, snap))
    }

    @Test
    fun `not inverts true and false but keeps unknown`() {
        val snap = snap("a" to SignalValue.Num(2.0))
        val t = Condition.Compare(SignalKey("a"), Op.EQ, SignalValue.Num(2.0))
        val u = Condition.Compare(SignalKey("x"), Op.EQ, SignalValue.Num(2.0))
        assertEquals(Tri.FALSE, ConditionEvaluator.evaluate(Condition.Not(t), snap))
        assertEquals(Tri.UNKNOWN, ConditionEvaluator.evaluate(Condition.Not(u), snap))
    }

    @Test
    fun `enum equality for gear`() {
        val snap = snap("vehicle.gear" to SignalValue.Enum("P"))
        val isP = Condition.Compare(SignalKey("vehicle.gear"), Op.EQ, SignalValue.Enum("P"))
        val isD = Condition.Compare(SignalKey("vehicle.gear"), Op.EQ, SignalValue.Enum("D"))
        assertEquals(Tri.TRUE, ConditionEvaluator.evaluate(isP, snap))
        assertEquals(Tri.FALSE, ConditionEvaluator.evaluate(isD, snap))
    }
}
