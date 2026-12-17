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

## Gestaltung (Stand 2026-12-17)
- Leitidee ist das Ø: Symbole sitzen in dünnen Ringen, Messwerte erscheinen als
  Ringanzeigen (Batterie, Tank, Dog Mode). Reines Schwarz, Ink `#F2F2F4`, Graphit `#8C8C93`,
  Rauch `#26262A`; Polar `#A8D8FF` nur für Batterie, Amber/Koralle nur für Warnungen.
- Roboto aus dem System (keine Schriftdatei): Thin für große Zahlen mit festen
  Ziffernbreiten, Light für Titel, Regular für Text. Keine Großbuchstaben-Labels.
- 28 eigene Liniensymbole als Vector Drawables (`res/drawable/ic_*.xml`, 24er Raster,
  Strich 1.7), Farbe per Tint. Kontaktbogen: `docs/screenshots/nova/08-icons.png`.
- Bewegung: ein Intro beim Kaltstart (Ø-Ring zeichnet sich, Strich schneidet durch,
  Schriftzug, Startbildschirm hebt sich gestaffelt), sonst nur Antwort auf Eingaben:
  Bildschirmwechsel (Alpha + Scale), Ringe füllen sich beim Öffnen, Druck-Feedback,
  eingeblendete Ergebnisse. Alles einmalig, nur Alpha/Scale/Translation mit
  Hardware-Layer, keine Dauerschleifen. Ist die Animationsskalierung 0, entfällt alles.
- Das Intro startet mit dem ersten gezeichneten Bild, nicht in `onCreate`, damit es beim
  Kaltstart auf dem SD665 nicht teilweise unsichtbar abläuft. Tippen überspringt es.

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

## Offen (braucht das Auto)
Echte Bridge statt Simulator, FID-Verifikation (`verified:true`), CarPlay-Engine einbetten,
Autostart/Reconnect, stilles Update per ADB, Cluster-Navigation.
