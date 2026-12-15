# NØVA OS – Technische Machbarkeitsanalyse (Phase 0)

**Stand:** 15.12.2026 · **Zielfahrzeug:** BYD SEAL U DM-i, MJ 2026, EU/DE, DiLink 3.0, Android 10 (API 29)
**Status:** Recherche abgeschlossen, Fahrzeugmessung ausstehend (Diagnoseskript liegt bei: `tools/diagnostics/nova-diag.sh`)

### Kennzeichnung der Aussagen

| Marker | Bedeutung |
|---|---|
| **[belegt]** | in Quellcode, Doku, Hersteller- oder Primärquelle nachgelesen (Pfad/URL genannt) |
| **[Fahrzeug]** | auf deinem SEAL U bereits bestätigt (nach deiner Aussage) |
| **[Community]** | Issues, Foren, Changelogs, Reverse Engineering ohne unabhängige Gegenprüfung |
| **[Theorie]** | technisch möglich, aber nirgends nachgewiesen |
| **[Annahme]** | eigene Ableitung, muss gemessen werden |

---

## 1. Executive Summary

**Kann NØVA OS in dieser Form entwickelt werden? Ja – mit drei harten Vorbedingungen und einigen bewussten Abstrichen.**

Die Recherche hat gezeigt, dass fast alle gewünschten Bausteine auf DiLink 3.0 bereits von irgendeinem Projekt öffentlich nachgewiesen wurden: CarPlay inklusive Fahrerdisplay-Karte (DiPlay), Launcher-Ersatz (Kinex, SongDesk, DiPlay-Sample), Fahrzeugdaten lesen und Komfortfunktionen schreiben (BYDMate, Open-DiKey, Dolphin-Repo), eigene Cluster-Designs (SharkLab, Vektra). NØVA OS muss also kaum Grundlagenforschung betreiben, sondern diese Erkenntnisse sauber in **eine** ressourcenschonende Architektur zusammenführen. Genau das ist der eigentliche Mehrwert gegenüber mehreren parallel laufenden Apps, die sich heute gegenseitig um Cluster, Audio-Fokus, Autostart und RAM streiten.

### Die fünf wichtigsten Befunde

1. **DiPlay ist echter Open Source (GPL-3.0) und modular genug für einen Fork.** Die komplette Protokoll-Engine liegt im Library-Modul `:shared`, Cluster- und Host-Activities in `:common`. Ein eigenes App-Modul `:nova` neben dem DiPlay-App-Modul ist der empfohlene Weg. **[belegt]**

2. **Die CarPlay-Authentifizierung ist der kritische Punkt.** Das offizielle DiPlay-Release-APK, das du heute nutzt, enthält eine *aus fremder Firmware extrahierte* Zubehör-Identität (Zertifikat + privater Schlüssel). Ein aus dem Quellcode gebauter Fork enthält diese Identität bewusst nicht und verbindet sich ohne eigene Authentifizierungsquelle **nicht**. Deine Vorgabe „keine fremden Schlüssel“ ist nur mit **eigener Hardware** erfüllbar: einem echten Apple-MFi-Authentifizierungschip über eine CH341-USB-I²C-Platine (Treiber in DiPlay bereits enthalten). **[belegt]** Details in Kapitel 5.

3. **Die Fahrerdisplay-Navigation läuft über einen BYD-Systemdienst, den DiPlay per lokaler ADB-Shell anspricht** (`service call AutoContainer …`, danach `Presentation` auf dem BYD-Display `fission_bg_xdjaVirtualSurface`). Das lässt sich 1:1 übernehmen. Voraussetzung bleibt aktiviertes Netzwerk-ADB im Fahrzeug – bei dir bereits der Fall, sonst würde die Projektion nicht funktionieren. **[belegt][Fahrzeug]**

4. **Die Hardware ist schwächer als angenommen – vermutlich.** SD665/QCM6125 ist für DiLink 3.0 gut belegt, **8 GB RAM für den EU-SEAL-U aber nicht**: Die einzige öffentliche DiLink-3-Messung (Dolphin) zeigt ca. 3,5 GB nutzbaren RAM, die üblichen QCM6125-Module gibt es nur mit 3–4 GB. Der SD665 unterstützt außerdem maximal FHD+ – ein 2560×1600-Display ist praktisch ausgeschlossen. **Planungsgrundlage ab sofort: 3,5 GB RAM, ca. 1920×1080 Zentraldisplay**, bis das Diagnoseskript Klarheit schafft. **[belegt]/[Annahme]**

5. **Drei gewünschte Funktionen sind so nicht oder nur eingeschränkt machbar:**
   - **Echte Innenraumtemperatur** ist über die BYD-Android-Schnittstelle nicht verfügbar (auf Dolphin/DiLink 3 erschöpfend geprüft). Damit ist der **Dog Mode mit verifizierter Kabinentemperatur ohne externen Sensor nicht umsetzbar**. **[belegt]**
   - **Regen- und Beschlagsensor** sind nicht sauber lesbar. Automationen „Regenmodus“ und „Scheibenbeschlag“ bleiben experimentell. **[Community]**
   - **Display-Helligkeit des Fahrzeugs** hat keinen BYD-Schreibpfad; nur Android-Helligkeit ist steuerbar. **[belegt]/[Annahme]**

### Drei Vorbedingungen

| # | Vorbedingung | Warum |
|---|---|---|
| V1 | **Fahrzeugdiagnose** mit `nova-diag.sh` | RAM, Displays, Cluster-Panel, Berechtigungs-Schutzlevel, Autostart-Mechanik sind modell- und firmwareabhängig. |
| V2 | **Entscheidung zur CarPlay-Authentifizierung** (MFi-Chip-Hardware) | Ohne sie verbindet ein NØVA-Build kein iPhone. |
| V3 | **Netzwerk-ADB bleibt dauerhaft aktiv** | Cluster-Modi, Fahrzeug-Schreibzugriffe und Autostart-Reparatur laufen über die lokale ADB-Shell (Shell-UID, kein Root). |

### Gesamturteil

| Bereich | Urteil |
|---|---|
| CarPlay + Cluster-Navigation (P0) | **Wahrscheinlich umsetzbar** – technisch nachgewiesen, Authentifizierung braucht Hardware |
| NØVA Home / Launcher (P1) | **Wahrscheinlich umsetzbar** – Autostart ist firmwareabhängig und fragil |
| NØVA Bridge + Automations (P1) | **Wahrscheinlich umsetzbar** – Lesen sicher, Schreiben je FID am Fahrzeug validieren |
| Climate, Profiles, Settings, Diagnostics (P1) | **Wahrscheinlich umsetzbar** |
| Energy (P2) | **Wahrscheinlich umsetzbar** |
| Pet / Dog Mode (P2) | **Experimentell** – nur mit externem Temperatursensor sinnvoll, nie für unbeaufsichtigte Tiere freigeben |
| Cluster-Designs (P3) | **Experimentell** – technisch belegt, aber Konflikt mit CarPlay-Karte muss sauber geregelt werden |

---

## 2. Hardwareanalyse

### 2.1 Was belegt ist und was nicht

| Komponente | Deine Angabe | Recherchestand | Status |
|---|---|---|---|
| SoC | Snapdragon 665 / QCM6125 | DiLink 3.0 = QCM6125 „trinket“ (Dolphin-Messung, DiPlay-Doku „Qualcomm 6125“, XDA) | **[Community]**, für SEAL U nur abgeleitet |
| CPU | 4× Gold 2,0 GHz + 4× Silver 1,8 GHz | Qualcomm-/Quectel-/Thundercomm-Datenblätter | **[belegt]** für den Chip |
| GPU | Adreno 610 | Qualcomm Product Brief | **[belegt]** |
| RAM | 8 GB | Song Plus DM-i (Peru) wirbt mit 8 GB; Dolphin misst ~3,5 GB; QCM6125-Module max. 4 GB | **unklar – messen** |
| Android | 10 / API 29 | Dolphin, DiPlay-Doku | **[Community]** |
| Kernel | – | Dolphin: `4.14.117-perf` | **[Community]** |
| Zentraldisplay | 15,6" drehbar | 15,6" (Comfort/Design), 12,8" (Boost) | **[belegt]**, Auflösung unbekannt |
| Fahrerdisplay | 12,3" | 12,3" voll-digital; Android sieht nur das BYD-Container-Display 1920×720 oder 1280×480 | **[belegt]/[Community]** |
| WLAN/BT | – | SD665 integriert: 1×1 802.11ac (2,4 + 5 GHz), BT 5.0; Companion-Chip vermutlich WCN3950/3980 | **[belegt]/[Annahme]** |

**MJ 2027 ist eine andere Plattform:** Der SEAL U DM-i MJ 2027 kommt mit Google built-in (Android Automotive). Alle Aussagen hier gelten nur für MJ 2024–2026 mit DiLink 3.0. **[belegt]** (byd.com/de, Pressemitteilung MJ 2027)

### 2.2 Snapdragon 665 – Leistungsklasse

| Kennzahl | Wert | Einordnung |
|---|---|---|
| Fertigung | 11 nm FinFET | effizient, aber alt |
| Geekbench 5 | ~311 Single / ~1356 Multi | **[Community-DB]** |
| Geekbench 6 | ~334 Single / ~1200–1400 Multi | **[Community-DB]** |
| Raspberry Pi 5 (GB6) | 764 / 1604 | Single-Thread hat der SD665 nur ~45 % eines Pi 5 |
| Gold-Kerne | Cortex-A73-basiert | tragen UI-Thread, RenderThread, Decoder-Steuerung |
| Silver-Kerne | Cortex-A53-basiert | Hintergrund-cgroup landet hier |

**Konsequenzen [Annahme, aus Benchmarks abgeleitet]:**
- Die Single-Thread-Leistung ist der Engpass. Ein UI-Frame bei 60 Hz hat 16,6 ms; Layout-Inflation, Bitmap-Dekodierung oder JSON-Parsing auf dem Main-Thread kosten hier spürbar mehr als auf einem Smartphone.
- Vier Gold-Kerne teilen sich DiPlay (Netzwerk, Audio, Video-Steuerung), Hey BYD, BYD-Systemdienste und NØVA. Jede zusätzliche Dauerlast auf einem Gold-Kern konkurriert direkt mit der Sprachsteuerung.
- Hintergrundarbeit gehört auf `THREAD_PRIORITY_BACKGROUND`. Android ordnet diese Threads der Background-cgroup zu, die auf Qualcomm-Plattformen typischerweise auf die Silver-Kerne beschränkt ist.

### 2.3 Adreno 610

| Eigenschaft | Wert |
|---|---|
| APIs | OpenGL ES 3.2, Vulkan 1.1, OpenCL 2.0 **[belegt]** |
| Display-Ausgabe | intern max. FHD+ (2520×1080), extern FHD **[belegt]** |
| Klasse | Einsteiger-GPU; 3DMark Sling Shot Extreme ~2377 **[Community-DB]** |

**Konsequenzen:**
- Für eine 2D-Oberfläche reicht die GPU problemlos, solange nicht großflächig transparent überlagert wird (Overdraw).
- **Echtzeit-Blur existiert auf Android 10 nicht** als Plattformfunktion (`RenderEffect` kam erst mit API 31). „Liquid Glass“-Optik wird deshalb mit **vorgerenderten, statischen Unschärfe-Hintergründen** umgesetzt – das ist ohnehin die performanteste Lösung. **[belegt]** (API-Level)
- Vulkan oder eigenes OpenGL bringt für eine Launcher-Oberfläche keinen Vorteil; HWUI rendert bereits per GLES auf dem RenderThread. Ein 3D-Fahrzeugmodell würde die GPU dauerhaft belasten – **vorgerenderte Fahrzeugbilder** sind klar überlegen.

### 2.4 Speicher und Speicherbandbreite

- LPDDR4x bis 1866 MHz, 2×16 bit → theoretisch ~14,9 GB/s. **[Annahme, Rechnung]**
- Diese Bandbreite teilen sich CPU, GPU, Display-Controller und zwei Video-Decoder. Große Vollbild-Bitmaps (1920×1080×4 Byte ≈ 8 MB) bei jedem Frame neu zu zeichnen ist teuer.
- **RAM-Budget:** Bei ~3,5 GB nutzbarem RAM und laufendem BYD-System bleibt für Drittanwendungen wenig. Der Low Memory Killer (lmkd, Android 10 mit PSI, sofern der Kernel `CONFIG_PSI` hat) beendet dann zuerst gecachte Prozesse – und bei hohem Druck auch Dienste wie den Sprachassistenten. **[belegt]** (AOSP lmkd-Doku)

### 2.5 Hardware-Videodecodierung

| Eigenschaft | Wert |
|---|---|
| Decoder | H.264, H.265, VP8, VP9 **[belegt]** |
| Leistung | 4K30 oder 1080p120 **[belegt]** (Thundercomm QCM6125) |
| Gleichzeitige Decoder | nicht veröffentlicht |

