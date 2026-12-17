package app.nova.os

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rendert jeden NØVA-Bildschirm mit echter Grafik (Robolectric NATIVE) als PNG nach
 * nova-app/build/reports/nova-screens/. Querformat 1920×1080 (hdpi) entspricht dem
 * DiLink-Display im SEAL U; Hochformat für das drehbare Display. Animationen werden bis
 * zum Ende abgespielt; das Intro zusätzlich in drei Zwischenbildern.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-w1280dp-h720dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @Before
    fun freshRuntime() {
        NovaRuntime.resetForTest()
        NovaHomeActivity.resetIntroForTest(shown = true)
        installSampleApps()
    }

    @After
    fun cleanUp() = NovaRuntime.resetForTest()

    /**
     * Intro als Storyboard: die Zeichnung in drei Phasen. Robolectric spielt Animatoren ohne
     * Fenster sofort ab; das Timing selbst gehört auf Gerät oder Emulator.
     */
    @Test
    fun intro() {
        NovaHomeActivity.resetIntroForTest(shown = false)
        val controller = Robolectric.buildActivity(NovaHomeActivity::class.java).create().start().postCreate(null).resume()
        val activity = controller.get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val overlay = root.getChildAt(1) as ViewGroup
        val logo = overlay.getChildAt(0) as NovaLogoView
        val word = overlay.getChildAt(1) as TextView
        for ((step, name) in listOf(Triple(0.35f, 0f, 0.9f) to "00-intro-1", Triple(0.8f, 0.35f, 0.65f) to "00-intro-2", Triple(1f, 1f, 0.35f) to "00-intro-3")) {
            logo.progress = step.first
            word.alpha = step.second
            word.letterSpacing = step.third
            render(activity, name)
        }
        controller.pause().stop().destroy()
    }

    @Test
    fun home() = capture(NovaHomeActivity::class.java, "01-home")

    @Test
    fun homePortrait() {
        RuntimeEnvironment.setQualifiers("de-w720dp-h1280dp-port-hdpi")
        capture(NovaHomeActivity::class.java, "01-home-hochformat")
    }

    @Test
    fun apps() = capture(AppsActivity::class.java, "07-apps")

    @Test
    fun energy() = capture(EnergyActivity::class.java, "02-energie")

    @Test
    fun profiles() = capture(ProfilesActivity::class.java, "03-komfort") { activity ->
        click(activity, "Anwenden")
    }

    @Test
    fun automations() = capture(AutomationsActivity::class.java, "04-automationen") { activity ->
        click(activity, "Winterstart einschalten")
        click(activity, "Persönlicher Fahrzeugstart einschalten")
        click(activity, "Sommerstart einschalten")
        click(activity, "Zündung an")
        click(activity, "Testen")
    }

    @Test
    fun automationEditor() {
        val runtime = NovaRuntime.get(RuntimeEnvironment.getApplication())
        val automation = app.nova.automation.Automation(
            id = "eigen-morgens-warm",
            name = "Morgens warm",
            triggers = listOf(app.nova.automation.Trigger.OnEvent("vehicle.power", "ON")),
            conditions = app.nova.automation.Condition.Compare(
                app.nova.automation.SignalKey("temp.outside"), app.nova.automation.Op.LE, app.nova.automation.SignalValue.Num(5.0),
            ),
            actions = listOf(
                app.nova.automation.ActionStep.Vehicle("climate.target.driver", app.nova.automation.SignalValue.Num(22.5)),
                app.nova.automation.ActionStep.Vehicle("seat.heat.driver", app.nova.automation.SignalValue.Num(3.0)),
                app.nova.automation.ActionStep.Wait(10 * 60_000),
                app.nova.automation.ActionStep.ActivateProfile("winter-komfort"),
            ),
        )
        assertTrue(runtime.saveAutomation(automation).isEmpty())
        val intent = android.content.Intent(RuntimeEnvironment.getApplication(), AutomationEditorActivity::class.java)
            .putExtra(AutomationEditorActivity.EXTRA_ID, automation.id)
        val controller = Robolectric.buildActivity(AutomationEditorActivity::class.java, intent).setup()
        advanceTo(1500)
        click(controller.get(), "Testen")
        render(controller.get(), "09-automation-editor")
        controller.pause().stop().destroy()
    }

    @Test
    fun profileEditor() {
        val runtime = NovaRuntime.get(RuntimeEnvironment.getApplication())
        val profile = app.nova.automation.Profile(
            id = "eigen-langstrecke",
            name = "Langstrecke",
            description = "Entspannt über die Autobahn",
            settings = listOf(
                app.nova.automation.ActionStep.ActivateProfile("komfort-basis"),
                app.nova.automation.ActionStep.Vehicle("seat.vent.driver", app.nova.automation.SignalValue.Num(2.0)),
                app.nova.automation.ActionStep.Vehicle("ambient.brightness", app.nova.automation.SignalValue.Num(3.0)),
            ),
        )
        assertTrue(runtime.saveProfile(profile).isEmpty())
        val intent = android.content.Intent(RuntimeEnvironment.getApplication(), ProfileEditorActivity::class.java)
            .putExtra(ProfileEditorActivity.EXTRA_ID, profile.id)
        val controller = Robolectric.buildActivity(ProfileEditorActivity::class.java, intent).setup()
        advanceTo(1500)
        click(controller.get(), "Anwenden")
        render(controller.get(), "10-profil-editor")
        controller.pause().stop().destroy()
    }

    @Test
    fun functions() {
        val runtime = NovaRuntime.get(RuntimeEnvironment.getApplication())
        runtime.setVerdict("climate.power", app.nova.automation.CapabilityConfirmations.Verdict.CONFIRMED)
        runtime.setVerdict("climate.target.driver", app.nova.automation.CapabilityConfirmations.Verdict.CONFIRMED)
        runtime.setVerdict("ambient.color", app.nova.automation.CapabilityConfirmations.Verdict.FAILED)
        capture(FunctionsActivity::class.java, "11-fahrzeugfunktionen")
    }

    @Test
    fun licenses() = capture(LicensesActivity::class.java, "12-lizenzen")

    @Test
    fun dogMode() = capture(PetModeActivity::class.java, "05-dog-mode") { activity ->
        click(activity, "Dog Mode starten")
    }

    @Test
    fun system() = capture(SystemActivity::class.java, "06-system")

    /** Kontaktbogen aller Symbole in Ringen, zur Sichtprüfung des Icon-Sets. */
    @Test
    fun icons() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val names = R.drawable::class.java.fields.filter { it.name.startsWith("ic_") && it.name != "ic_nova" }.sortedBy { it.name }
        val grid = GridLayout(activity).apply { columnCount = 7 }
        for (field in names) {
            grid.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(0, NovaUi.dp(activity, 16), 0, NovaUi.dp(activity, 16))
                addView(NovaUi.ringIcon(activity, field.getInt(null), 72))
                addView(NovaUi.text(activity, field.name.removePrefix("ic_"), 13f, NovaUi.GRAPHITE).apply { setPadding(0, 12, 0, 0) })
            }, GridLayout.LayoutParams().apply { width = NovaUi.dp(activity, 170) })
        }
        activity.setContentView(FrameLayoutWithBg(activity, grid))
        shadowOf(Looper.getMainLooper()).idle()
        render(activity, "08-icons")
    }

    private fun <T : Activity> capture(type: Class<T>, name: String, interact: (Activity) -> Unit = {}) {
        val controller = Robolectric.buildActivity(type).setup()
        val activity = controller.get()
        advanceTo(1500)
        interact(activity)
        advanceTo(1500)
        render(activity, name)

        // Vollständige Seite: Inhalt des ersten Scrollbereichs in voller Höhe.
        val scroll = descendants(activity.window.decorView).filterIsInstance<ScrollView>().firstOrNull()
        val page = scroll?.getChildAt(0)
        if (page != null && page.height > scroll.height) {
            val pad = NovaUi.dp(activity, NovaUi.SCREEN_PAD_DP)
            write(page, activity.resources.displayMetrics.widthPixels, page.height + pad, "$name-ganz", offsetX = pad)
        }
        controller.pause().stop().destroy()
    }

    private fun advanceTo(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    }

    private fun render(activity: Activity, name: String) {
        val metrics = activity.resources.displayMetrics
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        write(decor, metrics.widthPixels, metrics.heightPixels, name)
    }

    private fun write(view: View, width: Int, height: Int, name: String, offsetX: Int = 0) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(NovaUi.BG)
            canvas.translate(offsetX.toFloat(), 0f)
            view.draw(canvas)
            val out = File(reportDir(), "$name.png")
            out.parentFile!!.mkdirs()
            out.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    /** Klickt die erste anklickbare Fläche mit dieser Beschriftung (Text oder contentDescription). */
    private fun click(activity: Activity, label: String) {
        val target = descendants(activity.window.decorView).firstOrNull {
            it.isClickable && (it.contentDescription?.toString() == label || (it is TextView && it.text.toString() == label))
        } ?: error("Keine Schaltfläche „$label“")
        target.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun descendants(view: View): List<View> =
        if (view is ViewGroup) listOf(view) + (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) }
        else listOf(view)

    private fun reportDir(): File {
        val cwd = File(System.getProperty("user.dir")!!)
        val module = if (cwd.name == "nova-app") cwd else File(cwd, "nova-app")
        return File(module, "build/reports/nova-screens")
    }

    @Suppress("FunctionName")
    private fun FrameLayoutWithBg(activity: Activity, child: View) = android.widget.FrameLayout(activity).apply {
        setBackgroundColor(NovaUi.BG)
        val pad = NovaUi.dp(activity, 40)
        setPadding(pad, pad, pad, pad)
        addView(child)
    }

    /** Beispiel-Apps für das Raster; im Test gibt es sonst keine startbaren Apps. */
    private fun installSampleApps() {
        val pm = shadowOf(RuntimeEnvironment.getApplication().packageManager)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = listOf("Musik", "Telefon", "Navigation", "Fahrzeug", "Kamera", "Einstellungen", "Radio", "Spotify")
        val infos = apps.mapIndexed { index, label ->
            val pkg = "demo.app$index"
            pm.addActivityIfNotPresent(ComponentName(pkg, "$pkg.Main"))
            ResolveInfo().apply {
                nonLocalizedLabel = label
                activityInfo = ActivityInfo().apply {
                    packageName = pkg
                    name = "$pkg.Main"
                    applicationInfo = ApplicationInfo().apply { packageName = pkg }
                }
            }
        }
        pm.addResolveInfoForIntent(launcher, infos)
    }
}
