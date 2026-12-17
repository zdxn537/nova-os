# NØVA OS – App mit Engine, Simulator und Online-Update

Stand 2026-12-17. Baut auf Phase 2a auf. Alles hier läuft ohne Fahrzeug.

## Engine in der App
- `nova/engine` bleibt ein eigenständiges Kotlin/JVM-Projekt (nur JDK zum Testen).
- Das Android-Projekt bindet es per `includeBuild("nova/engine")` ein; `nova-app` hängt an
  `app.nova:nova-engine`. Vom Root aus heißen die Engine-Tests `:engine:test`.
- `nova-app` ist jetzt Kotlin (AGP 9 bringt Kotlin mit), weiterhin native Views ohne
  AndroidX und ohne Compose. Java 17 wegen der JVM-17-Engine.
- Fahrzeugprofile aus `nova/vehicle-profiles` liegen als Assets in der APK.

## Simulator statt Fahrzeugdaten
`NovaRuntime` verbindet Engine, Komfortprofile, Dog Mode und Energie mit einem
`SimulatedVehicle` (Demo-Werte eines SEAL U im Winter). Jeder Bildschirm trägt sichtbar
„Simulator“. Für das Auto wird nur Quelle und Senke gegen die echte NØVA Bridge getauscht.

## Werteprüfung vor dem Fahrzeug
- `WriteSpec` kennt Typ, Bereich und Enum-Namen aus dem Fahrzeugprofil; `accepts()` prüft.
- `ValidatingSink` steht vor jeder Senke: unbekannter Aktor → `Unavailable`, Wert außerhalb
  von Typ/Bereich → `Rejected`. Schützt Simulator und spätere echte Bridge gleich.
- `CapabilityFilter` meldet `invalidValues` und (bei Automationen mit Registry)
  `unknownProfiles`; beides blockiert die Freigabe.
- `ConsistencyTest` hält alle Vorlagen und Profile stimmig. Er fand zwei fehlende Profile
  (`persoenlich`, `park`), auf die Automationen verwiesen; beide sind ergänzt.

## Gestaltung „Tesla × Apple“ (Stand 2026-12-17)
- Reines Schwarz, darauf abgerundete Karten (`#1C1C1E`, Radius 22 dp) und erhöhte Flächen
  (`#2C2C2E`) für Knöpfe und Kacheln. Text `#F5F5F7`, Nebentext `#8E8E93`, Trennlinien
  `#38383A`. Farbe nur mit Bedeutung: Tesla-Blau `#3E6AE1` für die Hauptaktion, Grün
  `#30D158` für Batterie und „an“, Gelb und Rot für Hinweise.
- Roboto aus dem System: Titel in Medium (34 sp), große Zahlen in Light mit festen
  Ziffernbreiten, Text in Regular. Keine Großbuchstaben-Labels.
- Symbole in abgerundeten Kacheln, in Listen farbig wie die iOS-Einstellungen
  (`NovaUi.tileColor`). 28 eigene Liniensymbole als Vector Drawables.
- Startbildschirm wie im Fahrzeug: Statusleiste (Uhr, Datum, Außentemperatur, Simulator,
  Batterie), links Reichweite mit Batteriebalken und der eigene SEAL U DM-i als Foto
  (`res/drawable-nodpi/car_photo.webp`, 113 KB, mit getönten Scheiben auf einer Bühne mit
  Lichtkegel, Bodenschatten und Spiegelung; aus dem Seitenfoto freigestellt mit
  `scripts/car_photo.py`; das Originalfoto bleibt lokal in `assets-input/`), rechts CarPlay als Hauptkarte sowie Klima und
  Automationen, unten ein Dock mit sechs Funktionen und dem Klimaregler (0,5 °C-Schritte,
  begrenzt auf den Bereich aus dem Fahrzeugprofil, über `ValidatingSink`).
- Unterseiten: zentrierte Spalte (max. 1040 dp), Inhalte als Karten, Schalter wie in iOS.
- Bewegung: Intro beim Kaltstart (Ø zeichnet sich), sonst nur Antwort auf Eingaben:
  Bildschirmwechsel, Ringe und Batteriebalken füllen sich einmal, Druck-Feedback. Keine
  Dauerschleifen; bei Animationsskalierung 0 entfällt alles.

## Bildschirme
Startbildschirm (Uhr, Außentemperatur und Reichweite, CarPlay, sechs NØVA-Funktionen),
Apps (alle installierten Apps), Energie,
Komfortprofile (anwenden), Automationen (einzeln testen, „Zündung an“ über die volle
Orchestrierung), Dog Mode (Außentemperatur simulierbar, Sicherheitshinweis), System
(Version, Fahrzeug, CarPlay-Authentifizierung, Software-Update).

## Schalter, Verlauf und Energie-Aufzeichnung
- Automationen sind neu immer aus. Der Fahrer schaltet jede bewusst ein. Im Fahrzeug geht
  das nur, wenn der `CapabilityFilter` sie freigibt (`readyToEnable`); im Simulator reicht
  `runnableAfterUnlock`. „Zündung an“ lässt nur eingeschaltete Automationen laufen.
- `ExecutionLog` (Engine, `app.nova.bridge`) hält die letzten 100 Entscheidungen fest:
  gelaufen mit der Antwort des Fahrzeugs je Schritt, oder nicht gelaufen mit Grund
  (Bedingung, Sperrzeit, zu oft). Abgeschaltete Automationen erscheinen nicht.
