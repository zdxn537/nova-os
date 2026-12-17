package app.nova.automation

import app.nova.automation.UserProfiles.Problem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class UserProfilesTest {

    private val vehicle: VehicleProfile by lazy {
        val file = listOf("../vehicle-profiles/seal-u-dmi-dilink3.json", "nova/vehicle-profiles/seal-u-dmi-dilink3.json")
            .map { File(it) }.first { it.exists() }
        VehicleProfileCodec.parse(file.readText())
    }
    private val templates = ProfileTemplates.load()

    private fun mine(id: String = "eigen-mein-komfort", vararg steps: ActionStep) = Profile(
        id = id,
        name = "Mein Komfort",
        settings = steps.toList().ifEmpty {
            listOf(ActionStep.ActivateProfile("komfort-basis"), ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(2.0)))
        },
    )

    @Test
    fun `valid profile building on a template has no problems`() {
        assertEquals(emptyList<Problem>(), UserProfiles.problems(mine(), vehicle, templates))
    }

    @Test
    fun `finds bad values, unknown parts and missing name`() {
        val bad = mine(
            "eigen-x",
            ActionStep.Vehicle("seat.heat.driver", SignalValue.Num(9.0)),
            ActionStep.Vehicle("rocket.boost", SignalValue.Bool(true)),
            ActionStep.ActivateProfile("gibt-es-nicht"),
        ).copy(name = "")
        assertEquals(
            setOf(Problem.NAME_MISSING, Problem.INVALID_VALUE, Problem.UNKNOWN_ACTUATOR, Problem.UNKNOWN_PROFILE),
            UserProfiles.problems(bad, vehicle, templates).toSet(),
        )
        assertTrue(Problem.NO_SETTING in UserProfiles.problems(mine("eigen-y", ActionStep.Wait(1000)), vehicle, templates))
    }

    @Test
    fun `detects profiles that embed each other`() {
        val a = mine("eigen-a", ActionStep.ActivateProfile("eigen-b"))
        val b = mine("eigen-b", ActionStep.ActivateProfile("eigen-a"))
        assertTrue(Problem.CYCLE in UserProfiles.problems(b, vehicle, templates + a))
    }

    @Test
    fun `knows who uses a profile`() {
        val automation = Automation(
            id = "eigen-auto", name = "Morgens",
            triggers = listOf(Trigger.OnEvent("vehicle.power", "ON")),
            actions = listOf(ActionStep.ActivateProfile("eigen-mein-komfort")),
        )
        val other = mine("eigen-mehr", ActionStep.ActivateProfile("eigen-mein-komfort")).copy(name = "Mehr")
        assertEquals(listOf("Morgens", "Mehr"), UserProfiles.usedBy("eigen-mein-komfort", listOf(automation), listOf(mine(), other)))
    }

    @Test
    fun `round trip keeps own profiles only`() {
        val list = listOf(mine(), mine("eigen-zwei").copy(name = "Zwei", description = "Test"))
        assertEquals(list, UserProfiles.decode(UserProfiles.encode(list)))
        assertEquals(emptyList<Profile>(), UserProfiles.decode(UserProfiles.encode(templates)))
        assertEquals(emptyList<Profile>(), UserProfiles.decode("{"))
    }
}
