pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "xcertplay"
include(":common")
include(":mobile")
include(":automotive")
include(":shared")
include(":maphost")
project(":maphost").projectDir = file("samples/maphost")
include(":home")
project(":home").projectDir = file("samples/home")

// NØVA OS – eigenes App-Modul (Fork-Erweiterung, GPL-3.0).
// NØVA-Engine bleibt ein eigenständiges Kotlin/JVM-Projekt (nur JDK zum Testen) und wird
// per Composite-Build eingebunden. nova-app hängt an "app.nova:nova-engine".
includeBuild("nova/engine")
include(":nova-app")
project(":nova-app").projectDir = file("nova-app")
