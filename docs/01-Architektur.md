# NØVA OS – Architekturübersicht

Stand 2026-12-15 (Phase 1 Beginn). Grundlage: `docs/00-Machbarkeitsanalyse.md`, Entscheidungen
in `docs/adr/`.

## Repository-Aufbau (lokaler DiPlay-Fork)

```
NØVA OS/                     Git-Repo, Fork von DiPlay (remote: upstream)
├── shared/  common/  mobile/  automotive/  samples/   ← DiPlay v0.2.22 (nicht verändern)
├── docs/                    ← NØVA-Dokumentation (Analyse, ADRs, dieses Dokument)
├── tools/diagnostics/       ← Read-only-ADB-Diagnoseskript
└── nova/                    ← NØVA-eigener Code (GPL-3.0)
    ├── engine/              ← Automation-Engine-Kern + Bridge-Schnittstelle (reines Kotlin/JVM)
    │   └── src/main/kotlin/app/nova/{automation,bridge}
    └── vehicle-profiles/    ← Fahrzeugprofile als Daten (JSON)
```

Später (Android-Module, sobald auf ASCII-Build eingerichtet):
```
    nova-app/        Hauptprozess: Host-Activity (CarPlay), Service, Recovery
    nova-app:ui/     verwerfbarer UI-Prozess: Home, Climate, Energy, Settings, Editor
    nova-design/     Design-Tokens, Komponenten, Icons
    nova-bridge-android/   BYD-autoservice-Anbindung (implementiert nova/engine Bridge-Interfaces)
```

## Schichten

```
        ┌───────────────────────── UI-Prozess (verwerfbar) ─────────────────────────┐
        │  NØVA Home · Climate · Energy · Settings · Automationseditor · Diagnostics │
        └───────────────▲───────────────────────────────────────────────────────────┘
                        │ AIDL/Messenger (kompakte Snapshots, keine Einzelereignisse)
   ┌────────────────────┴──────────────── Hauptprozess ──────────────────────────────┐
   │  CarPlay-Host (DiPlay-Engine :shared/:common)   Recovery-Watchdog                │
   │  NØVA Core EventBus (SharedFlow)                                                  │
   │  Automation-Engine  ──plant──▶  NØVA Bridge  ──service call autoservice──▶ Fahrzeug│
   │        ▲ Event + Snapshot              │ CapabilityMatrix (je Firmware)           │
   │        └───────── BYD-Listener / Cluster (AutoContainer via lokales ADB) ─────────┘
```

## Automation-Engine (`nova/engine`, getestet)

- `app.nova.automation`
  - `Signal.kt` – `SignalKey`, `SignalValue` (Num/Bool/Text/Enum), `Quality`
    (OK/STALE/INVALID/UNAVAILABLE), `SignalSnapshot`.
  - `Automation.kt` – `Trigger`, `Event`, `Condition` (Compare/All/Any/Not/Always),
    `ActionStep` (Vehicle/Wait/ActivateProfile), `Automation`, `Limits`.
  - `ConditionEvaluator.kt` – dreiwertige Auswertung (Kleene). **UNKNOWN feuert nie den
    DANN-Zweig** → keine Aktion auf veralteten/ungültigen Fahrzeugdaten.
  - `AutomationEngine.kt` – `onEvent(event, snapshot, now)` liefert deterministische
    `Decision`s (Fired/Skipped). Priorität, Konflikterkennung (höhere Priorität reserviert
    Aktor), Rate-Limit/Cooldown, manueller Vorrang. Statische Schleifenprüfung
    `hasTriggerActionCycle`.
  - `Support.kt` – `ManualOverrideRegistry`, `RunHistory`.
- `app.nova.bridge`
  - `Bridge.kt` – `VehicleSignalSource`, `VehicleActionSink`, `ActionResult`.
  - `SimulatedVehicle.kt` – Demo-/Test-Fahrzeug (Signale, Aktionen mit Readback, Ereignisse,
    manuelle Eingriffe).
  - `BridgeOrchestrator.kt` – verdrahtet Quelle→Engine→Senke; manueller Eingriff sperrt Aktor,
    `vehicle.power=ON` hebt Sperren auf (neue Fahrt).

Die Engine ist Android-frei und zu 100 % per JUnit prüfbar (21 Tests grün). Die reale Android-
Bridge implementiert später dieselben Interfaces gegen `autoservice`.

## Datenfluss einer Automation

`BYD-Listener/Zeit/CarPlay → Event → EventBus → Engine.onEvent(+Snapshot) → Decision →
Bridge führt Plan aus (Readback) → Ergebnis ins Protokoll`. Kein Polling-Takt; die Engine
abonniert über die Bridge nur die Signale, die aktive Automationen tatsächlich brauchen.
