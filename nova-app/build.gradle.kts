// NØVA OS – Launcher-/Host-App (Phase 2a).
// Bewusst schlank: hängt NICHT an :common (das AGPL-Teile und Compose zieht), sondern
// nutzt native Android-Views. NØVA Home startet CarPlay vorerst per Intent an die
// DiPlay-App. Die interne Engine-Einbettung (Phase 2b) kommt später mit :common/:shared.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "app.nova.os"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "app.nova.os"
        minSdk = 24            // Zielgeraet DiLink 3 = API 29; 24 bleibt kompatibel.
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            optimization { enable = false }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

// Phase 2a bewusst abhängigkeitsfrei: Framework-Activity, native Views. Kein Kotlin-Plugin
// nötig (der Launcher ist Java). Kotlin + :common/:shared kommen mit Phase 2b.
dependencies {
}
