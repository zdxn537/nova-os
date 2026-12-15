package app.nova.os;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * NØVA Home – minimaler Launcher (Phase 2a).
 *
 * Native Views (kein Compose, kein WebView) entsprechend der Performance-Vorgabe für den
 * Snapdragon 665. Vorerst startet die Oberfläche CarPlay per Intent an die vorhandene
 * DiPlay-App; die interne CarPlay-Engine folgt in Phase 2b.
 */
public class NovaHomeActivity extends Activity {

    /** Release-Package und Debug-Variante (hudtest-Suffix) der DiPlay-App. */
    private static final String[] DIPLAY_PACKAGES = {
            "com.shihab.diplay",
            "com.shihab.diplay.hudtest",
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    private LinearLayout buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("NØVA");
        title.setTextColor(Color.WHITE);
        title.setTextSize(48);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("CarPlay first. NØVA underneath.");
        subtitle.setTextColor(Color.parseColor("#A1A1A6"));
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(8), 0, dp(32));
        root.addView(subtitle);

        Button carplay = new Button(this);
        carplay.setText("CarPlay starten");
        carplay.setOnClickListener(v -> launchCarPlay());
        root.addView(carplay, matchWidth());

        TextView backend = new TextView(this);
        backend.setText("Auth-Backend: " + NovaAuthConfig.getBackend(this));
        backend.setTextColor(Color.parseColor("#6E6E73"));
        backend.setTextSize(12);
        backend.setGravity(Gravity.CENTER);
        backend.setPadding(0, dp(24), 0, 0);
        root.addView(backend);

        return root;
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

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
