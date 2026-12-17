// NØVA OS – Launcher-/Host-App.
// Bewusst schlank: hängt NICHT an :common (das AGPL-Teile und Compose zieht), sondern
// nutzt native Android-Views. NØVA Home startet CarPlay vorerst per Intent an die
// DiPlay-App. Die interne Engine-Einbettung (Phase 2b) kommt später mit :common/:shared.
// Die NØVA-Engine (reines Kotlin/JVM) kommt per Composite-Build aus nova/engine.
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release-Signatur aus nova-app/keystore.properties (gitignoriert). Ohne die Datei wird der
// Release-Build nicht signiert. Online-Updates brauchen immer denselben Schlüssel, sonst
// verweigert Android die Installation über die vorhandene App.
val keystoreProps = Properties().apply {
    val file = project.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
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
        versionCode = 3
        versionName = "0.3.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = project.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization { enable = false }
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        // 17, weil die Engine als JVM-17-Bibliothek gebaut wird.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Fahrzeugprofile (nova/vehicle-profiles) als Assets, damit App und Engine-Tests
    // dieselbe Quelle lesen.
    sourceSets {
        getByName("main").assets.directories.add("../nova/vehicle-profiles")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxHeapSize = "2g" }
    }
}

dependencies {
    implementation("app.nova:nova-engine")
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.17")
}
