package app.nova.os

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import java.text.Collator

/** Alle installierten Apps, alphabetisch; NØVA selbst ist ausgeblendet. */
class AppsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = NovaUi.screen(this, "Apps")
        val apps = loadLauncherApps()
        if (apps.isEmpty()) {
            content.addView(NovaUi.text(this, "Keine startbaren Apps gefunden.", 18f, NovaUi.GRAPHITE))
            return
        }
        val width = minOf(NovaUi.dp(this, NovaUi.CONTENT_MAX_DP), resources.displayMetrics.widthPixels - 2 * NovaUi.dp(this, NovaUi.SCREEN_PAD_DP))
        val columns = (width / NovaUi.dp(this, 128)).coerceAtLeast(3)
        val grid = GridLayout(this).apply { columnCount = columns }
        apps.forEach { grid.addView(cell(it, width / columns)) }
        content.addView(grid)
    }

    private fun cell(info: ResolveInfo, widthPx: Int): View {
        val pkg = info.activityInfo.packageName
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, NovaUi.dp(context, 16), 0, NovaUi.dp(context, 16))
            addView(ImageView(context).apply { setImageDrawable(info.loadIcon(packageManager)) },
                LinearLayout.LayoutParams(NovaUi.dp(context, 64), NovaUi.dp(context, 64)))
            addView(NovaUi.text(context, info.loadLabel(packageManager), 15f, NovaUi.INK).apply {
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(NovaUi.dp(context, 4), NovaUi.dp(context, 12), NovaUi.dp(context, 4), 0)
            })
            contentDescription = info.loadLabel(packageManager)
            NovaUi.pressable(this) { launch(pkg) }
            layoutParams = GridLayout.LayoutParams().apply { width = widthPx }
        }
    }

    private fun loadLauncherApps(): List<ResolveInfo> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        return packageManager.queryIntentActivities(main, 0)
            .filter { it.activityInfo != null && it.activityInfo.packageName != packageName }
            .sortedWith { a, b -> collator.compare(a.loadLabel(packageManager).toString(), b.loadLabel(packageManager).toString()) }
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else Toast.makeText(this, "Diese App lässt sich nicht starten.", Toast.LENGTH_SHORT).show()
    }
}
