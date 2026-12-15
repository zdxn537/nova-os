# ADR 0001 – Technische Grundlagenentscheidungen (Phase 1)

Status: akzeptiert · Datum: 2026-12-15

Kurzform der Architekturentscheidungen für NØVA OS. Details: `docs/00-Machbarkeitsanalyse.md`.

## E1 – Fork von DiPlay statt Neuentwicklung
DiPlay (GPL-3.0) liefert die komplette CarPlay-Engine inkl. Fahrerdisplay-Projektion. Eine
Neuimplementierung wäre Jahre an Reverse Engineering. NØVA ist ein lokaler Fork (`upstream`
= DiPlay), eigener Code liegt ausschließlich in eigenen Modulen; Upstream-Merges nur auf
Release-Tags. **Folge:** NØVA ist GPL-3.0 (bei Weitergabe). Läuft nur im eigenen Auto, keine
Weitergabe geplant → aktuell keine Lizenzpflichten.

## E2 – Zwei Prozesse
Hauptprozess (CarPlay-Engine, Bridge, Automation-Engine, Recovery) getrennt vom verwerfbaren
UI-Prozess (Home, Climate, Energy, Settings, Editor). Schützt CarPlay vor UI-Abstürzen und vor
dem Low Memory Killer. Endgültig per Benchmark bestätigen.

## E3 – CarPlay-Authentifizierung: beide Backends (pluggable)
Entscheidung des Nutzers am 2026-12-15. NØVA unterstützt beide DiPlay-`MfiTarget`:
`LOCAL` (Fremd-Identität, „wie DiPlay heute") und `USB_CH341` (eigener MFi-Chip). Start mit
`LOCAL`, Chip später per Konfiguration ohne Code-Änderung. **Hinweis:** `LOCAL` ist ein aus
fremder Firmware extrahierter privater Schlüssel (Grauzone, von Apple fernsperrbar); echte
eigene Authentifizierung nur mit Hardware-Chip. Keine fremde Identität wird mit NØVA gebündelt
oder weitergegeben; Schlüsseldateien liegen nur lokal unter `offline-mfi/` (gitignoriert).

## E4 – UI-Technologie: native Views als Standard
Native Kotlin-Views für Home/Dock/Cluster (geringste Last auf SD665); Compose nur für selten
genutzte Bildschirme, Entscheidung per Macrobenchmark auf dem Fahrzeug. Kein WebView, kein
Electron, kein Dauer-Blur (API 29 hat kein `RenderEffect`).

## E5 – Fahrzeugspezifika als Daten
FIDs, Kanäle, Wertebereiche je Modell/Firmware liegen in `nova/vehicle-profiles/*.json`, nicht
im Code. Nicht verifizierte Schreib-Funktionen erscheinen erst nach dem Freischaltassistenten.

## E6 – Automation-Engine rein und ereignisgesteuert
Der Engine-Kern (`nova/engine`) ist reines Kotlin ohne Android, dreiwertige Bedingungslogik
(UNKNOWN feuert nicht), Vorrang manueller Bedienung, Rate-Limits, Konflikterkennung. Dadurch
vollständig per JUnit testbar und ohne Fahrzeug entwickelbar.

## E7 – Build nur auf ASCII-Pfad (siehe ADR 0002)
Der Projektordner „NØVA OS" enthält `ø`. AGP und die Test-JVM scheitern an nicht-ASCII-Pfaden.
Gebaut wird in einem ASCII-Worktree; der Markenname des Ordners bleibt erhalten.
