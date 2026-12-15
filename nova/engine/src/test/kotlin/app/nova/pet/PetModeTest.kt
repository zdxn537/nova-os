package app.nova.pet

import app.nova.automation.ActionStep
import app.nova.automation.MapSignalSnapshot
import app.nova.automation.SignalValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PetModeTest {

    private fun targetOf(actions: List<ActionStep>): Double =
        actions.filterIsInstance<ActionStep.Vehicle>()
            .first { it.actuator == "climate.target.driver" }
            .let { (it.value as SignalValue.Num).value }

    @Test
    fun `start turns climate on and sets target`() {
        val s = PetModeController(PetModeController.Config(targetTempC = 21.0)).start()
        assertTrue(s.running)
        assertEquals(PetModeController.Level.OK, s.level)
        assertTrue(s.actions.any { it == ActionStep.Vehicle("climate.power", SignalValue.Bool(true)) })
        assertEquals(21.0, targetOf(s.actions))
    }

    @Test
    fun `evaluate before start yields nothing`() {
        val s = PetModeController().evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(22.0)))
        assertEquals(false, s.running)
        assertTrue(s.actions.isEmpty())
    }

    @Test
    fun `comfortable outside stays OK and keeps re-asserting climate`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(18.0)))
        assertEquals(PetModeController.Level.OK, s.level)
        assertNull(s.reason)
        assertEquals(2, s.actions.size)
    }

    @Test
    fun `hot outside is critical`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(34.0)))
        assertEquals(PetModeController.Level.CRITICAL, s.level)
        assertTrue(s.reason!!.contains("Überhitzung"))
    }

    @Test
    fun `cold outside is critical`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(-10.0)))
        assertEquals(PetModeController.Level.CRITICAL, s.level)
    }

    @Test
    fun `near the limit warns`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(28.0)))
        assertEquals(PetModeController.Level.WARN, s.level)
    }

    @Test
    fun `unknown outside warns`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(MapSignalSnapshot.of(0))
        assertEquals(PetModeController.Level.WARN, s.level)
    }

    @Test
    fun `power off is critical even when outside is mild`() {
        val c = PetModeController()
        c.start()
        val s = c.evaluate(
            MapSignalSnapshot.of(
                0,
                "temp.outside" to SignalValue.Num(20.0),
                "vehicle.power" to SignalValue.Enum("OFF"),
            ),
        )
        assertEquals(PetModeController.Level.CRITICAL, s.level)
        assertTrue(s.reason!!.contains("Fahrzeug ist aus"))
    }

    @Test
    fun `stop halts and requests no actions`() {
        val c = PetModeController()
        c.start()
        val s = c.stop()
        assertEquals(false, s.running)
        assertTrue(s.actions.isEmpty())
        assertTrue(c.evaluate(MapSignalSnapshot.of(0, "temp.outside" to SignalValue.Num(40.0))).actions.isEmpty())
    }
}
