# NØVA Fahrzeugprofile

Fahrzeugspezifika liegen als **Daten**, nicht als Code (Machbarkeitsanalyse 8.5). Eine neue
Firmware oder ein neues Modell = eine neue Profildatei, kein neuer Code. Die NØVA Bridge lädt
das zum `ro.build.fingerprint` passende Profil und blendet nicht vorhandene Funktionen aus.

## Dateiformat (`<modell>-<dilink>.json`)

```jsonc
{
  "id": "seal-u-dmi-dilink3",
  "displayName": "BYD SEAL U DM-i (EU) · DiLink 3.0",
  "matches": { "fingerprintContains": ["..."], "board": "..." },   // Erkennung
  "reads":   { "<signal.key>": { "device": 1000, "fid": 123, "type": "num|bool|enum",
                                  "min": 0, "max": 100, "verified": false, "source": "..." } },
  "writes":  { "<actuator>":   { "device": 1000, "fid": 123, "values": {...},
                                  "range": [1,5], "verified": false, "guard": "stationary",
                                  "source": "..." } }
}
```

Regeln:
- `verified: false` heißt: aus Fremdprojekten übernommen, **am SEAL U noch nicht bestätigt**.
  Nicht verifizierte Schreib-Funktionen erscheffen erst nach Freischaltung durch den
  Freischaltassistenten (Bridge, Abschnitt 6.4 der Analyse) in Automationen.
- `guard: "stationary"` = Aktion nur bei Geschwindigkeit 0 und Fahrstufe P.
- `source` verweist auf die Herkunft (Projekt/Datei), nie auf fremden Schlüsselinhalt.
- FIDs stammen aus BYDMate `WriteAllowlist.kt`, Open-DiKey und dem Dolphin-Repo und sind
  **modell-/firmwareabhängig**. Erst `nova-diag.sh` + Freischaltassistent machen sie belastbar.
