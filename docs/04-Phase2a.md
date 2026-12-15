# NØVA OS – Phase 2a: Launcher + CarPlay per Intent

Stand 2026-12-15. Baut auf Phase 1 auf. Primärer Dev-/Build-Ort ist jetzt der ASCII-Pfad
`C:\nova` (Klon des Projektordners; `…\Desktop\BYD Software\NØVA OS` bleibt als Backup).

## Warum Phase 2a vor 2b
Die interne CarPlay-Engine (2b) verlangt ein `:common`-Refactoring (AGPL-`DiPlayActivity`
heraustrennen, Compose-Kopplung) **und** das Fahrzeug samt MFi-Quelle. Beides steht aus. Phase
2a liefert sofort einen nutzbaren NØVA-Launcher, der CarPlay über die vorhandene DiPlay-App
startet – ohne tiefe Eingriffe, ohne AGPL-Code zu übernehmen, voll baubar.

## Modul `nova-app`
- `nova-app/build.gradle.kts`: `com.android.application`, namespace/applicationId `app.nova.os`,
  minSdk 24 (Ziel DiLink 3 = API 29), targetSdk/compileSdk 37. **Abhängigkeitsfrei**, Java,
  Framework-Views – kein Kotlin-Plugin, kein `:common`, kein Compose, kein WebView.
- `NovaHomeActivity.java`: NØVA Home als HOME-Launcher-Kandidat (MAIN/LAUNCHER + HOME/DEFAULT),
  schwarze, minimalistische Oberfläche (Design-Tokens), Button „CarPlay starten" startet
  DiPlay per `getLaunchIntentForPackage` (`com.shihab.diplay`, Debug `…​.hudtest`).
- `NovaAuthConfig.java`: speichert die Auth-Backend-Wahl (`LOCAL` / `USB_CH341`) lokal –
  die pluggable Auswahl aus ADR 0001 E3. Verdrahtung an die Engine folgt in 2b.
- `<queries>` im Manifest macht die DiPlay-Pakete ab API 30 sichtbar.

In `settings.gradle.kts` als `:nova-app` eingehängt (neben `:mobile`, `:common`, `:shared`).

## Was 2a bewusst noch nicht tut
- Keine eingebettete CarPlay-Engine (startet die separate DiPlay-App – noch „zwei Apps").
- Kein Autostart/Standby-Handling, keine Launcher-Ersetzung per ADB (braucht Fahrzeug).
- Kein Fahrzeugdatenbezug (NØVA Bridge-Android fehlt noch).

## Phase 2b (nächster großer Schritt, am Fahrzeug)
1. `:common` so weit zerlegen, dass der CarPlay-Host ohne AGPL-`DiPlayActivity` nutzbar ist.
2. `nova-app` um Kotlin + `:common`/`:shared` erweitern, CarPlay-Host in NØVA einbetten
   (eine App statt zwei).
3. `NovaAuthConfig` an `CarPlayRuntimeConfig.MfiTarget` koppeln; MFi-Quelle (CH341 oder
   `LOCAL`) wählbar.
4. Autostart (BYD-Autostart-Verwaltung + `appops`/`deviceidle` per lokalem ADB), Standby/Wake,
   Reconnect, Cluster-Navigation unverändert übernehmen.
5. Messungen gegen das eigenständige DiPlay (Benchmark-Szenarien aus Analyse 9.4).
