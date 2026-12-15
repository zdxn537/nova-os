package app.nova.os;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * NØVA Home – Launcher (Phase 2a).
 *
 * Native Views (kein Compose, kein WebView) entsprechend der Performance-Vorgabe für den
 * Snapdragon 665. Der Startbildschirm zeigt Uhr und Datum, eine CarPlay-Kachel und ein
 * Raster der installierten Apps. CarPlay wird vorerst per Intent an die vorhandene
 * DiPlay-App gestartet; die interne CarPlay-Engine folgt in Phase 2b.
 */
public class NovaHomeActivity extends Activity {

    /** Release-Package und Debug-Variante (hudtest-Suffix) der DiPlay-App. */
    private static final String[] DIPLAY_PACKAGES = {
            "com.shihab.diplay",
            "com.shihab.diplay.hudtest",
    };

    private static final int COLOR_BG = Color.parseColor("#000000");
    private static final int COLOR_PRIMARY = Color.parseColor("#FFFFFF");
    private static final int COLOR_SECONDARY = Color.parseColor("#A1A1A6");
    private static final int COLOR_TERTIARY = Color.parseColor("#6E6E73");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, dp(12));

        root.addView(buildHeader());
        root.addView(buildCarPlayCard(), gap(dp(24)));

        TextView appsLabel = new TextView(this);
        appsLabel.setText("Apps");
        appsLabel.setTextColor(COLOR_SECONDARY);
        appsLabel.setTextSize(14);
        appsLabel.setAllCaps(true);
        appsLabel.setLetterSpacing(0.1f);
        appsLabel.setPadding(dp(4), dp(24), 0, dp(8));
        root.addView(appsLabel);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(buildAppGrid());
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, scrollParams);

        root.addView(buildFooter());
        return root;
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);

        TextClock time = new TextClock(this);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("HH:mm");
        time.setTextColor(COLOR_PRIMARY);
        time.setTextSize(64);
        clockBox.addView(time);

        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE, d. MMMM");
        date.setFormat12Hour("EEEE, d. MMMM");
        date.setTextColor(COLOR_SECONDARY);
        date.setTextSize(16);
        clockBox.addView(date);

        header.addView(clockBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView wordmark = new TextView(this);
        wordmark.setText("NØVA");
        wordmark.setTextColor(COLOR_PRIMARY);
        wordmark.setTextSize(28);
        wordmark.setLetterSpacing(0.15f);
        header.addView(wordmark);

        return header;
    }

    private View buildCarPlayCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundedFill(Color.parseColor("#FFFFFF"), dp(20)));
        int p = dp(24);
        card.setPadding(p, p, p, p);
        card.setClickable(true);
        card.setOnClickListener(v -> launchCarPlay());

        TextView title = new TextView(this);
        title.setText("CarPlay starten");
        title.setTextColor(Color.parseColor("#000000"));
        title.setTextSize(28);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("CarPlay first. NØVA underneath.");
        sub.setTextColor(Color.parseColor("#3A3A3C"));
        sub.setTextSize(15);
        sub.setPadding(0, dp(4), 0, 0);
        card.addView(sub);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(132));
        card.setLayoutParams(lp);
        return card;
    }

    private View buildAppGrid() {
        GridLayout grid = new GridLayout(this);
        int columns = computeColumns();
        grid.setColumnCount(columns);

        List<ResolveInfo> apps = loadLauncherApps();
        int cell = (gridWidthPx() / columns);
        for (ResolveInfo info : apps) {
            grid.addView(buildAppCell(info, cell));
        }
        if (apps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Keine startbaren Apps gefunden.");
            empty.setTextColor(COLOR_TERTIARY);
            empty.setTextSize(14);
            empty.setPadding(dp(4), dp(8), 0, 0);
            grid.addView(empty);
        }
        return grid;
    }

    private View buildAppCell(ResolveInfo info, int cellWidthPx) {
        PackageManager pm = getPackageManager();
        final String pkg = info.activityInfo.packageName;

        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(4), dp(12), dp(4), dp(12));
        cell.setClickable(true);
        cell.setOnClickListener(v -> launchPackage(pkg));

        ImageView icon = new ImageView(this);
        Drawable d = info.loadIcon(pm);
        icon.setImageDrawable(d);
        LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(dp(56), dp(56));
        cell.addView(icon, iconParams);

        TextView label = new TextView(this);
        label.setText(info.loadLabel(pm));
        label.setTextColor(COLOR_PRIMARY);
        label.setTextSize(12);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setPadding(0, dp(6), 0, 0);
        cell.addView(label);

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = cellWidthPx;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        cell.setLayoutParams(lp);
        return cell;
    }

    private View buildFooter() {
        TextView backend = new TextView(this);
        backend.setTextColor(COLOR_TERTIARY);
        backend.setTextSize(12);
        backend.setGravity(Gravity.CENTER);
        backend.setPadding(0, dp(16), 0, dp(8));
        backend.setClickable(true);
        updateBackendLabel(backend);
        backend.setOnClickListener(v -> {
            NovaAuthConfig.Backend next = NovaAuthConfig.getBackend(this) == NovaAuthConfig.Backend.LOCAL
                    ? NovaAuthConfig.Backend.USB_CH341
                    : NovaAuthConfig.Backend.LOCAL;
            NovaAuthConfig.setBackend(this, next);
            updateBackendLabel(backend);
        });
        return backend;
    }

    private void updateBackendLabel(TextView view) {
        view.setText("Auth-Backend: " + NovaAuthConfig.getBackend(this) + " (tippen zum Wechseln)");
    }

    /** Alle Apps mit MAIN/LAUNCHER-Einstieg, ohne NØVA selbst, alphabetisch sortiert. */
    private List<ResolveInfo> loadLauncherApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> raw = pm.queryIntentActivities(main, 0);

        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo info : raw) {
            if (info.activityInfo == null) {
                continue;
            }
            if (getPackageName().equals(info.activityInfo.packageName)) {
                continue;
            }
            apps.add(info);
        }

        final Collator collator = Collator.getInstance();
        Collections.sort(apps, (a, b) -> collator.compare(
                String.valueOf(a.loadLabel(pm)),
                String.valueOf(b.loadLabel(pm))));
        return apps;
    }

    private void launchCarPlay() {
        for (String pkg : DIPLAY_PACKAGES) {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            }
        }
        Toast.makeText(this, "DiPlay ist nicht installiert.", Toast.LENGTH_LONG).show();
    }

    private void launchPackage(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } else {
            Toast.makeText(this, "App lässt sich nicht starten.", Toast.LENGTH_SHORT).show();
        }
    }

    private int computeColumns() {
        int usable = gridWidthPx();
        int target = dp(104);
        int columns = usable / target;
        return Math.max(3, columns);
    }

    /** Verfügbare Breite für das Raster: Bildschirmbreite minus seitliches Padding (2×24dp). */
    private int gridWidthPx() {
        return getResources().getDisplayMetrics().widthPixels - dp(48);
    }

    private GradientDrawable roundedFill(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    private LinearLayout.LayoutParams gap(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        return lp;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics());
    }
}
