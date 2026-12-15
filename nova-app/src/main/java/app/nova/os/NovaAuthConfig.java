package app.nova.os;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Auswahl des CarPlay-Authentifizierungs-Backends (ADR 0001 E3).
 *
 * NØVA unterstützt beide Wege pluggable, genau wie DiPlays {@code MfiTarget}:
 *  - {@link Backend#LOCAL}: aus Firmware gewonnene Identität ("wie DiPlay heute").
 *  - {@link Backend#USB_CH341}: echter MFi-Chip über eine CH341-USB-I2C-Platine.
 *
 * Diese Klasse speichert nur die Auswahl lokal. Die Verdrahtung an die DiPlay-Engine
 * (shared/.../orchestration/CarPlayRuntimeConfig) erfolgt in Phase 2b. Es wird hier keine
 * Identität gebündelt; Schlüsseldateien liegen nur lokal unter offline-mfi/ (gitignoriert).
 */
public final class NovaAuthConfig {

    public enum Backend { LOCAL, USB_CH341 }

    private static final String PREFS = "nova_auth";
    private static final String KEY_BACKEND = "carplay_backend";

    private NovaAuthConfig() {}

    public static Backend getBackend(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString(KEY_BACKEND, Backend.LOCAL.name());
        try {
            return Backend.valueOf(stored);
        } catch (IllegalArgumentException e) {
            return Backend.LOCAL;
        }
    }

    public static void setBackend(Context context, Backend backend) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BACKEND, backend.name())
                .apply();
    }
}
