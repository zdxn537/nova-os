# NØVA Design – Designsystem (Tokens)

Stand 2026-12-15. Grundlage: Abschnitt 14 des Lastenhefts. Monochrom, minimalistisch,
Apple-inspiriert. Keine Neonfarben, keine Farbverläufe, kein Dauer-Blur (Android 10 hat kein
`RenderEffect` – Glaseffekte nur statisch vorgerendert).

Die Werte sind der verbindliche Token-Satz; die Kotlin-Umsetzung folgt im Android-Modul
`nova-design`, sobald der ASCII-Build steht. Platzhalter sind der schwarz-weiße Designentwurf
und die Fahrzeugfotos (noch zu liefern, `assets-input/`).

## Farbe

| Token | Dark (Standard) | Light |
|---|---|---|
| `bg/base` | `#000000` | `#FFFFFF` |
| `bg/raised` (Karte) | `#101012` | `#F4F4F5` |
| `bg/overlay` | `#1A1A1D` | `#EBEBED` |
| `line/subtle` | `#2A2A2E` | `#E2E2E5` |
| `text/primary` | `#FFFFFF` | `#0A0A0B` |
| `text/secondary` | `#A1A1A6` | `#6E6E73` |
| `text/tertiary` | `#6E6E73` | `#A1A1A6` |
| `accent` | `#FFFFFF` | `#0A0A0B` |
| `status/ok` | `#34C759` | `#248A3D` |
| `status/warn` | `#FF9F0A` | `#C76E00` |
| `status/alert` | `#FF453A` | `#D70015` |

Statusfarben nur funktional (Laden, Warnung, Fehler), nie dekorativ.

## Typografie

Systemnah, gut lesbar auf Armlänge. Schrift: Inter oder die System-Sans (Lizenz prüfen).

| Token | Größe/Zeile | Gewicht |
|---|---|---|
| `display` | 48 / 52 | 600 |
| `title` | 28 / 34 | 600 |
| `headline` | 20 / 26 | 600 |
| `body` | 16 / 22 | 400 |
| `label` | 14 / 18 | 500 |
| `caption` | 12 / 16 | 400 |

## Abstände (4-px-Raster)

`space/1=4 · 2=8 · 3=12 · 4=16 · 5=24 · 6=32 · 7=48 · 8=64`

## Radius / Elevation

`radius/sm=10 · md=16 · lg=24 · pill=999`. Elevation nur als dezente Füllung/Trennlinie, kein
Schlagschatten mit Dauer-Rendering.

## Icons

Vektor, einheitliche Strichstärke 1,5 px bei 24-px-Raster, monochrom (`text/primary`), Stil
nahe SF Symbols. Eigene Icons (DiPlay-HUD-Icons stehen unter PolyForm Noncommercial → nicht
verwenden).

## Bewegung

Nur reaktiv, nie dauerhaft. Dauer 150–250 ms (Premium bis 350 ms), nur Transform/Alpha
(GPU-günstig). Kurven: Standard `cubic-bezier(0.2, 0, 0, 1)`.

## Performance-Profile (Design-Seite)

- **Eco:** keine Animation, Vollfarbflächen statt Glas, statisches Fahrzeugbild kleiner Auflösung.
- **Balanced (Standard):** kurze Animationen, vorgerenderte Glas-Hintergründe.
- **Premium:** mehr Ebenen/Übergänge – nur wenn der Fahrzeug-Benchmark 99 % Frames < 16,6 ms zeigt.
