# ADR 0002 – Build-Umgebung und ASCII-Pfad-Zwang

Status: akzeptiert · Datum: 2026-12-15

## Problem
Der Projektordner heißt `%USERPROFILE%\Desktop\BYD Software\NØVA OS` und enthält `ø` (nicht ASCII).
Beim ersten Build-Versuch trat zweierlei auf:
1. **Android Gradle Plugin bricht ab:** „Your project path contains non-ASCII characters. This
   will most likely cause the build to fail on Windows." (b.android.com/95744)
2. **Pure-Kotlin-Tests kompilieren, aber die Test-JVM wirft `ClassNotFoundException`** für alle
   Testklassen – der Classpath mit `ø` im Pfad wird vom Test-Worker nicht korrekt aufgelöst.

## Entscheidung
Der Markenordner „NØVA OS" bleibt der kanonische Ort für Quellcode und Doku. **Gebaut und
getestet wird auf einem ASCII-Pfad:**
- **Android (DiPlay-Fork / APK):** Git-Worktree `C:\nova-build`
  (`git worktree add --detach C:\nova-build HEAD`), dort `local.properties` mit `sdk.dir`.
- **Engine (reines Kotlin):** Kopie bzw. Worktree unter `C:\nova-engine`.

`android.overridePathCheck=true` wurde **nicht** gesetzt, weil AGP davor warnt, dass der Build
trotzdem (z. B. im NDK-/aapt-Schritt) scheitern kann.

## Empfehlung (langfristig)
CI und das Haupt-Build-Verzeichnis dauerhaft auf einen reinen ASCII-Pfad legen. Der sichtbare
Produktname bleibt „NØVA OS" (App-Label, Doku); technische Pfade/Packages nutzen ASCII (`nova`).

## Toolchain (auf dem Windows-PC am 2026-12-15 installiert)
- Temurin JDK 25 (`EclipseAdoptium.Temurin.25.JDK`)
- Android platform-tools (`Google.PlatformTools`, adb)
- Android SDK unter `C:\Android\Sdk`: cmdline-tools, `platforms;android-37.0`,
  `build-tools;37.0.0`, `ndk;28.2.13676358`
- Gradle 9.5 (über den DiPlay-Wrapper), AGP 9.3.0, Kotlin 2.2.10

## Build-Befehle
```powershell
# Android-APK (im ASCII-Worktree)
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
$env:ANDROID_HOME='C:\Android\Sdk'
Set-Location C:\nova-build; .\gradlew.bat :mobile:assembleDebug --no-daemon
```

```powershell
# Engine-Tests (ASCII-Kopie)
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
Set-Location C:\nova-engine; .\gradlew.bat test --no-daemon
```
