package app.nova.automation

import app.nova.automation.UserAutomations.Problem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class UserAutomationsTest {

    private val vehicle: VehicleProfile by lazy {
        val file = listOf("../vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.first { it.exists() }
        VehicleProfileCodec.parse(file.readText())
    }
    private val registry = ProfileTemplates.registry()

    private fun morning() = Automation(
        id = "eigen-morgens-warm",
        name = "Morgens warm",
        triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
        conditions = Condition.Compare(SignalKey("temp.outside"), Op.LE, SignalValue.Num(5.0)),
        actions = listOf(
            ActionStep.Vehicle("climate.target.driver", SignalValue.Num(22.5)),
            ActionStep.Wait(5 * 60_000),
            ActionStep.ActivateProfile("winter-komfort"),
        ),
    )

    @Test
    fun `valid automation has no problems`() {
        assertEquals(emptyList<Problem>(), UserAutomations.problems(morning(), vehicle, registry, AutomationTemplates.load()))
    }

    @Test
    fun `finds every reason that blocks saving`() {
        val bad = morning().copy(
            name = " ",
            triggers = emptyList(),
            actions = listOf(
                ActionStep.Vehicle("climate.target.driver", SignalValue.Num(40.0)),
                ActionStep.Vehicle("rocket.boost", SignalValue.Bool(true)),
                ActionStep.ActivateProfile("gibt-es-nicht"),
            ),
        )
        val problems = UserAutomations.problems(bad, vehicle, registry, emptyList())
        assertEquals(
            setOf(Problem.NAME_MISSING, Problem.NO_TRIGGER, Problem.INVALID_VALUE, Problem.UNKNOWN_ACTUATOR, Problem.UNKNOWN_PROFILE),
            problems.toSet(),
        )
        val onlyWait = morning().copy(actions = listOf(ActionStep.Wait(1000)))
        assertTrue(Problem.NO_ACTION in UserAutomations.problems(onlyWait, vehicle, registry, emptyList()))
    }

    @Test
    fun `detects a loop through change events`() {
        val a = morning().copy(
            id = "eigen-a",
            triggers = listOf(Trigger.OnEvent("climate.power.changed")),
            actions = listOf(ActionStep.Vehicle("climate.recirc", SignalValue.Bool(true))),
        )
        val b = morning().copy(
            id = "eigen-b",
            triggers = listOf(Trigger.OnEvent("climate.recirc.changed")),
            actions = listOf(ActionStep.Vehicle("climate.power", SignalValue.Bool(true))),
        )
        assertTrue(Problem.TRIGGER_CYCLE in UserAutomations.problems(b, vehicle, registry, listOf(a)))
    }

    @Test
    fun `ids are readable, unique and keep templates apart`() {
        assertEquals("eigen-morgens-waermer", UserAutomations.newId("Morgens wärmer!", emptyList()))
        assertEquals("eigen-morgens-waermer-2", UserAutomations.newId("Morgens wärmer", listOf("eigen-morgens-waermer")))
        assertEquals("eigen-automation", UserAutomations.newId("  ", emptyList()))
    }

    @Test
    fun `round trip keeps own automations and drops broken files and foreign ids`() {
        val list = listOf(morning(), morning().copy(id = "eigen-zwei", name = "Zwei"))
        assertEquals(list, UserAutomations.decode(UserAutomations.encode(list)))
        assertEquals(emptyList<Automation>(), UserAutomations.decode("kaputt"))
        val foreign = UserAutomations.encode(listOf(morning().copy(id = "winterstart")))
        assertEquals(emptyList<Automation>(), UserAutomations.decode(foreign))
        val updated = UserAutomations.upsert(list, list[0].copy(name = "Neu"))
        assertEquals(listOf("Neu", "Zwei"), updated.map { it.name })
    }
}