- `EnergyRecorder` (Engine, `app.nova.energy`) speichert Batterie, Tank, Reichweiten,
  Modus und Laden ereignisgesteuert: sofort bei Modus- oder Ladewechsel oder mindestens
  1 Prozentpunkt Änderung, sonst höchstens alle 5 Minuten, 7 Tage lang. `totals()` liefert
  die Bilanz (nachgeladen, verbraucht, Ladezeiten). Der Energie-Bildschirm zeigt die
  letzten 24 Stunden als Kurve (`TrendView`, einmal aufgedeckt, danach ruhend).
- Gespeichert wird in `Android/data/app.nova.os/files/` (per ADB lesbar, keine
  Berechtigung): `simulator-automations.txt`, `simulator-history.json`,
  `simulator-energy.csv`. Der Präfix trennt Simulator und echtes Fahrzeug, damit Schalter
  aus dem Simulator nie im Auto wirken. Geschrieben wird über eine temporäre Datei und
  Umbenennen.
- Im Simulator füllt NØVA einen Demo-Tag (nachts geladen, zwei Fahrten), solange weniger
  als zwei Punkte aus den letzten 24 Stunden vorliegen.

`ScreenshotTest` rendert alle Bildschirme mit Robolectric (native Grafik) in 1920×1080 und im
Hochformat nach `nova-app/build/reports/nova-screens/`. Stand siehe `docs/screenshots/nova/`.

## Online-Update
- Die App fragt die GitHub-Releases von `UpdateClient.REPOSITORY` ab, nimmt das erste
  veröffentlichte Release mit APK und `SHA256SUMS.txt`, lädt nur von `https://github.com`,
  prüft SHA-256 und übergibt an den Android-PackageInstaller.
- Android zeigt dabei eine Bestätigung. Still installieren geht nur mit System- oder
  ADB-Rechten; das kommt mit der Fahrzeugphase (lokales ADB wie in DiPlay).
- Updates müssen mit demselben Schlüssel signiert sein. Der Schlüssel liegt nur lokal
  (`nova-app/keystore.properties`, gitignoriert). Ohne ihn ist kein Update möglich.
- Veröffentlichen: `scripts/nova-release.sh` (Version in `nova-app/build.gradle.kts` erhöhen).
- Der Updater liest ohne Token; das Repository muss daher öffentlich sein.
  Es liegt unter `https://github.com/zdxn537/nova-os` (Remote `github`).
- Release-Schlüssel: `%USERPROFILE%\.nova-signing\nova-release.jks` (PKCS12, Alias `nova`,
  RSA 4096, 100 Jahre gültig). Zertifikat SHA-256:
  `be8f4577d2e6ccda07d19973d87bfb6d29d0b35feefd5bc275d4012509f62492`.
  Eine Kopie der Passwortdatei liegt daneben. Beides außerhalb des Repos sichern.
- Der erste Wechsel von einem Debug-Build zum signierten Release-Build braucht eine
  Neuinstallation, weil sich die Signatur ändert. Danach laufen Updates über die App.

## Eigene Automationen und Komfortprofile (Stand 2026-12-17)
- Editor für Automationen: Name, Auslöser (Zündung an, Abstellen, Sonnenuntergang, Regen,
  Schnellzugriff), Bedingung (Außentemperatur höchstens/mindestens, Batterie höchstens,
  jeweils mit Grenze) und Schritte. Editor für Komfortprofile: Name, Beschreibung,
  Einstellungen, auch aufbauend auf anderen Profilen. Beide nutzen `StepsEditor`: Funktion
  mit Wert aus dem Fahrzeugprofil, Komfortprofil, Warten.
- Die Engine prüft vor dem Sichern (`UserAutomations`, `UserProfiles`): Name, Auslöser,
  mindestens ein Schritt, Wertebereiche, unbekannte Funktionen und Profile, Endlosschleifen
  und gegenseitige Einbettung. Eigene Einträge tragen die Vorsilbe `eigen-`; ein Profil, das
  noch verwendet wird, lässt sich nicht löschen. Gespeichert in `user-automations.json` und
  `user-profiles.json` (für Simulator und Fahrzeug gleich).

## Freischaltassistent (Stand 2026-12-17)
- System → Fahrzeugfunktionen. Jede Funktion wird einmal geprüft: NØVA setzt einen gut
  sichtbaren, gültigen Wert, der Fahrer sagt Ja, Nein oder Weiß nicht, danach wird der alte
  Wert wiederhergestellt. Schiebedach und Rollo nur in P und im Stand.
- `CapabilityConfirmations` in der Engine: bestätigt = `verified`, damit sind Automationen im
  Fahrzeug einschaltbar; gescheitert = `available = false`, die Bridge lehnt ab. Urteile je
  Datenquelle in `<quelle>-capabilities.txt`.

## Update-Suche, Einstellungen, Lizenzen (Stand 2026-12-17)
- Der Startbildschirm sucht höchstens alle sechs Stunden im Hintergrund nach einer neueren
  Version und zeigt dann einen blauen Hinweis „Update x.y.z“. Laden und Installieren nur auf
  Wunsch unter System. Unter Robolectric nie im Netz.
- System → Einstellungen: Intro beim Start, automatische Update-Suche. Daten: Verlauf und
  Energieaufzeichnung löschen (eigene Einträge und Prüfungen bleiben).
- System → Lizenzen und Marken: GPL-3.0 mit Quelltext-Link, Bibliotheken, Markenhinweis,
  voller GPL-Text aus `assets/licenses/GPL-3.0.txt`.

## Offen (braucht das Auto)
Echte Bridge statt Simulator, FID-Verifikation (`verified:true`), CarPlay-Engine einbetten,
Autostart/Reconnect, stilles Update per ADB, Cluster-Navigation.
