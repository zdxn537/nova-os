# NØVA OS – Nachtbericht Phase 1 (2026-12-15)

Autonomer Lauf, lokal, nichts gepusht, keine öffentlichen Repos. Alles liegt im Projektordner
und im lokalen Git-Repo.

## Erledigt

### Toolchain (auf dem Windows-PC installiert)
- Temurin **JDK 25**, Android **platform-tools** (adb)
- Android SDK unter `C:\Android\Sdk`: cmdline-tools, **platforms;android-37.0**,
  **build-tools;37.0.0**, **ndk;28.2.13676358**
- Damit ist Frage 28 (selbst bauen/kompilieren/APK) **beantwortet: ja.**

### Lokaler DiPlay-Fork
- Git-Repo im Projektordner initialisiert, DiPlay **v0.2.22** als `upstream` gemergt (Fork-Basis).
- 3 Commits: Phase-0-Doku → DiPlay-Merge → Phase-1-NØVA-Code.

### DiPlay-Build verifiziert (Frage 28)
- `:mobile:assembleDebug` → **BUILD SUCCESSFUL**, nur Deprecation-Warnungen.
- Ergebnis: `mobile-debug.apk`, **24 MB** (ohne Auth-Identität, verbindet also noch nicht).
- **Wichtiger Fund:** Der Ordnername „NØVA OS" enthält `ø`. AGP **und** die Test-JVM scheitern an
  nicht-ASCII-Pfaden. Lösung ohne Umbenennen: Build/Test auf ASCII-Pfad
  (`C:\nova-build` Worktree, `C:\nova-engine` Kopie). Siehe `docs/adr/0002`.

### NØVA-Automation-Engine (`nova/engine`, reines Kotlin/JVM)
- `app.nova.automation`: Signale mit Qualität, Automationsmodell, **dreiwertige** Bedingungs-
  logik (UNKNOWN feuert nie DANN), Engine mit Priorität/Konflikterkennung, Rate-Limit/Cooldown,
  Vorrang manueller Bedienung, statische Schleifenprüfung.
- `app.nova.bridge`: Bridge-Schnittstellen, **simuliertes Fahrzeug**, Orchestrator (Demo-/Test-
  Modus ohne Auto).
- **21 JUnit-Tests – alle grün** (u. a. Winterstart-Szenario end-to-end gegen das Sim-Fahrzeug).

### Datengetriebenes Fahrzeugprofil
- `nova/vehicle-profiles/seal-u-dmi-dilink3.json`: Lese-Signale und Komfort-Schreibaktionen mit
  den recherchierten FIDs/Kanälen. **Alle `verified:false`** – am Auto zu bestätigen. Innenraum-
  temperatur und Regensensor als nicht verfügbar markiert.

### Doku
- `docs/01-Architektur.md`, `docs/02-Designsystem.md` (Tokens), `docs/adr/0001`, `docs/adr/0002`.

## Noch offen / nicht erledigt (bewusst)
- **Android-NØVA-Module** (`nova-app`, UI, `nova-design`, Android-Bridge) noch nicht angelegt –
  erst nach Umzug des Builds auf einen dauerhaften ASCII-Pfad sinnvoll.
- **CarPlay-Authentifizierung**: Backend-Umschaltung ist geplant (ADR 0001 E3), aber ohne
  gültige Quelle verbindet kein Build. Entscheidung Hardware-Chip (CH341) vs. Fremd-Identität
  steht für die praktische Nutzung aus.
- **Nichts am Fahrzeug getestet** – `nova-diag.sh` noch nicht gelaufen; alle FIDs unbestätigt.

## Nächste sinnvolle Schritte
1. `nova-diag.sh` am SEAL U laufen lassen → Hardware/Displays/Cluster/FIDs/Autostart klären.
2. Entscheiden, ob das Haupt-Build-Verzeichnis dauerhaft auf einen ASCII-Pfad zieht
   (empfohlen) – der sichtbare Name „NØVA OS" bleibt davon unberührt.
3. Android-Modul `nova-app` als Fork-App-Modul anlegen (Vorlage: `samples/home`), NØVA Home
   als native Views, Wechsel zu CarPlay.
4. Engine als echtes Modul in den Fork einhängen (statt getrennter ASCII-Kopie), sobald der
   Build auf ASCII-Pfad läuft.

## Status der 8 Entwicklungsziele für heute Nacht
| Ziel | Status |
|---|---|
| Toolchain | ✅ |
| Lokaler Fork | ✅ |
| Android SDK/NDK | ✅ |
| Automation-Engine + Tests | ✅ 21 grün |
| Bridge-Simulator + Profilschema | ✅ |
| Architektur-/Design-Doku | ✅ |
| DiPlay-Build (Frage 28) | ✅ APK 24 MB |
| Dieser Bericht + Commit | ✅ |
