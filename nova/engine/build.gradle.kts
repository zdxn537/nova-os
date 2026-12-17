import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.10"
    kotlin("plugin.serialization") version "2.2.10"
}

// Koordinaten fuer den Composite-Build: das Android-Projekt bindet die Engine per
// includeBuild("nova/engine") als "app.nova:nova-engine" ein.
group = "app.nova"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Kein jvmToolchain-Block: Gradle läuft auf dem installierten JDK 25, wir
// kompilieren auf JVM-17-Bytecode. So wird kein zusätzliches JDK heruntergeladen.
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// compileJava muss dasselbe Bytecode-Ziel wie Kotlin nutzen, sonst bricht die
// JVM-Target-Konsistenzprüfung ab (compileJava liefe sonst auf JDK-25-Ziel).
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
