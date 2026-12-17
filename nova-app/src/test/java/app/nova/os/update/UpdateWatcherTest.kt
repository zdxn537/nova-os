package app.nova.os.update

import org.robolectric.RuntimeEnvironment
import app.nova.os.NovaSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Automatische Update-Suche: wann sie fällig ist und was sie sich merkt. Ohne Netz. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class UpdateWatcherTest {

    private val context: android.content.Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun checksAtMostEverySixHoursAndOnlyWhenSwitchedOn() {
        val settings = NovaSettings(context)
        assertTrue(settings.updateCheckDue(1_000))
        settings.lastUpdateCheckMs = 1_000
        assertFalse(settings.updateCheckDue(1_000 + NovaSettings.UPDATE_INTERVAL_MS - 1))
        assertTrue(settings.updateCheckDue(1_000 + NovaSettings.UPDATE_INTERVAL_MS))
        assertTrue(settings.updateCheckDue(500)) // Uhr zurückgestellt
        settings.autoUpdateCheck = false
        assertFalse(settings.updateCheckDue(10 * NovaSettings.UPDATE_INTERVAL_MS))
    }

    @Test
    fun remembersOnlyNewerVersionsAndForgetsInstalledOnes() {
        val settings = NovaSettings(context)
        settings.availableUpdate = "v99.0.0"
        assertEquals("v99.0.0", UpdateWatcher.pending(context))
        settings.availableUpdate = "v0.0.1"
        assertNull(UpdateWatcher.pending(context))
        assertNull(settings.availableUpdate)
    }
}