DiPlay betreibt zwei Decoder gleichzeitig: Hauptbild (z. B. 1920×1080) und Cluster-Stream (1920×720 bei 30 fps). Rechnerisch liegt das unter dem 1080p120-Budget. **[Annahme, am Fahrzeug messen]**

**Low-Latency-Decoding:** `MediaCodec.KEY_LOW_LATENCY` gibt es erst ab Android 11. Auf API 29 bleiben kleine Eingabepuffer und herstellerspezifische Qualcomm-Schlüssel. DiPlay hat dafür bereits eigenes Frame-Pacing. **[belegt]**

### 2.6 Thermik und Throttling

Es gibt keine belastbaren SD665-Messungen aus dem Fahrzeug. Throttling hängt am Kühlkonzept der Head-Unit und an Sonneneinstrahlung im Sommer. **Muss gemessen werden** – das Diagnoseskript zeichnet mit `--sample` Temperaturzonen, Taktfrequenzen und GPU-Last über die Zeit auf. **[Lücke]**

### 2.7 Konnektivität

- **WLAN ist 1×1 und Single-Radio.** Hotspot oder Wi-Fi Direct und gleichzeitiger WLAN-Client-Betrieb teilen sich ein Funkmodul. **[belegt]** (Qualcomm Brief)
- **Wi-Fi Direct ruckelt auf DiLink 3**, weil der WLAN-Client des Fahrzeugs etwa alle 10 s scannt. DiPlay empfiehlt deshalb den **Fahrzeug-Hotspot** (ab 0.2.17 pausiert DiPlay den Scan per ADB). **[belegt]** (`docs/COMPATIBILITY.md`, `docs/SMOOTH_WIRELESS.md`, Issue #395)
- Bluetooth und 2,4-GHz-WLAN teilen sich das Band (Koexistenz). DiPlay bevorzugt bei Hotspot-Betrieb teilweise 2,4 GHz. **[belegt]**
- Auf dem SEAL U DM-i hing Wireless-CarPlay früher, weil DiPlay das Interface `usb_iap20` statt `wlan0` wählte; behoben seit 0.2.12/0.2.13 und erneut in 0.2.22. **[Community]** (Issue #205, PR #936/#950)

### 2.8 Antwort auf Frage 2 – konkrete Leistungsgrenzen

| Grenze | Folge für NØVA |
|---|---|
| Single-Thread ~45 % eines Raspberry Pi 5 | Main-Thread strikt entlasten, keine schweren Layouts, Baseline Profiles Pflicht |
| Vermutlich ~3,5 GB RAM | NØVA-UI-Prozess muss klein und jederzeit verwerfbar sein; keine Caches „auf Vorrat“ |
| Kein Echtzeit-Blur | Glas-Effekte nur statisch vorgerendert |
| Max. FHD+ | Assets für ~1080p, keine 4K-Ressourcen |
| 2 parallele Video-Decoder | dritter Decoder (z. B. Kartenkarte im Home) nur, wenn gemessen tragfähig |
| 1×1-WLAN, Single-Radio | Hotspot-Modus statt Wi-Fi Direct; keine NØVA-eigenen Netzwerkaktivitäten während CarPlay |
| Kein Low-Latency-Codec-Flag | Latenz über Puffer und Frame-Pacing, nicht über API |

---

## 3. Android-10- und DiLink-3.0-Analyse

### 3.1 Plattformregeln, die NØVA direkt betreffen

| Thema | Android 10 | Bedeutung |
|---|---|---|
| Activity-Start aus dem Hintergrund | verboten (Ausnahmen u. a. sichtbares Fenster, `SYSTEM_ALERT_WINDOW`) **[belegt]** | Autostart von CarPlay im Vollbild braucht Launcher-Status oder Overlay-Recht |
| Foreground Services | `foregroundServiceType` neu **[belegt]** | DiPlay nutzt `connectedDevice|microphone|location` |
| `BOOT_COMPLETED` | im Manifest erlaubt **[belegt]** | auf BYD aber standardmäßig blockiert (siehe 3.2) |
| `RoleManager.ROLE_HOME` | neu in API 29 **[belegt]** | auf DiLink per `cmd package set-home-activity` gesetzt |
| Multi-Display | `setLaunchDisplayId`, `Presentation`, Start nur auf vertrauenswürdigen Displays **[belegt]** | Cluster-Display ist ein BYD-Presentation-Display |
| lmkd | Userspace, PSI-basiert **[belegt]** | Messung von `/proc/pressure/memory` zeigt, ob PSI aktiv ist |
| ART-GC | Concurrent Copying **[belegt]** | kurze Pausen, aber Allokationen im Render-Pfad vermeiden |

### 3.2 BYD-spezifisches Verhalten (DiLink 3)

**Autostart und Standby:**
- BYD blockiert Hintergrundstarts und `BOOT_COMPLETED` für installierte Apps; im Log erscheint `ssc_skip … ignored !!!`. Freischaltung über die BYD-App **„Autostart-Verwaltung“** (`com.byd.appstartmanagement`) – deren Liste ist eine Blockliste mit invertierten Schaltern und muss **nach jeder Neuinstallation** geprüft werden. **[belegt]** (JErazo7 `docs/AGENT-IMPLEMENTATION-GUIDE.md` §6.2)
- DiPlay repariert zusätzlich per ADB `appops set <pkg> RUN_ANY_IN_BACKGROUND allow` und `cmd deviceidle whitelist +<pkg>` (`shared/.../hud/BydBootStartRepair.kt`). **[belegt]**
- Beim Ausschalten beendet BYD den App-Prozess; `ACTION_SCREEN_OFF` und `ACTION_SHUTDOWN` kommen nicht an. Zuverlässiges Signal ist `BYDAutoPowerDevice.getPowerCtlStatus(3)` bzw. der Listener `onPowerCtlStatusChanged`. **[belegt]** (SharkLab-Messung, BYD Shark)
- Auf DiLink 5 ist dokumentiert, dass der `CarPowerService` im Standby **alle Drittanbieter-Apps force-stoppt**; danach sind alle Broadcasts blockiert. Einziger funktionierender Rückweg dort: ein `NotificationListenerService`, den das System nach dem force-stop neu bindet. **[belegt]** (Open-DiKey `autostart.md`) Ob DiLink 3 dasselbe tut, ist offen. **[Annahme – messen]**
- DiLink setzt beim Aufwachen den Standard-Launcher teils auf BYD zurück; Kinex 0.5.9 meldet dazu eine Korrektur für Firmware „2605 und neuer“. **[Community]**
- BYD-Recents erzwingen beim Wegwischen einer App nach ~10 ms ein force-stop. **[belegt]** (DiPlay `DiPlaySessionService.kt`)

**Lokales ADB:**
- DiLink 3 hat einen lokalen `adbd` auf `127.0.0.1:5555`. Apps verbinden sich mit einem eigenen RSA-Schlüssel und werden einmalig per Dialog freigegeben. TLS-Pairing wird nicht unterstützt. **[belegt]** (DiPlay `adb/LocalAdb.kt`, `docs/BYD_NAVIGATION.md`)
- Darüber laufen Befehle mit Shell-UID (2000) – **kein Root**, aber deutlich mehr Rechte als eine normale App.
- Auf DiLink 5 setzt `com.byd.ota` `adb_enabled` bei jedem Start auf 0. Für DiLink 3 nicht belegt. **[belegt DiLink 5 / offen DiLink 3]**
- Entwickleroptionen sind laut Community ab Firmware „nach 2407“ gesperrt. Bei dir ist ADB aktiv, sonst würde die DiPlay-Cluster-Projektion nicht laufen. **[Community]/[Fahrzeug]**

**Tasten:**
- DiLink-3-Sprachtasten senden Keycode 327 (kurz) und 328 (lang), Play/Pause 331. Sie erreichen einen `AccessibilityService`, bevor der BYD-Window-Manager sie verarbeitet. **[belegt]** (DiPlay `docs/BYD_NAVIGATION.md`)
- BYD hat keine Accessibility-Einstellungsseite; DiPlay trägt den Dienst per ADB in `enabled_accessibility_services` ein. **[belegt]**

**Audio:**
- `com.android.bluetooth` (A2DP-Sink) kann CarPlay den Audio-Fokus stehlen (Issue #1229, Qin PLUS DiLink 3). **[Community]**
- `AUDIO_CARPLAY_CALL_STATUS` darf nicht gesetzt werden, sonst wird der Anrufer stumm. **[belegt]**

### 3.3 Hey BYD (Frage 21)

Belegt ist nur wenig: Das Aktivierungswort ist „Hi, BYD“, der Assistent braucht laut chinesischem BYD-Support Netz, und Nutzer berichten von gelegentlicher Trägheit, die ein Neustart behebt. **Einen belegten Zusammenhang mit Drittanbieter-Apps gibt es nicht.** **[belegt]/[Community]**

**Plausible Ursachen auf deiner Hardware [Annahme]:**

| Ursache | Mechanismus | NØVA-Gegenmaßnahme |
|---|---|---|
| RAM-Druck | lmkd beendet den Sprachdienst; jeder Aufruf wird zum Kaltstart (Sekunden) | NØVA ersetzt mehrere Apps; UI-Prozess klein, Bitmaps getrimmt bei `onTrimMemory` |
| CPU-Konkurrenz | Polling-Schleifen, Animationen, Decoder-Threads mehrerer Apps auf den Gold-Kernen | ereignisbasiert, keine Daueranimation, Hintergrund auf Silver-Kernen |
| Mikrofon-Konkurrenz | Android 10 erlaubt gleichzeitiges Aufnehmen nur eingeschränkt; eine App, die das Mikro offen hält, blockiert die Wake-Word-Erkennung | Mikrofon nur während Siri/Telefonat öffnen (DiPlay tut das bereits) |
| Audio-Fokus | mehrere Medien-Apps halten Fokus | eine Instanz verwaltet Fokus zentral |
| Netzwerk | Cloud-Erkennung konkurriert mit Hotspot-Verkehr und Updates mehrerer Apps | keine NØVA-Netzwerkaktivität während der Fahrt; DiPlay-Update-Check (`BackgroundUpdateWorker`) im Fork abschalten |
| Mehrere Accessibility-Dienste | jeder Dienst bekommt Tastenereignisse; Verzögerungen addieren sich | genau **ein** Accessibility-Dienst für Lenkradtasten |

Ob NØVA Hey BYD wirklich beschleunigt, lässt sich nur messen: Das Benchmark-System (Kapitel 9.4) misst die Zeit vom Tastendruck (Keycode 327 in `logcat`) bis zur Reaktion des Sprachdienstes in den Szenarien „Original“, „mit Zusatz-Apps“ und „mit NØVA“.

---

## 4. Repository-Analyse

### 4.1 Überblick

| Projekt | Zweck | Quellcode | Lizenz | Stand | Nutzen für NØVA |
|---|---|---|---|---|---|
| [DiPlay](https://github.com/shihabal3amri/DiPlay) | CarPlay-Empfänger | ja (Kotlin/Java/C) | **GPL-3.0**, Teile AGPL-3.0, Icons PolyForm NC | v0.2.22 (28.10.2026), `main` ~300 Commits voraus | **Kern-Engine** (Fork) |
| [xcertplay](https://github.com/shilapi/xcertplay) | Upstream von DiPlay | ja | GPL-3.0 | aktiv (11/2026) | Protokoll-Referenz, MFi-Treiber |
| [DiAuto](https://github.com/shihabal3amri/DiAuto) | Android-Auto-Empfänger | ja | **AGPL-3.0** | v0.3.12 (17.10.2026) | nur Referenz; keinen Code übernehmen |
| [Kinex](https://github.com/lexwah/kinex-dist) | Launcher | **nein**, nur APK | keine | 0.5.7 (23.11.2026) | Verhaltensreferenz (Changelog) |
| [Vektra](https://byd.forum/topic/107-vektra-custom-instrument-cluster-for-byd-dilink-3/) | Cluster-Designs | **nicht verfügbar** (Repo 404) | ? | v1.7.0 (Forum) | Nachweis: Cluster-Designs auf SEAL U möglich **[Community]** |
| [byd-cluster-dashboard](https://github.com/JErazo7/byd-cluster-dashboard) | Cluster „SharkLab“ | ja (Java, WebView-Skins) | **MIT** | v0.1.0 (18.11.2026) | **beste Cluster-Doku** (`docs/BYD-CONTAINER.md`) |
| [BYDMate](https://github.com/AndyShaman/BYDMate) | Daten, Steuerung, Automation | ja (Kotlin) | eigene Lizenz („NOASSERTION“) | v5.0.1 (13.12.2026) | **FID-Referenz** (live validiert); Code nicht übernehmen |
| [BYD-dev](https://github.com/ID-VerNe/BYD-dev) | Reverse-Engineering-Doku | Doku + dekompiliertes SDK | **keine** | 11/2026 | Klassen/Listener-Referenz; Code nicht übernehmen |
| [Open-DiKey](https://github.com/sp-hy/Open-DiKey) | Zubehör-App, Klima, Pet Mode | ja (Kotlin) | **MIT** | 11/2026 | Autostart-Erkenntnisse, Setter-Pfad DiLink 5 |
| [byd-dolphin-hacking](https://github.com/wheregoes/byd-dolphin-hacking) | Head-Unit-RE, DiLink 3 | ja (Java) | **keine** | 10/2026 | Plattformnächste Referenz (Android 10, QCM6125) |
| [dicar2](https://github.com/tsix2019/dicar2) | Fahrzeug-Dashboard | ja (Kotlin/Compose/GL) | **MIT** | v0.4.1 (10/2026) | Helper-Daemon-Ansatz (`app_process`) |
| [Yoldaş](https://github.com/yoldas-io/yoldas) | Launcher, Cluster, Dashcam | **nein** | proprietär | v0.15.42 (13.12.2026) | Changelog als Erfahrungsquelle |
| [SongDesk](https://github.com/hanshengzhao/SongDesk) | Launcher Song PLUS DM-i | ja (Kotlin/Compose) | **MIT** | – | Launcher-Referenz für Schwestermodell |

**Wichtig:** Fakten wie Feature-IDs, Binder-Befehle oder Displaynamen sind nicht urheberrechtlich geschützt und dürfen genutzt werden. **Code** aus Repos ohne Lizenz (BYD-dev, Dolphin) oder mit eigener Lizenz (BYDMate) wird nicht kopiert, sondern neu implementiert. MIT-Code (Open-DiKey, SharkLab, dicar2, SongDesk) darf mit Lizenzhinweis übernommen werden.

### 4.2 DiPlay-Codeanalyse

**Build und Struktur** **[belegt]** (`settings.gradle.kts`, `gradle/libs.versions.toml`, `docs/BUILD.md`)
- Gradle mit AGP 9.3.0, Kotlin 2.2.10, JDK 25, NDK 28.2, Compose BOM 2026.02.01.
- minSdk 24, targetSdk 37, Version 0.2.22 (versionCode 41). ABIs arm64-v8a, armeabi-v7a, x86, x86_64. Minify im Release aus.
- Native Bibliotheken: `libxcertplay_i2c` (MFi-Chip), `liblocal_hotspot_radio`, `libspeex_echo`.

| Modul | Inhalt | Für NØVA |
|---|---|---|
| `:shared` | gesamte Protokoll-Engine: `transport/`, `iap2/`, `airplay/`, `media/`, `network/`, `mfi/`, `hud/`, `orchestration/CarPlayController.kt` | **unverändert übernehmen** |
| `:common` | `CarPlayHostActivity.kt` (367 KB), `DiPlayActivity.kt` (433 KB, AGPL), `ClusterMapPresentation.kt`, `DiLink4ClusterDisplay.kt`, `DiPlaySessionService.kt`, `WheelKeyService`, `BootReceiver` | Host-Activity, Cluster, Service übernehmen; `DiPlayActivity` **nicht** |
| `:mobile` | Release-App `com.shihab.diplay` | ersetzen durch `:nova` |
| `samples/home` | Beispiel-Launcher, nutzt `:common` | **Vorlage** für NØVA Home |
| `samples/maphost` | eingebettete Karte | braucht API 30, auf DiLink 3 nicht nutzbar |

**Protokoll** **[belegt]**
- Kabel: USB-Host, iAP2 über USB-Mux, Lockdown/Pairing über TLS, **USB-NCM** mit IPv6 Link-Local (`NcmUsbBridge.kt`, `network/Ipv6NcmBridge.kt`), Routing über `CarPlayVpnService`.
- Drahtlos: iAP2 über Bluetooth-RFCOMM (`BluetoothRfcommDuplexStream.kt`, `Iap2WirelessControlClient.kt`), dann Bonjour (JmDNS, `CarPlayBonjour.kt`) und AirPlay-Session (`AirPlaySession.kt`, `PairSetup.kt`/`Srp6a.kt`, `PairVerify.kt`, `MfiSapAuthSetup.kt`, `ScreenStream.kt`).
- Video: `MediaCodec` auf Surface (`media/AndroidMediaSink.kt`, `CarPlayVideoSurface.kt`), HEVC optional.
- Audio: mehrere Streams (Media, Navigation, Telefon), Telefonie über eigenen Telecom-`ConnectionService`.
- Mikrofon/Siri: `media/MicrophoneUplink.kt`, Opus per MediaCodec oder Concentus, optional Speex-Echounterdrückung.
- Touch: `AirPlayHid.kt`, `AirPlayTouchSlots.kt`. Lenkradtasten: `WheelKeyService` (Accessibility) + `CarPlayMediaKeys.kt`.
- Standort ans iPhone: `location/AndroidCarPlayLocationProvider.kt`, `Iap2LocationClient.kt`.

**Verbindungsaufbau** **[belegt]**
- Modi (`WirelessHotspotMode`): `WIFI_P2P`, `LOCAL_ONLY_HOTSPOT`, `MANUAL` (Fahrzeug-Hotspot), `EXISTING_WIFI`; Band `AUTO`/2,4/5 GHz.
- Auto-Connect: `BootReceiver` (nur `BOOT_COMPLETED`), `PhoneBluetoothReceiver` (`ACL_CONNECTED` des gewählten iPhones).
- Watchdogs: `FirstTcpWatchdog`, `WiredStartWatchdog`, `WirelessStartupRetryBudget`.
- **Lücke:** Wiederaufnahme nach Standby/Suspend wird nicht behandelt (Issue #1389).

**Ressourcen** **[belegt]**
- Foreground Service `DiPlaySessionService` (`START_NOT_STICKY`), zwei Accessibility-Dienste (`WheelKeyService`, `UsbAutoConfirmService`), `VpnService`, `ConnectionService`, `BackgroundUpdateWorker` (WorkManager, GitHub-Updateprüfung), exportierter `MapEmbedService`.
- Keine `newWakeLock`-Treffer gefunden; WifiLock ungeprüft.

**Bekannte offene Probleme** **[Community]**: #423 (Tachozahl verschwindet im Vollbild-Cluster auf 1280×480), #1229 (Audio-Fokus DiLink 3), #1246 (Cluster-Theme), #1355 (WheelKeyService startet nach Prozess-Kill nicht neu), #1389 (Reconnect nach Aufwachen), #782/#712 (Siri-Routing), #888/#318 (Reconnect).

### 4.3 Lizenzanalyse

| Bestandteil | Lizenz | Konsequenz |
|---|---|---|
| DiPlay/xcertplay-Engine | GPL-3.0 | NØVA wird abgeleitetes Werk → **NØVA muss GPL-3.0 sein**, sobald es weitergegeben wird |
| `DiPlayActivity.kt`, Website | AGPL-3.0-only | **nicht übernehmen** – NØVA bekommt eigene Home-/Settings-UI |
| BYD-HUD-Icons (`shared/src/main/assets/byd-hud-icons`) | PolyForm Noncommercial 1.0.0 | nur nicht-kommerziell; besser durch eigene Icons ersetzen |
| CarPlay-Icon | Apple | nicht verwenden |
| SpeexDSP, Concentus | BSD | unkritisch |
| Bouncy Castle | MIT-ähnlich | unkritisch |
| JmDNS | Apache-2.0 | unkritisch (GPLv3-kompatibel) |
| Open-DiKey, SharkLab, dicar2, SongDesk | MIT | übernehmbar mit Hinweis |
| BYDMate, BYD-dev, Dolphin | eigene/keine | nur Fakten nutzen |

**Praktische Folge:** Solange NØVA nur in deinem eigenen Fahrzeug läuft und nicht weitergegeben wird, entstehen aus GPL/AGPL keine Pflichten (GPLv3 §2). Sobald du das APK an andere gibst, muss der vollständige Quellcode unter GPL-3.0 mitgegeben werden. **Empfehlung:** Das NØVA-Repository von Anfang an GPL-3.0 lizenzieren und als öffentlichen Fork führen – das vereinfacht auch Upstream-Beiträge. **[Annahme, keine Rechtsberatung]**

---

## 5. CarPlay-Integrationsstrategie (Fragen 8–13, 31)

### 5.1 Authentifizierung – die zentrale Entscheidung (Frage 12)

CarPlay verlangt, dass sich das Fahrzeug gegenüber dem iPhone mit einem Apple-Zertifikat und einer Signatur aus einem Apple-Authentifizierungschip ausweist – **pro Verbindung mehrfach live** (iAP2 über Bluetooth und erneut beim AirPlay-`/auth-setup`). Ein einmaliges Auslesen genügt nicht. **[belegt]** (Apple Platform Security; xcertplay `Iap2MfiAuthenticationClient.kt`, `airplay/MfiSapAuthSetup.kt`)

DiPlay kennt vier Quellen (`MfiTarget` in `orchestration/CarPlayRuntimeConfig.kt`): **[belegt]**

| Quelle | Wie | Mit deiner Vorgabe vereinbar? |
|---|---|---|
| `LOCAL` | Zertifikat + privater Schlüssel als Datei (`identity.pk8`, `certificate.p7b`) | **Nein.** Das Release-APK bündelt eine „accessory identity recovered from public firmware“ – eine fremde, extrahierte Identität. Der Quellcode-Build lehnt gebündelte Schlüssel ab (`rejectBundledCredentials`). |
| `USB_CH341` | echter MFi-Chip auf CH341-USB-I²C-Platine | **Ja.** Identität bleibt im Chip, wird nie kopiert. |
| `I2C` | Chip am I²C-Bus der Head-Unit | Nur falls die Head-Unit einen hat – unwahrscheinlich. |
| `REMOTE` | HTTP-Signaturserver; getestet nur mit Apple-„BAA“ über ein **gejailbreaktes** iPhone/iPad | **Nein** (Umgehung, Jailbreak nötig). |

**Was das für dich heißt:** Deine heute funktionierende CarPlay-Verbindung basiert auf der gebündelten Fremd-Identität des DiPlay-Release-APK. **NØVA wird diese Identität nicht übernehmen und nicht bündeln.** Ein NØVA-Build verbindet sich erst, wenn eine eigene Authentifizierungsquelle angeschlossen ist.

**Empfehlung – Stufe B (bleibt im DiPlay-Stack):**
- **CH341-Platine mit MFi-Chip** (Open-Hardware-Design: https://github.com/shilapi/ch341-to-mfi-chip; CH341F + MFI337S3959, getestet als USB-A-Variante mit 3,3 V). Der Treiber `transport/Ch341I2cTransport.kt` ist in DiPlay enthalten. **[belegt]**
- Apple nimmt laut MFi-FAQ ausdrücklich „Individuals creating accessories for personal use“ vom MFi-Programm aus. Einen rechtmäßig gekauften Chip im eigenen Auto zu betreiben ist damit nach meiner Einschätzung unproblematisch. **[belegt]** (https://mfi.apple.com/en/faqs) / **[Annahme, keine Rechtsberatung]**
- **Offene Risiken:** Chips sind für Privatleute fast nur über den Graumarkt erhältlich, teils ausgelötet. Ob die USB-Ports von DiLink 3 USB-Host für die Platine zulassen (zusätzlich zum iPhone-Kabel bei Wired-CarPlay), ist ungetestet. **[Community]/[Annahme]**

**Alternative – Stufe A (Carlinkit-Dongle, z. B. CPC200-CCPA):** Der Dongle übernimmt Authentifizierung, Bluetooth und WLAN selbst; die App bekommt nur Video, Audio und Touch über ein proprietäres USB-Protokoll (Referenzen: lvalen91/carlink, Unlicense; node-CarPlay, MIT). Vorteil: keine Schlüssel, iOS-Änderungen fängt die Dongle-Firmware ab. **Nachteil: Der DiPlay-Stack und sehr wahrscheinlich die native Cluster-Karte (zweiter CarPlay-Videostream) gehen verloren**, Latenz steigt. **Nicht empfohlen**, weil die Cluster-Navigation dein wichtigster Ausgangspunkt ist. **[Annahme]**

**Übergang:** Bis die Hardware da ist, bleibt deine bestehende DiPlay-App installiert und NØVA integriert sie von außen (siehe 5.3, Phase 2a). Diese App ist deine eigene Installation – NØVA liefert sie nicht mit und greift nicht auf ihre Schlüsseldateien zu.

**iOS-Risiko:** Apple kann einzelne Zertifikate oder Chip-Generationen per iOS-Update sperren. Eine öffentlich extrahierte, tausendfach geteilte Identität ist am stärksten gefährdet (DiPlay nennt das selbst „unresolved“); ein einzelner echter Chip deutlich weniger. **[belegt]/[Annahme]**

### 5.2 Fork oder Neuentwicklung? (Fragen 8, 9)

**Fork von DiPlay – eindeutig.** Eine eigene CarPlay-Implementierung (iAP2, AirPlay, NCM, Pairing, MFi-SAP, Audio, Cluster) wäre Jahre an Reverse Engineering, die DiPlay mit einem sehr aktiven Maintainer bereits geleistet hat.

**Aufbau des Forks:**

```
nova-os/                     (GitHub-Fork von DiPlay, GPL-3.0)
├── shared/                  DiPlay-Engine – nicht verändern
├── common/                  DiPlay-Host/Cluster – nur minimale Hooks
├── mobile/                  DiPlay-App – bleibt für Upstream-Merges erhalten, wird nicht ausgeliefert
├── nova/                    ← NØVA-App-Modul (applicationId z. B. app.nova.os)
├── nova-core/               ← Event-Bus, Settings, Logging, Recovery
├── nova-bridge/             ← Fahrzeugschnittstelle
├── nova-automation/         ← Engine (reines Kotlin, ohne Android → JVM-Unit-Tests)
├── nova-design/             ← Design-Tokens, Komponenten, Icons
└── nova-feature-*/          ← Home, Climate, Energy, Pet, Cluster, Settings, Diagnostics
```

**Regeln für den Fork:**
- NØVA-Code liegt ausschließlich in eigenen Modulen.
- Änderungen an `:shared`/`:common` nur als kleine, generische Hooks (z. B. Session-Status-Callback, Cluster-Owner-Callback), die als Pull Request upstream angeboten werden.
- `DiPlayActivity.kt` (AGPL) und Website werden nicht in `:nova` eingebunden.
- `BackgroundUpdateWorker` im NØVA-Build deaktivieren (keine Netzwerklast, keine Fremd-Updates).

### 5.3 DiPlay-Updates übernehmen (Frage 31)

- Upstream als Git-Remote `upstream`; **nur auf Release-Tags** mergen, nicht auf `main` (dort ~300 ungetestete Commits, Regressionen wie in 0.2.21).
- Ablauf je DiPlay-Release: Branch `sync/diplay-0.2.x` → Merge → automatischer Build + Unit-Tests → Smoke-Test im Fahrzeug (Checkliste: Wired, Wireless, Cluster Vollbild, Siri, Telefonat, Rückfahrkamera) → Merge nach `main`.
- Je weniger NØVA in `:shared`/`:common` ändert, desto konfliktfreier bleibt das. Ziel: < 10 geänderte Zeilen in DiPlay-Modulen, Rest über Hooks.
- Abgeraten: AAR-Einbindung (kein offizieller Publish, Ressourcen in `:common` verflochten) und `git subtree` (hoher Konfliktaufwand bei dieser Änderungsrate). **[belegt]/[Annahme]**

### 5.4 Cluster-Navigation erhalten (Fragen 10, 11)

**So funktioniert es heute** **[belegt]** (`hud/BydAmapAdapter.kt`, `hud/BydDiLink3ClusterOutput.kt`, `hud/DiLink3ClusterModeSession.kt`, `airplay/CarPlayClusterDisplay.kt`, `ClusterMapPresentation.kt`, `docs/BYD_NAVIGATION.md`):
1. DiPlay meldet dem iPhone ein zweites Display ohne Eingabe mit `initialUrl = "maps:/car/instrumentcluster/map"`; das iPhone sendet einen zweiten Videostream (Standard 83 % Skalierung, 30 fps).
2. Über die lokale ADB-Shell: `service call AutoContainer 2 i32 1000 i32 <n>` – 16 = Vollbild, 17 = halb, 18 = Werkszustand, 35 = Display anlegen, 39 = Simple-Navi.
3. Danach existiert das Display `fission_bg_xdjaVirtualSurface` (1920×720 oder 1280×480, Owner `com.xdja.containerservice`). DiPlay sucht es **nach Name und Größe, nicht nach ID**.
4. Ein `Presentation`-Fenster mit eigenem Decoder zeigt den Stream.
5. Ein Recovery-Journal stellt nach Abstürzen Modus 18 wieder her; alle 30 s wird der Modus erneut gesetzt.

**Für NØVA:** Diese Kette wird **unverändert** aus `:shared`/`:common` übernommen. Deine bisherigen DiPlay-Einstellungen liegen in SharedPreferences `xcertplay_airplay`; NØVA nutzt dieselben Schlüssel weiter. Da sich die App-ID ändert, ist eine einmalige Übernahme nötig (Export in DiPlay → Import in NØVA, oder ADB-Backup). **[Annahme]**

**Bleibt die Karte, wenn NØVA Home geöffnet ist? Ja – wahrscheinlich.** Die `Presentation` hängt am CarPlay-Session-Service, nicht an der sichtbaren Activity. Wenn die Home-Oberfläche in den Vordergrund kommt, laufen Session, Audio und Cluster-Decoder weiter; nur der Hauptbild-Decoder pausiert. DiPlays `samples/home` und `SameTaskCarPlayHostActivity` (mit `allowEmbedded`) sind genau dafür gebaut. **[belegt für Architektur]/[Annahme für dein Fahrzeug – testen]**

**Achtung bei Vollbild-Modus 16:** Auf 1280×480-Panels verschwindet die Tachozahl (Issue #423). Bei 1920×720 bleiben Tempo und Anzeigen laut DiPlay-Test (Han) sichtbar. **Für den SEAL U prüfen:** Panelgröße und ob Warnleuchten, Gang und Tempo bei 16 sichtbar bleiben. Falls nicht: Modus 17 als Standard. **[belegt]/[offen]**

### 5.5 Wechsel CarPlay ↔ NØVA Home

- CarPlay-Host-Activity und NØVA Home liegen in **derselben Task-Struktur** wie im DiPlay-Sample (`SameTaskCarPlayHostActivity`). Rückkehr = Activity-Wechsel, keine Neuverbindung.
- Beim Wechsel zu Home: Hauptbild-Decoder freigeben oder pausieren (spart GPU und Speicherbandbreite), Session und Audio laufen weiter.
- Beim Wechsel zurück: Surface neu anbinden, iPhone sendet Keyframe. Ziel < 500 ms ist realistisch, da kein Prozessstart nötig ist. **[Annahme – messen]**

### 5.6 Verbindungszeit optimieren (Frage 13)

| Maßnahme | Wirkung |
|---|---|
| Fahrzeug-Hotspot statt Wi-Fi Direct | kein Scan-Ruckeln, kein P2P-Aufbau **[belegt]** |
| Feste Bevorzugung des Haupt-iPhones (MAC) | kein Geräteauswahl-Schritt |
| Start auf `ACL_CONNECTED` *und* auf Aufwachen aus Standby | schließt Lücke #1389 |
| Pairing-Daten persistent, `pair-verify` statt `pair-setup` | spart Schlüsselaustausch |
| Keine NØVA-Last in den ersten 15 s nach dem Aufwachen | CPU frei für Verbindung |
| Messung jeder Phase (BT-ACL → iAP2 → WLAN → Bonjour → RTSP → erstes Bild) | zeigt den echten Engpass |

**Realistische Erwartung:** Wireless 8–15 s ab Netzwerkbereitschaft, Kabel deutlich schneller. Ziel „unter 10 s“ ist erreichbar, aber nicht garantiert. **[Annahme]**

---

## 6. Fahrzeug-API-Strategie (Fragen 15–17)

### 6.1 Architektur der BYD-Schnittstelle **[belegt]**

Alle Fahrzeugfunktionen laufen über `android.hardware.bydauto.*`:
- `BYDAuto<Gerät>Device.getInstance(Context)` (Singleton) → typisierte Getter/Setter oder generisch `get(cmdId, param)` / `set(cmdId, p1, p2)`.
- Events über `registerListener(listener[, int[] featureIds])`, z. B. `AbsBYDAutoAcListener`, `AbsBYDAutoBodyworkListener`, `AbsBYDAutoSettingListener`.
- Serverseite: Systemdienst `autoservice` (Binder `android.gui.BYDAutoServer`).

**Drei Zugriffswege:**

| Weg | Rechte | Einsatz in NØVA |
|---|---|---|
| SDK per Reflection + `BydPermissionContext` (ContextWrapper, der die clientseitige `BYDAUTO_*`-Prüfung als erteilt meldet) | normale App; Server prüft beim Lesen nicht erneut **[belegt]** (ID-VerNe-Forensik) | **Lesen + Listener** |
| `service call autoservice 6 i32 <dev> i32 <fid> i32 <wert>` über lokale ADB-Shell | Shell-UID | **Schreiben** (Fallback) |
| Helper-Daemon per `app_process` mit Shell-UID, direkter Binder-`transact` | Shell-UID, einmal pro Boot gestartet | **Schreiben** (bevorzugt, geringste Latenz) |

**Berechtigungen:** Das Schutzlevel der `BYDAUTO_*_SET`-Rechte ist widersprüchlich dokumentiert (signature vs. normal) und **firmwareabhängig**. Das Diagnoseskript liest es aus (`pm list permissions -f`). **[belegt, konfliktär]**

### 6.2 Lesbare Fahrzeugdaten (Frage 15)

| Daten | Quelle | Status |
|---|---|---|
| Akkustand (SoC) | `BYDAutoStatisticDevice`, FID 1145045040 | **[belegt]** |
| Tankfüllstand | FID 1246785600 | **[belegt]** |
| Elektrische Reichweite | FID 1246765118 | **[belegt]** |
| Kraftstoff-Reichweite / Gesamt | FID 1246773304 (+ elektrisch) | **[belegt]** |
| Kilometerstand | FID 1246765072 | **[belegt]** |
| Ladezustand, -leistung, -typ, Restzeit, Stecker | `BYDAutoChargingDevice` | **[belegt]** |
| Außentemperatur | `BYDAutoAcDevice.getTemprature(4)` | **[belegt]** |
| Klima-Solltemperatur | Zone 1/2 | **[belegt]** |
| **Innenraum-Isttemperatur** | **nicht verfügbar** | **[belegt]** (Dolphin, erschöpfend geprüft) |
| Geschwindigkeit, Pedale | `BYDAutoSpeedDevice` | **[belegt]** |
| Fahrstufe | `BYDAutoGearboxDevice.getGearboxAutoModeType()` | **[belegt]** |
| Türen, Schloss | `BYDAutoBodyworkDevice`, `BYDAutoDoorLockDevice` + Listener | **[belegt]** |
| Zündung OFF/ACC/ON | `getPowerLevel()`, `getPowerCtlStatus(3)` | **[belegt]** |
| Lichtsensor (Stufe 1–5) | `BYDAutoSensorDevice.getLightIntensity()` | **[belegt]** |
| Regensensor | Wischer-Rechte vorhanden, Getter unklar | **[Community]** |
| Verbrauch | `BYDAutoStatisticDevice` | **[belegt]** |
| Motor (Drehzahl, Zustand), Energiemodus EV/HEV | `BYDAutoEngineDevice`, `BYDAutoEnergyDevice` | **[belegt]** |

Die FIDs stammen von Dolphin (DiLink 3) bzw. Open-DiKey (DiLink 5). **Jede FID muss am SEAL U verifiziert werden** – das übernimmt die Fähigkeitserkennung der Bridge (6.4).

### 6.3 Steuerbare Komfortfunktionen (Fragen 16, 17)

Primärquelle: BYDMate `WriteAllowlist.kt` (v5.0.1, „live validiert“ meist am Leopard 3). **[belegt]**

| Funktion | Kanal (dev / FID) | Werte | Evidenz | Für SEAL U |
|---|---|---|---|---|
| Schiebedach | 1001 / 1125122056 | 1 auf, 2 zu, 3 kipp, 4 stopp | **live** | wahrscheinlich |
| Panoramadach-Rollo | 1001 / 1125122060 | 1 auf, 2 zu | **live** | wahrscheinlich |
| Sitzheizung Fahrer/Beifahrer | 1000 / 1276248084, …092 (Schalter), 1276252180, …188 (Stufe) | Stufe 1–5 | **live**, aber auf Song L/Han wirkungslos → Fallback 1001 | **unsicher** – Kanal am Fahrzeug ermitteln |
| Sitzbelüftung | 1000 / 1276248080, …088 (Schalter), 1276252176, …184 | Stufe 1–5 | **live** | wie Sitzheizung |
| Lenkradheizung | 1023 / 944767029, 1276256274 | 1/2, Stufe 1–5 | **unvalidiert** | experimentell |
| Klima an/aus | 1000 / 501219364 | 0/1 | **live** | wahrscheinlich |
| Auto/Manuell | 1000 / 501219352 | 0/1 | **live** | wahrscheinlich |
| Zieltemperatur | 1000 / 501219368 | 16–33 °C (modellabhängig) | **live** | wahrscheinlich |
| Gebläsestufe | 1000 / 501219340 (FID modellabhängig) | 1–7 | **unvalidiert**; Dolphin live über Basis-`set` | experimentell |
| Luftverteilung | `setAcWindMode` | Gesicht/Fuß/Defrost | **live Dolphin** | wahrscheinlich |
| Umluft | 1000 / 501219355 | 0/1 | **live** | wahrscheinlich |
| Heckscheibe/Defrost | 1000 / 501219357 | 0/1 | **live** | wahrscheinlich |
| Ambiente-Helligkeit | 1023 / 1069547536 | aus, Stufe 1–4 | **live** | wahrscheinlich |
| **Ambiente-Farbe** | Callback `onIALColorChanged` belegt, Schreib-FID nicht | – | **[Community]** | **experimentell** |
| **Display-Helligkeit (Fahrzeug)** | kein BYD-Schreibpfad | – | – | nur Android-Helligkeit **[Annahme]** |
| Medienlautstärke | Android `AudioManager` | 0–100 % | **[belegt]** | **bestätigt umsetzbar** |
| Fenster | 1001 / mehrere FIDs | 0–100 % | **live** | wahrscheinlich (nicht gefordert) |

**Antwort Frage 17:** Schiebedach, Klimaanlage und Ambiente-Helligkeit sind über Automationen sehr wahrscheinlich steuerbar. Sitzheizung ist wahrscheinlich steuerbar, der richtige Kanal muss am SEAL U gefunden werden. Lenkradheizung und Ambiente-Farbe sind experimentell. Ob dein Fahrzeug Lenkradheizung, Sitzbelüftung und ein öffnendes Schiebedach überhaupt hat, hängt von der Ausstattungslinie ab (bitte bestätigen).

**Schutzmechanismen:** Unzulässige Schreibversuche lehnt die Fahrzeugsteuerung selbst ab (Rückgabecodes `FAILED`, `INVALID_VALUE`, `BUSY`). Einklemmschutz und Fahrsperren liegen im Steuergerät, nicht in der App, und werden von NØVA nicht berührt. **[belegt]** NØVA ergänzt eigene, strengere Regeln (6.5).

### 6.4 NØVA Bridge – Aufbau

```
                 ┌────────────────────────── NØVA Bridge ──────────────────────────┐
Module ──subscribe(Signal)──▶ SignalRegistry ──refcount──▶ ReadChannel (SDK + Listener)
   ▲                              │                          └─ Fallback: adaptives Polling
   └──── StateFlow<Value+Zeit+Qualität> ◀── Cache (Zeitstempel, Plausibilität, veraltet?)
Module ──request(Action)──▶ ActionQueue ──▶ Guard (Regeln) ──▶ WriteChannel (Helper-Daemon/ADB)
                                                                  └─ Readback-Prüfung, Timeout
CapabilityProbe (beim Start je Firmware-Fingerprint) ──▶ CapabilityMatrix (persistiert)
```

- **Ein Abonnement pro Signal, egal wie viele Module zuhören** (Referenzzählung). Ohne Abonnenten wird der Listener abgemeldet.
- **Ereignisbasiert zuerst.** Polling nur, wo es keinen Listener gibt; Intervall dynamisch: 0,5 s nur während ein Bildschirm das Signal sichtbar zeigt, 5–30 s im Hintergrund, aus im Standby.
- **Jeder Wert trägt Zeitstempel und Qualität** (`OK`, `STALE`, `INVALID`, `UNAVAILABLE`). Automationen und Dog Mode werten nur `OK` aus.
- **SharkLab-Hinweis beachten:** Fahrzeug-Singletons liefern nach einiger Zeit teils veraltete Werte und müssen neu erzeugt werden. Die Bridge erkennt „eingefrorene“ Werte und baut die Verbindung neu auf. **[belegt]**
- **Fähigkeitserkennung:** Beim ersten Start und nach jedem Firmware-Update (geänderter `ro.build.fingerprint`) prüft die Bridge, welche Geräte, Getter und Listener existieren und plausible Werte liefern. Schreibfunktionen werden **nie automatisch getestet**, sondern einzeln vom Nutzer im Stand über einen Assistenten freigeschaltet („Schiebedach kippen – hat es funktioniert?“). Erst danach erscheinen sie in Automationen.
- **Schreiben:** eine serialisierte Warteschlange je Aktor, Readback nach der Aktion, Timeout, Ergebnisprotokoll.

### 6.5 Sicherheitsregeln für Fahrzeugaktionen

- **Nur Komfort-Allowlist.** Keine Schreibzugriffe auf Antrieb, Lenkung, Bremsen, Airbags, Fahrassistenz, Licht-Steuergeräte oder CAN-Sendebefehle (`tx=42 sendCan` ist in NØVA gesperrt).
- **Fahrzustandsregeln:** Schiebedach, Fenster und Rollo per Automation nur bei Geschwindigkeit 0 und Fahrstufe P, unabhängig davon, was das Fahrzeug selbst erlaubt.
- **Wertebereiche je FID** begrenzen (z. B. Temperatur 16–28 °C, Stufen 1–3 statt 1–5, wenn das Fahrzeug nur 3 kennt).
- **Rate Limit** je Aktor (z. B. max. 1 Schreibvorgang/2 s, max. 10/min).
- **Manuelle Bedienung hat Vorrang** (siehe 10.4).

---

## 7. Technologievergleich (Fragen 4, 26)

| Technologie | Startzeit | RAM | Main-Thread-Last | Bewertung für SD665 |
|---|---|---|---|---|
| **Native Views (Kotlin, programmatisch oder flaches XML, eigene `View.onDraw`-Komponenten)** | am schnellsten (Framework vorgeladen im Zygote) | am geringsten | gering bei flacher Hierarchie | **Empfohlen für Home, Dock, Schnellzugriffe, Cluster** |
| Jetpack Compose | langsamer (Bibliothek ungebündelt, JIT ohne Profile) | +20–40 MB **[Annahme]** | höher bei Recomposition | **Zulässig für selten genutzte Bildschirme** (Automationseditor, Einstellungen), wenn Benchmark es bestätigt |
| WebView | langsam, eigener Renderprozess | +80–150 MB **[Annahme]** | hoch | **Ausgeschlossen** (Vorgabe „keine WebViews“) |
| OpenGL ES direkt | – | – | – | nur falls ein Cluster-Design echte 3D-Effekte braucht; sonst nein |
| Vulkan | – | – | – | kein Nutzen für 2D-UI |
| C++/NDK | – | – | – | nur wo DiPlay ihn bereits nutzt (I²C, Echo) |
| Kotlin | – | – | – | **Sprache für alles Neue** |
| Java | – | – | – | nur in übernommenem DiPlay-Code |

**Hinweis:** Teile von DiPlays `:common` nutzen bereits Compose. Wird nur `CarPlayHostActivity` übernommen, ist zu prüfen, ob dabei Compose geladen wird. Die Entscheidung Views vs. Compose für den Rest wird in Phase 1 **per Benchmark** getroffen: identischer Home-Bildschirm in beiden Varianten, gemessen mit Jetpack Macrobenchmark (Kaltstart, Warmstart, Frame-Timing, PSS) **auf dem Fahrzeug**.

**Konkreter Stack (Frage 26):**

| Bereich | Wahl |
|---|---|
| Sprache | Kotlin (Version passend zu DiPlay, derzeit 2.2.x) |
| Build | Gradle (DiPlay-Toolchain: AGP 9.3, JDK 25, NDK 28.2), Version Catalog |
| Nebenläufigkeit | Kotlin Coroutines + Flow (StateFlow für Fahrzeugsignale) |
| Persistenz | SQLite über Room (Fahrten, Ladevorgänge, Logs); kotlinx.serialization-JSON für Automationen/Profile (lesbar, exportierbar) |
| DI | manuell (Service Locator) – kein Hilt/Dagger, spart Startzeit |
| Bilder | WebP, vorskaliert auf Displaygröße; keine Bildlade-Bibliothek nötig |
| Start-Optimierung | R8 aktiv, Baseline Profiles (ProfileInstaller) |
| Tests | JUnit 5 + Kotest (Engine), Robolectric (Android-Logik), Macrobenchmark (Leistung), Emulator API 29 (UI) |
| CI | GitHub Actions: Build, Unit-Tests, Lint, APK-Artefakt |

---

## 8. Empfohlene Systemarchitektur (Fragen 3, 20, 22, 33)

### 8.1 Prozessaufteilung

| Prozess | Inhalt | Lebensdauer |
|---|---|---|
| **Hauptprozess** `app.nova.os` | DiPlay-Engine (Session-Service, CarPlay-Host-Activity, Cluster-Presentation), NØVA Bridge, Automation Engine, Recovery-Watchdog | Foreground Service, läuft während der Fahrt durch |
| **UI-Prozess** `app.nova.os:ui` | NØVA Home, Climate, Energy, Settings, Editor, Diagnostics | darf jederzeit vom System beendet werden |

**Begründung:**
- Ein Absturz in der Home-Oberfläche reißt CarPlay nicht mit.
- Bei RAM-Druck kann Android den UI-Prozess verwerfen, ohne CarPlay und Automationen zu stören.
- Kosten: ein zusätzlicher Prozess ≈ +25–40 MB Grundlast **[Annahme]**. Wird in Phase 1 gemessen; ist der Gewinn zu klein, wandert die UI in den Hauptprozess.
- Kommunikation: gebundener Dienst mit AIDL/Messenger; die UI bekommt Fahrzeugsignale als kompakte Snapshots, nicht jedes Einzelereignis.

### 8.2 Ereignisfluss

```
BYD-Listener ─┐
CarPlay-Status ┼─▶ NØVA Core EventBus (in-process, SharedFlow) ─┬─▶ Automation Engine
Zeit/Sonne ────┤                                                ├─▶ Pet-Monitor (nur aktiv im Dog Mode)
Nutzer-UI ─────┘                                                ├─▶ Energy-Recorder (Fahrtbeginn/-ende)
                                                                └─▶ UI-Prozess (nur wenn sichtbar)
```

### 8.3 Warum das schneller ist als mehrere Apps (Frage 20)

| Heute (mehrere Apps) | NØVA |
|---|---|
| Jede App: eigene Runtime (~25–40 MB), eigene Foreground Services | ein Hauptprozess + ein verwerfbarer UI-Prozess |
| Mehrere Apps pollen dieselben Fahrzeugwerte | ein Abonnement je Signal |
| Mehrere Accessibility-Dienste filtern jede Taste | genau einer |
| Mehrere Apps kämpfen um das Cluster-Display (alle 30 s/60 s neu gesetzt) | ein Besitzer-Arbiter |
| Mehrere Apps halten Audio-Fokus/Mikrofon | zentrale Verwaltung |
| Mehrere Update-Checks, Telemetrie | keine Netzwerkaktivität |

### 8.4 Rendering entlasten, während CarPlay läuft (Frage 22)

**Ja, vollständig.** Ist CarPlay im Vordergrund, ist die Home-Activity im Zustand `stopped` und zeichnet keinen einzigen Frame. Zusätzlich:
- Kein Widget, Live-Wallpaper oder Overlay von NØVA ist sichtbar.
- Abonnements für reine Anzeigewerte (z. B. Momentanverbrauch) werden bei `onStop` beendet.
- Bei `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` werden große Bitmaps (Fahrzeugbild) freigegeben bzw. als Hardware-Bitmap im GPU-Speicher gehalten (Entscheidung nach Messung).
- Es laufen nur: CarPlay-Engine, Bridge-Listener für aktive Automationen, Event-Bus. Ziel < 2 % CPU zusätzlich.

### 8.5 Langfristige Wartbarkeit (Frage 33)

- **Feature-Module** mit klaren Schnittstellen (`nova-bridge` kennt keine UI, `nova-automation` kennt kein Android).
- **Fahrzeugprofile als Daten**, nicht als Code: FIDs, Wertebereiche, Kanal je Modell/Firmware in einer JSON-Datei (`vehicle-profiles/seal-u-dmi-dilink3.json`). Neue Firmware = neue Datei, kein neuer Code.
- **Architektur-Entscheidungen als ADRs** in `docs/adr/`.
- **Semantische Versionierung**, Changelog, CI-Build für jedes Tag.

---

## 9. Performance-Strategie

### 9.1 Regeln

1. **Nichts läuft, was niemand sieht.** Sichtbarkeitsgesteuerte Abonnements, keine Hintergrund-Renderings.
2. **Keine Daueranimationen.** Animationen nur als Reaktion auf Eingaben, max. 250 ms, nur Transform/Alpha (GPU-billig).
3. **Kein Blur zur Laufzeit.** Glaseffekte aus vorgerenderten Bitmaps.
4. **Flache View-Hierarchien**, eigene `onDraw`-Komponenten für Anzeigen (Akku-Ring, Temperatur).
5. **Allokationsfreier Render-Pfad**, keine Objekte in `onDraw`.
6. **Threads:** UI-Thread nur UI; Bridge-Lesevorgänge auf einem eigenen Thread mit Standardpriorität; Logging, Datenbank, Statistik mit `THREAD_PRIORITY_BACKGROUND` (Silver-Kerne).
7. **Startzeit:** Lazy-Initialisierung aller Module; Cluster-, Pet- und Energy-Module werden erst geladen, wenn sie aktiviert sind.
8. **Wake Locks:** keine eigenen; Ausnahme Dog Mode (bewusst, sichtbar, zeitlich begrenzt).
9. **Netzwerk:** keine, außer optionalen, ausdrücklich eingeschalteten Funktionen (z. B. Benachrichtigung im Dog Mode).
10. **Nach dem Aufwachen:** 15 s Ruhefenster für CarPlay-Verbindung und BYD-Dienste; NØVA-Automationen „Fahrzeugstart“ laufen sofort, alles andere danach.

### 9.2 Performance-Profile

| Profil | Animationen | Glas-Effekte | Polling-Intervalle | Fahrzeugbild |
|---|---|---|---|---|
| **Eco** | aus | aus (Vollfarbflächen) | ×2 | statisch, kleinere Auflösung |
| **Balanced** (Standard) | kurz (≤ 200 ms) | statisch vorgerendert | Standard | statisch |
| **Premium** | erweitert (≤ 350 ms) | mehr Ebenen | Standard | Wechsel zwischen vorgerenderten Ansichten |

Premium wird nur freigegeben, wenn der Benchmark auf dem Fahrzeug 99 % der Frames unter 16,6 ms zeigt.

### 9.3 Realismus der Zielwerte

| Ziel | Einschätzung |
|---|---|
| Launcher-Start < 2 s nach Systembereitschaft | **realistisch** (Kaltstart mit Baseline Profile ~0,6–1,2 s **[Annahme]**); Risiko ist BYDs Autostart-Sperre, nicht die Startzeit |
| Rückkehr aus CarPlay < 500 ms | **realistisch** (warmer Activity-Wechsel) |
| CarPlay < 10 s nach Netzwerkbereitschaft | **möglich, nicht garantiert** (8–15 s wireless) |
| CPU im Leerlauf < 2 % | **realistisch** bei ereignisbasierter Bridge |
| Home-RAM < 100 MB ohne CarPlay-Engine | **realistisch mit Views** (~50–80 MB PSS **[Annahme]**), knapp mit Compose |
| Keine Rendering-Last im Hintergrund | **realistisch** |
| Keine Cloud, kein Root | **realistisch** (Root nicht nötig; lokales ADB schon) |
| Hey BYD ohne zusätzliche Verzögerung | **messbar, nicht garantierbar** |
| Rückfahrkamera unbeeinträchtigt | **realistisch**, wenn NØVA keine Overlays über die Kamera legt (Kinex-/DiPlay-Fehler bekannt, siehe 11) |

### 9.4 Benchmark-System

Basis ist dasselbe Diagnoseskript mit `--sample` und `--label`, später ergänzt um eine NØVA-interne Messfunktion.

| Szenario | Label |
|---|---|
| Originales BYD-System | `stock` |
| BYD mit heutigen Zusatz-Apps | `addons` |
| BYD mit eigenständigem DiPlay | `diplay` |
| DiPlay mit aktiver CarPlay-Sitzung | `diplay-carplay` |
| NØVA OS ohne CarPlay | `nova` |
| NØVA OS mit CarPlay | `nova-carplay` |
| NØVA OS mit aktiver Automation Engine | `nova-auto` |
| NØVA OS im Standby (Wiederaufwachen) | `nova-wake` |

**Gemessen:** CPU je Kern und je Prozess, RAM (PSS), PSI-Speicherdruck, GPU-Auslastung (`kgsl`), Frame-Zeiten (`dumpsys gfxinfo`), Temperaturen und Takt, Prozessliste, Wake Locks. In NØVA zusätzlich: Startzeiten, Phasen des CarPlay-Verbindungsaufbaus, Audio-Latenz (Zeitstempel im Stream), Hey-BYD-Reaktionszeit (Keycode 327 → Sprachdienst aktiv, aus `logcat`).
**Regel:** Jede Messung dreimal, Fahrzeug im Stand (P), Klima gleich eingestellt, Innenraum möglichst gleich temperiert.

Originale BYD-Systemdienste werden für Messungen **nicht** beendet oder deaktiviert.

---

## 10. Automation-Engine-Konzept (Fragen 18, 19)

### 10.1 Datenmodell

```json
{
  "id": "winterstart",
  "name": "Winterstart",
  "icon": "snowflake",
  "enabled": true,
  "priority": 50,
  "triggers": [{ "type": "vehicle.power", "to": "ON" }],
  "conditions": { "all": [{ "signal": "temp.outside", "op": "<=", "value": 0 }] },
  "actions": [
    { "type": "seat.heat", "seat": "driver", "level": 3 },
    { "type": "wheel.heat", "on": true },
    { "type": "climate.target", "zone": "driver", "celsius": 23 },
    { "type": "wait", "minutes": 10 },
    { "type": "seat.heat", "seat": "driver", "level": 1, "onlyIfUnchangedSinceStart": true }
  ],
  "else": [],
  "limits": { "maxRunsPerHour": 2, "cooldownMinutes": 30 }
}
```

- Bedingungen mit `all` (UND), `any` (ODER) und Verschachtelung.
- Auslöser: Fahrzeugereignisse, Schwellwerte mit Hysterese (z. B. „Außentemperatur unter 0 °C“ löst erst nach Rückkehr über 1 °C erneut aus), Uhrzeit, Wochentag, Sonnenauf-/-untergang (lokal berechnet, NOAA-Algorithmus, Standort aus letzter Fahrzeugposition oder manuell), CarPlay-Ereignisse, Profilwechsel, manueller Schnellzugriff.
- Geofencing nur, wenn das Fahrzeug GPS liefert (DiPlay nutzt bereits einen Standortprovider).

### 10.2 Ausführung mit minimaler CPU-Last (Frage 19)

- Die Engine **kompiliert** alle aktiven Automationen beim Laden in eine Abonnementliste: Welche Signale werden überhaupt gebraucht? Nur diese abonniert die Bridge.
- Kein Takt, keine Schleife. Die Engine schläft, bis ein Ereignis eintrifft.
- Zeitauslöser: ein einziger Timer auf den nächsten fälligen Zeitpunkt (nicht ein Timer pro Automation).
- Verzögerungen (`wait`) werden als Zustand gespeichert. Endet die Fahrt vorher, verfällt der Rest (konfigurierbar).
- Die Engine ist reines Kotlin ohne Android-Abhängigkeiten → vollständig mit Unit-Tests und Simulation prüfbar.

### 10.3 Schutzmechanismen

| Schutz | Umsetzung |
|---|---|
| Endlosschleifen | statische Analyse (Aktion von A ist Auslöser von B ist Auslöser von A) beim Speichern + Laufzeitgrenze für Kettentiefe (max. 3) |
| Wiederholte Ausführung | `maxRunsPerHour`, `cooldownMinutes`, Hysterese |
| Konflikte | Warnung im Editor, wenn zwei Automationen denselben Aktor beim selben Ereignis unterschiedlich setzen; zur Laufzeit gewinnt höhere Priorität |
| Fehlende Voraussetzungen | Aktion wird nicht ausgeführt, Grund protokolliert (z. B. „Außentemperatur veraltet“) |
| Ungültige Sensorwerte | Bedingungen mit Werten der Qualität `STALE`/`INVALID` gelten als **nicht erfüllt** |
| Ergebnisprüfung | Readback nach jeder Aktion; Abweichung → Fehlerprotokoll |
| Bearbeitung | komplexes Bearbeiten nur bei Geschwindigkeit 0 / Fahrstufe P |

### 10.4 Vorrang manueller Bedienung

- Die Bridge merkt sich zu jedem Aktor, **wer** ihn zuletzt gesetzt hat (Automation-ID, Zeit, Wert).
- Meldet das Fahrzeug eine Änderung, die nicht von NØVA stammt, gilt sie als **manuell**. Der Aktor ist dann für Automationen gesperrt – Standard: bis zum nächsten Fahrzeugstart, einstellbar.
- Beispiel Winterstart: Schaltest du die Sitzheizung nach 3 Minuten aus, wird die Reduzierung auf Stufe 1 nach 10 Minuten übersprungen (`onlyIfUnchangedSinceStart`).

### 10.5 Visueller Editor (Frage 18)

**Ja, umsetzbar.** Blockbasierter Editor im Stil von Apple Kurzbefehle: vertikale Liste aus Karten (Wenn → Und → Dann → Warten → Sonst), jede Karte mit Icon und Klartext. Nicht verfügbare Fahrzeugfunktionen erscheinen ausgegraut mit Begründung. Dazu Vorlagen (deine 8 Beispiele), Import/Export (JSON), Testmodus (Bedingungen live auswerten, keine Aktionen ausführen), Simulationsmodus (gegen simulierte Fahrzeugdaten), Ausführungsverlauf und Fehlerprotokoll.

### 10.6 Bewertung deiner acht Beispiele

| Beispiel | Bewertung | Einschränkung |
|---|---|---|
| 1 Winterstart | **wahrscheinlich** | Lenkradheizung experimentell; Sitzheizungskanal ermitteln |
| 2 Schiebedach | **wahrscheinlich** | Regenbedingung entfällt mangels Sensor (bzw. experimentell) |
| 3 Sommerstart | **wahrscheinlich** | Sitzbelüftung nur, wenn verbaut |
| 4 Regenmodus | **experimentell** | kein verlässlicher Regensensor belegt |
| 5 Persönlicher Start | **wahrscheinlich** | Ambiente-Farbe experimentell, Helligkeit wahrscheinlich |
| 6 Nachtfahrt | **wahrscheinlich** | Lichtsensor belegt; Display-Helligkeit nur Android-seitig |
| 7 Fahrzeug verlassen | **experimentell** | App wird beim Ausschalten beendet; „Schiebedach schließen“ muss vor dem Prozessende laufen, Zeitfenster ungewiss |
| 8 Scheibenbeschlag | **aktuell nicht umsetzbar** als Sensor-Auslöser (kein Feuchtesensor); als manueller Schnellzugriff „Frontscheibe frei“ **wahrscheinlich** |

---

## 11. Launcher und Autostart (Frage 14)

**Launcher setzen** **[belegt]** (DiPlay `docs/LAUNCHER_INTEGRATION.md`):

```powershell
adb shell cmd package set-home-activity app.nova.os/.home.HomeActivity
```

**Zurück zum BYD-Launcher:**

```powershell
adb shell cmd package set-home-activity com.android.launcher3/.home.MainActivity
```

**Bekannte Hürden und Gegenmaßnahmen:**

| Hürde | Gegenmaßnahme |
|---|---|
| Map-Taste springt immer zum BYD-Home | hinnehmen; NØVA-Schnellwechsel über Dock und Lenkradtaste |
| DiLink setzt beim Aufwachen den Standard-Launcher zurück | beim Aufwachen prüfen und per lokaler ADB-Shell erneut setzen (wie Cannarocks/Kinex) |
| `BOOT_COMPLETED` blockiert | Eintrag in BYD-Autostart-Verwaltung (Anleitung im Einrichtungsassistenten), `appops`/`deviceidle` per ADB |
| Force-stop im Standby (DiLink 5 belegt, DiLink 3 offen) | `NotificationListenerService` als Wiederbelebungsanker; Wirkung auf DiLink 3 testen |
| BYD-Dialog „load the car now?“ beim Ausschalten | beim Aufwachen eine unsichtbare Aktivität statt der Home-Activity starten |
| Rückfahrkamera wird überdeckt (Kinex 0.4.5, DiPlay #643/#817) | während Rückwärtsgang keine Activity-Starts, keine Overlays; Fenstergröße nicht anpassen |
| Accessibility-Dienst startet nach Prozess-Kill nicht neu (#1355) | Watchdog im Foreground Service prüft und reaktiviert per ADB |
| Widgets ohne Bind-Dialog | NØVA braucht keine fremden Widgets; falls doch: `appwidget grantbind` |

**Sicherer Weg zurück:** Einstellungen → „Original-BYD-Launcher verwenden“ (setzt Home per ADB zurück und deaktiviert NØVA-Autostart). Zusätzlich dokumentierter ADB-Befehl (oben) und **Safe Mode**: Stürzt NØVA Home dreimal innerhalb von 5 Minuten ab, setzt der Watchdog automatisch den BYD-Launcher.

---

## 12. NØVA Cluster (Frage 23)

**Machbar – mit klarer Besitzregel.** Eigene Cluster-Designs nutzen denselben Weg wie DiPlay: `AutoContainer`-Modus setzen, dann ein Fenster auf `fission_bg_xdjaVirtualSurface`. **[belegt]** (SharkLab `docs/BYD-CONTAINER.md`; Vektra läuft laut Forum auf einem SEAL U DM-i **[Community]**)

**Konfliktgefahr:** DiPlay setzt den Modus alle 30 s neu, SharkLab alle 60 s; zwei Besitzer „kämpfen“ um das Panel. **[belegt]**

**Lösung: ein Cluster-Arbiter in NØVA**
1. Original-BYD-Anzeige hat bei Fehlern immer Vorrang → Modus 18.
2. CarPlay-Navigation (wenn aktiv und gewählt) ist Besitzer; eigene Designs werden entfernt, kein Befehl 45/18 wird gesendet.
3. Eigenes Design nur, wenn ausgewählt und keine CarPlay-Karte aktiv.
4. Wechsel: altes Fenster entfernen → Moduswechsel → 1,2 s warten → neues Fenster.
5. Beim Ausschalten: Fenster verstecken, dann 46 → 18 → 0 (sonst erscheint der Tür-Alarm nicht korrekt).

**Sicherheitsprüfung vor Freigabe:** Mit jedem Design wird am Fahrzeug geprüft, ob Tempo, Gang, Warnleuchten und Assistenzanzeigen sichtbar bleiben. Befehl 45 (BYD-Widgets ausblenden) wird **nicht** verwendet, weil er Akku, Reichweite und ADAS-Anzeigen ausblendet.

**Ressourcen:** Das Cluster-Modul ist ein eigenes Feature-Modul, wird nur bei Aktivierung geladen und startet ohne Auswahl keinen Code.

---

## 13. NØVA Pet – Dog Mode

**Ehrliche Einschätzung: In der gewünschten Form aktuell nicht umsetzbar.** Die Vorgabe „sicheren Zustand nur bei verifizierter Klimatisierung melden“ scheitert an der fehlenden Innenraum-Isttemperatur. **[belegt]**

**Was belegt ist:**
- Klima-Fernsteuerung mit Timer: `setAcRemoteCtrlTime(1..5)` = 10–30 Minuten (Dolphin). **[belegt]** Ein längerer Betrieb bei verriegeltem Fahrzeug ist nicht nachgewiesen.
- Pet-Mode-Apps (Dolphin, Open-DiKey) halten den Bildschirm an und den Prozess per Foreground Service wach. **[belegt]**
- Beim DM-i kann der Motor zur Akkuladung starten; der Energiemodus (EV/HEV, `BYDAutoEnergyDevice`) und der Motorzustand sind lesbar. Unter welchen Bedingungen der Motor im Stand anspringt, ist nicht dokumentiert. **[belegt]/[offen]**

**Weg zu einer verantwortbaren Version:**
1. **Externer, unabhängiger Temperatursensor** (BLE-Thermometer im Innenraum). NØVA liest ihn lokal per Bluetooth-Advertisement. Damit gibt es eine echte Messung.
2. **Unabhängige Überwachung außerhalb der Head-Unit:** Derselbe BLE-Sensor kann zusätzlich von einem eigenen Gerät (z. B. deinem Home-Assistant-Server über Smartphone-Bridge oder ein ESP32 im Auto mit Mobilfunk) überwacht werden. Fällt die Head-Unit aus, alarmiert die unabhängige Kette.
3. Die Vollbildanzeige zeigt „Mir geht es gut“ **nur**, wenn: Klima meldet an, Sensorwert < 2 min alt und im Zielbereich, Akku über Schwelle, Timer nicht abgelaufen. Sonst neutraler Text ohne Entwarnung.
4. Bis zur Validierung bleibt der Modus als **„Experimentell – nicht für unbeaufsichtigte Tiere“** gekennzeichnet und verlangt bei jedem Start eine Bestätigung.

---

## 14. Sicherheitskonzept

| Prinzip | Umsetzung |
|---|---|
| Keine Firmware-Änderung | nur App-Installation; keine Systempartitionen, kein Root |
| Keine Deaktivierung von Systemdiensten | NØVA beendet oder deaktiviert keine BYD-Pakete |
| Sicherheitskritische Systeme tabu | Schreib-Allowlist nur Komfort; `sendCan` gesperrt; keine Antrieb-/Fahrwerk-/ADAS-FIDs |
| Originale Schutzmechanismen | bleiben im Steuergerät; NØVA ergänzt nur strengere Regeln |
| Lokales ADB | Schlüssel nur in NØVA-App-Daten; Shell-Befehle nur aus fester, geprüfter Befehlsliste (keine frei zusammengesetzten Strings) |
| Fehlerhafte Automationen | Validierung beim Speichern, Limits, Testmodus, globaler Not-Aus („Alle Automationen pausieren“) |
| Crash Recovery | Recovery-Journal (wie DiPlay für Cluster), Absturzzähler → Safe Mode (nur CarPlay, keine Automationen, BYD-Launcher) |
| Fehlerhafte Einstellungen | Versionierte Einstellungen, letzter funktionierender Stand wird bei Startfehler wiederhergestellt |
| Datenschutz | alles lokal; Diagnose-Export nur auf Nutzeraktion, mit Schwärzung von MAC, VIN, WLAN-Namen |
| Rückfahrkamera, Warnungen, Hey BYD | keine Overlays während R, keine Mikrofonbelegung ohne Siri/Telefonat |
| Demo-Modus | simulierte Fahrzeugdaten für Emulator und Tests |
| Deinstallation | Einstellungen → „NØVA entfernen“: BYD-Launcher setzen, Cluster auf 18, Accessibility austragen; danach normal deinstallieren |

---

## 15. Kompatibilitätsmatrix

Kategorien: **B** bestätigt umsetzbar · **W** wahrscheinlich · **E** experimentell · **R** besondere Rechte (lokales ADB) · **F** firmwareabhängig · **H** hardware-/ausstattungsabhängig · **N** aktuell nicht umsetzbar

| Funktion | Kategorie | Anmerkung |
|---|---|---|
| Wireless CarPlay (DiPlay-Engine) | **B** auf deinem Fahrzeug (mit DiPlay-Release) · **W** für NØVA-Build | NØVA braucht eigene MFi-Quelle |
| Wired CarPlay | **W** | USB-Host am SEAL U prüfen |
| Cluster-Navigation Vollbild | **B** (DiPlay) · **R, F** | lokales ADB, AutoContainer |
| Navigation bleibt bei NØVA Home | **W** | testen |
| Automatische Wiederverbindung | **W** | Lücke nach Standby schließen |
| Mehrere iPhones, bevorzugtes iPhone | **W** | |
| Hardware-Decoding | **B** | |
| Siri, Mikrofon | **W** | Langdruck Sprachtaste |
| Lenkradtasten | **W, R** | Accessibility per ADB |
| Audio-Fokus sauber | **E, F** | #1229 |
| Einstellbare Auflösung/Bildrate | **B** | DiPlay-Optionen |
| Verbindungsdiagnose | **W** | |
| Launcher-Ersatz | **W, F, R** | Rücksetzen beim Aufwachen |
| Autostart | **E, F, R** | Autostart-Verwaltung + Wake-Anker |
| Rückkehr aus Standby | **E, F** | |
| Fahrzeugdaten lesen (SoC, Tank, Reichweite, Laden, Außentemp., Tempo, Gang, Türen) | **W** | FIDs verifizieren |
| Innenraum-Isttemperatur | **N** | nur mit externem Sensor |
| Regensensor | **E** | |
| Lichtsensor | **W** | |
| Klima an/aus, Zieltemp., Umluft, Defrost | **W, R** | |
| Gebläse, Luftverteilung | **E/W, R** | FID modellabhängig |
| Sitzheizung | **W, R, F** | Kanal ermitteln |
| Sitzbelüftung | **W, R, H** | falls verbaut |
| Lenkradheizung | **E, R, H** | unvalidiert |
| Schiebedach, Rollo | **W, R, H** | |
| Ambiente-Helligkeit | **W, R** | |
| Ambiente-Farbe | **E, R** | |
| Fahrzeug-Displayhelligkeit | **E** | nur Android-Helligkeit sicher |
| Medienlautstärke | **B** | |
| Light/Dark Mode NØVA | **B** | |
| Automation Engine + Editor | **W** | |
| Profile | **W** | |
| Energy: Verbrauch, Laden, Fahrten, CSV | **W** | Aufzeichnung ereignisbasiert |
| Ladekosten | **W** | Strompreis manuell |
| Dog Mode wie spezifiziert | **N** | |
| Dog Mode mit externem Sensor | **E, H** | |
| Smartphone-Benachrichtigung ohne Cloud | **E** | nur über eigenen Server/HA |
| Cluster-Designs | **E, R, F** | Arbiter |
| Rotation horizontal/vertikal | **W** | Layouts für beide Ausrichtungen |
| Diagnosezentrum | **W** | |
| Fahrzeugrendering | **B** | vorgerenderte Bilder |

---

## 16. Risiken und technische Grenzen (Frage 29)

| # | Risiko | Wahrscheinlichkeit | Wirkung | Gegenmaßnahme |
|---|---|---|---|---|
| R1 | Keine legale MFi-Quelle beschaffbar oder CH341 am SEAL U nicht nutzbar | mittel | **CarPlay in NØVA blockiert** | früh testen; Übergang mit separater DiPlay-App |
| R2 | BYD-OTA sperrt lokales ADB oder Sideloading | mittel | Cluster, Schreibzugriffe, Autostart fallen weg | OTA-Updates bewusst verzögern; NØVA degradiert sauber (Lesen bleibt) |
| R3 | iOS-Update ändert CarPlay-Protokoll | mittel | Verbindung bricht | DiPlay-Upstream verfolgen |
| R4 | Autostart nach Standby unzuverlässig | hoch | Nutzer muss NØVA manuell öffnen | Wake-Anker, Watchdog, Messung je Firmware |
| R5 | FIDs auf SEAL U abweichend | mittel | einzelne Funktionen fehlen | Fähigkeitserkennung, Freischaltassistent |
| R6 | RAM ~3,5 GB | hoch | lmkd-Druck | strikte Budgets, UI-Prozess verwerfbar |
| R7 | Cluster-Modus verdeckt Warnanzeigen | niedrig–mittel | Sicherheitsrisiko | Prüfung am Fahrzeug, Modus 17 als Fallback |
| R8 | DiPlay-Upstream stellt Entwicklung ein | niedrig | Wartung bleibt an dir hängen | sauberer Fork, eigene Tests |
| R9 | GPL/AGPL bei Weitergabe | sicher, falls weitergegeben | Quellcode-Pflicht | GPL-3.0-Repository von Anfang an |
| R10 | Garantie/Haftung bei Schreibzugriffen aufs Fahrzeug | niedrig | Streit mit Händler | nur Komfort-Allowlist, Protokoll aller Schreibvorgänge |

---

## 17. Entwicklungsroadmap

| Phase | Inhalt | Abschlusskriterium |
|---|---|---|
| **0 Research** (diese Analyse) | Recherche, Diagnoseskript | Diagnosedaten vom Fahrzeug liegen vor; MFi-Entscheidung getroffen |
| **1 Foundation** | Fork, Modulstruktur, CI, `nova-core`, `nova-design` (Tokens, Komponenten), Bridge mit Simulator, Demo-Modus, Benchmark-App (Views vs. Compose) | APK startet im Emulator und im Fahrzeug im Demo-Modus; Benchmark-Entscheidung dokumentiert |
| **2a CarPlay extern** | NØVA Home startet bestehende DiPlay-App per Intent, Rückweg per Dock | Alltagstest 1 Woche ohne Regression |
| **2b CarPlay intern** | DiPlay-Engine im NØVA-Build mit CH341-MFi, Cluster, Siri, Tasten, Reconnect nach Standby | Fahrzeug-Checkliste vollständig grün, Messwerte ≥ eigenständiges DiPlay |
| **3 Home** | Launcher, Dock, Fahrzeugbild, Light/Dark, Rotation, Wechsel ≤ 500 ms | Zielwerte aus 9.3 gemessen erreicht |
| **4 Vehicle** | Lesesignale, Freischaltassistent, Climate-Bereich | Fähigkeitsmatrix für SEAL U vollständig |
| **5 Automations & Profiles** | Engine, Editor, Vorlagen, Verlauf, Simulation | alle Vorlagen im Simulator grün; 2 Wochen Alltag ohne Fehlausführung |
| **6 Pet & Energy** | Energy-Recorder, CSV; Dog Mode nur mit externem Sensor | Energy: Daten konsistent mit BYD-Anzeige; Dog Mode bleibt experimentell |
| **7 Cluster** | Arbiter, 2–3 Designs | Sicherheitsprüfung Anzeigen bestanden |
| **8 Optimierung & Release** | Profiling, Startzeit, Doku, Versionierung | Release 1.0 |

---

## 18. Antworten auf deine 35 Fragen (Kurzfassung)

1. **Grundsätzlich entwickelbar?** Ja, mit den Vorbedingungen V1–V3 (Kapitel 1).
2. **Leistungsgrenzen:** Kapitel 2.8.
3. **Effizienteste Architektur:** Fork mit zwei Prozessen, ereignisbasierte Bridge (Kapitel 8).
4. **UI mit geringster Last:** native Views; Compose nur für selten genutzte Bildschirme nach Benchmark (Kapitel 7).
5. **Realistisch auf DiLink 3:** siehe Matrix (Kapitel 15).
6. **ADB/Root/Rechte:** Root nirgends nötig. Lokales ADB nötig für Cluster-Modi, Fahrzeug-Schreibzugriffe, Launcher-Rücksetzung, Accessibility-Aktivierung, Autostart-Reparatur. Lesen geht ohne.
7. **Rechtmäßig integrierbar:** DiPlay/xcertplay (GPL-3.0, ohne AGPL-Datei und PolyForm-Icons), MIT-Projekte (Open-DiKey, SharkLab, dicar2, SongDesk). Fakten aus BYDMate/BYD-dev/Dolphin, aber kein Code (Kapitel 4.3).
8. **DiPlay als interne Engine?** Ja, `:shared` + Teile von `:common`.
9. **Fork oder neu?** Fork (Kapitel 5.2).
10. **Cluster-Navigation erhalten:** unveränderte Übernahme der AutoContainer-/Presentation-Kette, gleiche Einstellungen (5.4).
11. **Navigation bei offenem NØVA Home:** wahrscheinlich ja, testen (5.4).
12. **Authentifizierung rechtlich sauber:** eigener MFi-Chip über CH341; keine extrahierte Identität (5.1).
13. **Verbindungszeit:** Hotspot-Modus, Standby-Reconnect, Phasenmessung (5.6).
14. **Autostart/Launcher:** Kapitel 11.
15. **Lesbare Fahrzeugdaten:** Kapitel 6.2.
16. **Steuerbare Komfortfunktionen:** Kapitel 6.3.
17. **Schiebedach, Sitz-/Lenkradheizung, Ambiente, Klima per Automation:** Schiebedach, Klima, Ambiente-Helligkeit wahrscheinlich; Sitzheizung wahrscheinlich nach Kanalprüfung; Lenkradheizung und Ambiente-Farbe experimentell.
18. **Visueller Editor:** ja (10.5).
19. **Ereignisbasierte Engine mit minimaler Last:** 10.2.
20. **Besser als mehrere Apps:** 8.3.
21. **Hey BYD:** Ursachen und Maßnahmen 3.3; Wirkung nur messbar.
22. **Home ohne Rendering während CarPlay:** ja (8.4).
23. **Cluster-Designs ohne DiPlay-Beeinträchtigung:** ja, mit Arbiter (12).
24. **Benötigte Fahrzeuginformationen:** Kapitel 19.
25. **Read-only-ADB-Skript:** ja, `tools/diagnostics/nova-diag.sh`.
26. **Sprachen, Bibliotheken:** Kapitel 7.
27. **Außerhalb des Fahrzeugs entwickelbar:** Automation Engine, Editor, Design-System, Home-UI, Energy-Auswertung, Bridge gegen Simulator, Settings, Diagnose-UI – alles im Emulator (API 29) und per Unit-Tests. **Nur im Fahrzeug:** CarPlay mit MFi-Hardware, Cluster, echte FIDs, Autostart/Standby, Leistungsmessung, Hey BYD.
28. **APK selbst erstellen, kompilieren, testen?** Ja, ich kann das Projekt anlegen, bauen (Gradle), Unit- und Emulator-Tests ausführen und ein APK bereitstellen. **Auf diesem Windows-PC fehlen dafür derzeit JDK, Android SDK und adb** – sie müssen einmalig installiert werden (oder wir arbeiten auf dem MacBook). Installieren und Testen im Fahrzeug machst du per ADB; ich liefere Skripte und Checklisten.
29. **Risiken:** Kapitel 16.
30. **Weitere Projekte:** LIVI (GPL-3.0, CarPlay mit I²C-Chip/Dongle), SongDesk (Launcher Song PLUS DM-i), byd-split-launcher, BYD-Assistant-NG, byd-cluster-nav, carlink (Dongle-Referenz), ch341-to-mfi-chip (Hardware).
31. **DiPlay-Updates übernehmen:** 5.3.
32. **Robust gegen BYD-Firmware-Updates:** Fahrzeugprofile als Daten, Fähigkeitserkennung je Firmware-Fingerprint, saubere Degradation (fehlende Funktion → ausgeblendet statt Absturz), OTA bewusst verzögern und nach jedem Update Diagnoseskript laufen lassen.
33. **Modular erweitern und warten:** 8.5.
34. **Anders oder zusätzlich:**
    - Externer BLE-Innenraumsensor (macht Dog Mode, Beschlag-Automation und Klima-Automationen erst verlässlich).
    - Fahrzeugprofile als JSON-Daten statt Code.
    - Phase 2a (DiPlay extern) vor 2b, damit du früh einen nutzbaren Launcher hast.
    - Freischaltassistent je Fahrzeugfunktion statt automatischer Schreibtests.
    - Optionale lokale Anbindung an deinen Home-Assistant-Server (nur ausgehend, nur wenn eingeschaltet) für Dog-Mode-Alarm und Ladeübersicht zu Hause.
35. **Bewusst weglassen:**
    - Echtzeit-Blur, Live-Wallpaper, 3D-Fahrzeugmodell, Daueranimationen.
    - Eigene Polling-Schleifen pro Modul.
    - Kartendarstellung im Home über einen dritten Decoder (erst nach Messung).
    - DiPlay-Website, Update-Worker, Android-Auto-Teil (DiAuto).
    - Befehl 45 (BYD-Widgets im Cluster ausblenden).
    - Automatisches Ausprobieren von Schreib-FIDs.
    - Dog Mode ohne unabhängigen Sensor.

---

## 19. Offene Fragen und benötigte Fahrzeugdiagnosen (Frage 24)

### 19.1 Fragen an dich

1. **Ausstattungslinie** (Boost, Comfort oder Design)? Hat dein SEAL U Lenkradheizung, Sitzbelüftung und ein **öffnendes** Panoramadach mit Rollo?
2. **DiPlay-Nutzung heute:** Version, Wireless oder Kabel, Fahrzeug-Hotspot oder Wi-Fi Direct, Cluster im Vollbild (16) oder halb (17)? Startet DiPlay heute automatisch nach dem Einsteigen?
3. **Welche Zusatz-Apps** laufen heute (für den Benchmark „addons“)?
4. **MFi-Hardware:** Bist du bereit, eine CH341-MFi-Platine zu beschaffen bzw. zu bauen?
5. **Weitergabe:** Soll NØVA nur in deinem Auto laufen, oder irgendwann veröffentlicht werden (GPL-Pflichten)?
6. **Firmware-Version** und ob OTA-Updates automatisch installiert werden.
7. **Haupt-Entwicklungsrechner:** Windows-PC (JDK/SDK fehlen noch) oder MacBook?
8. **Fotos deines Fahrzeugs** und der **schwarz-weiße Designentwurf** (für Phase 1).

### 19.2 Diagnose am Fahrzeug

Ausführen mit `tools/diagnostics/nova-diag.sh` (Anleitung im Skriptkopf). Damit werden u. a. geklärt:

| Frage | Datei im Ergebnisordner |
|---|---|
| SoC, RAM, Kernel, Android-Build, Firmware | `00-kurzueberblick.txt`, `01-system.txt`, `02-hardware.txt` |
| PSI/lmkd-Konfiguration, zRAM | `02-hardware.txt` |
| Video-Codecs und Leistungsdaten | `03-codecs.txt` |
| Displays, Auflösungen, Cluster-Panel, `fission`/`AutoContainer`, Freigabeliste | `04-display.txt` |
| BYD-Dienste, `autoservice`, Schutzlevel der `BYDAUTO_*`-Rechte, Framework-JARs | `05-packages.txt` |
| Launcher, Autostart-Verwaltung, Accessibility, Background-AppOps | `05-packages.txt` |
| Audio-Fokus, Sprachassistent-Pakete | `05-packages.txt`, `06-audio.txt` |
| WLAN-/BT-Treiber, Hotspot, Wi-Fi Direct | `07-connectivity.txt` |
| Prozesse, RAM je Prozess, Wake Locks, Alarme | `08-runtime.txt` |
| Last und Temperatur über Zeit | `12-sample.txt` (mit `--sample`) |

**Empfohlene Läufe (Fahrzeug in P, Infotainment wach):**

```powershell
./nova-diag.sh --label stock --sample 180
```

```powershell
./nova-diag.sh --label diplay-carplay --sample 180 --deep --logs
```

Den ersten Lauf möglichst mit wenigen aktiven Zusatz-Apps, den zweiten mit laufender CarPlay-Sitzung und Navigation auf dem Fahrerdisplay.

---

## 20. Konkrete nächste Schritte

1. **adb installieren** (Windows) und Diagnoseskript zweimal laufen lassen (19.2); Ergebnisordner nach `NØVA OS/diagnostics-results/` legen.
   ```powershell
   winget install Google.PlatformTools
   ```
2. **Fragen aus 19.1 beantworten**, Fotos und Designentwurf in `NØVA OS/assets-input/` ablegen.
3. **MFi-Entscheidung** treffen; bei „ja“ Platine beschaffen (Lieferzeit einplanen).
4. Ich werte die Diagnosedaten aus und aktualisiere diese Analyse (Hardwaretabelle, Matrix, RAM-Budget).
5. **Phase 1 starten:** DiPlay-Fork auf GitHub anlegen, Toolchain einrichten (JDK 25, Android SDK, NDK 28.2), Modulstruktur, CI, Design-Tokens, Bridge-Simulator, Benchmark Views vs. Compose.

---

## 21. Quellen

**CarPlay / DiPlay**
- DiPlay: https://github.com/shihabal3amri/DiPlay – `README.md`, `SECURITY.md`, `docs/BUILD.md`, `docs/THIRD_PARTY_NOTICES.md`, `docs/BYD_NAVIGATION.md`, `docs/COMPATIBILITY.md`, `docs/SMOOTH_WIRELESS.md`, `docs/LAUNCHER_INTEGRATION.md`, `docs/RELEASE-NOTES-0.2.22.md`; Commit `bf1238ee49` (30.11.2026); Issues #205, #395, #423, #643, #817, #870, #888, #1229, #1246, #1355, #1389, #1391
- xcertplay: https://github.com/shilapi/xcertplay
- CH341-MFi-Platine: https://github.com/shilapi/ch341-to-mfi-chip
- LIVI: https://github.com/f-io/LIVI
- carlink (Dongle): https://github.com/lvalen91/carlink · node-CarPlay: https://github.com/rhysmorgan134/node-CarPlay
- Apple Platform Security: https://support.apple.com/guide/security/sec70a4f377d/web · MFi-FAQ: https://mfi.apple.com/en/faqs · https://developer.apple.com/carplay/

**BYD-Plattform**
- byd-dolphin-hacking (DiLink 3, QCM6125): https://github.com/wheregoes/byd-dolphin-hacking
- BYDMate (`WriteAllowlist.kt`): https://github.com/AndyShaman/BYDMate
- BYD-dev: https://github.com/ID-VerNe/BYD-dev
- Open-DiKey (`autostart.md`, `BydSeatController.kt`): https://github.com/sp-hy/Open-DiKey
- byd-cluster-dashboard (`docs/BYD-CONTAINER.md`, `docs/AGENT-IMPLEMENTATION-GUIDE.md`): https://github.com/JErazo7/byd-cluster-dashboard
- DiAuto: https://github.com/shihabal3amri/DiAuto · Kinex: https://github.com/lexwah/kinex-dist, https://kinex.lexwah.com/ · Vektra: https://byd.forum/topic/107-vektra-custom-instrument-cluster-for-byd-dilink-3/
- dicar2: https://github.com/tsix2019/dicar2 · Yoldaş: https://github.com/yoldas-io/yoldas · SongDesk: https://github.com/hanshengzhao/SongDesk
- MJ 2027: https://www.byd.com/de/presse/byd-seal-u-dm-i-modelljahr-2027

**Hardware / Android**
- Snapdragon 665 Product Brief: https://www.qualcomm.com/content/dam/qcomm-martech/dm-assets/documents/snapdragon_665_product_brief.pdf
- Quectel SC668S: https://www.quectel.com/product/lte-sc668s-smart-module-series · Thundercomm CM6125: https://thundercomm.com/product/cm6125-c6125-som
- Benchmarks: https://www.notebookcheck.net/Qualcomm-Snapdragon-665-SoC-Benchmarks-and-Specs.434046.0.html · https://www.raspberrypi.com/news/benchmarking-raspberry-pi-5/
- AOSP lmkd: https://source.android.com/docs/core/perf/lmkd · Multi-Display: https://source.android.com/docs/core/display/multi_display/activity-launch · Low-Latency Media: https://source.android.com/docs/core/media/low-latency-media
- Hintergrund-Starts: https://developer.android.com/guide/components/activities/background-starts · RoleManager: https://developer.android.com/reference/android/app/role/RoleManager
