#!/usr/bin/env bash
# =============================================================================
#  NØVA OS – Read-only Fahrzeugdiagnose (Phase 0)
#  Zielsystem: BYD DiLink 3.0 (Android 10 / API 29), z. B. SEAL U DM-i 2026 EU
#
#  WAS DAS SKRIPT TUT
#    Liest Hardware-, Firmware-, Display-, Audio-, Netzwerk-, Paket- und
#    Performance-Informationen per ADB aus und speichert sie lokal in einem
#    Ordner auf dem Rechner (nicht im Fahrzeug).
#
#  WAS DAS SKRIPT NIE TUT
#    - keine Einstellungen ändern (kein `settings put`, kein `setprop`)
#    - keine Pakete installieren, deinstallieren, aktivieren, deaktivieren
#    - keine Berechtigungen erteilen oder entziehen
#    - keine Prozesse beenden, keine Statistiken zurücksetzen
#      (kein `dumpsys ... reset`, kein `logcat -c`, kein `am force-stop`)
#    - keine Dateien auf das Fahrzeug schreiben (kein push, kein Schreiben in /data)
#    Alle Befehle sind lesend: getprop, cat, ls, dumpsys (ohne Aktions-Argumente),
#    pm list, service list, wm size/density (ohne Wert), top/ps (einmalig).
#
#  VORAUSSETZUNGEN
#    - Android Platform Tools (adb) auf dem Rechner
#      Windows: in Git Bash ausführen, macOS: Terminal
#    - USB-Debugging / Wireless-ADB im Fahrzeug aktiv und Rechner autorisiert
#    - Fahrzeug eingeschaltet (Infotainment wach), möglichst im Stillstand (P)
#
#  AUFRUF
#    ./nova-diag.sh                    Standardlauf (ca. 1–3 Minuten)
#    ./nova-diag.sh --sample 120       zusätzlich 120 s Lastprofil (top alle 5 s)
#    ./nova-diag.sh --logs             zusätzlich logcat-Abzug (nur lesen, -d)
#    ./nova-diag.sh --deep             zusätzlich dumpsys aller BYD-/Auto-Dienste
#    ./nova-diag.sh --no-redact        MAC-Adressen und 17-stellige IDs (VIN) NICHT schwärzen
#    ./nova-diag.sh --label carplay    Namenszusatz für Vergleichsläufe
#    ADB_SERIAL=192.168.1.50:5555 ./nova-diag.sh   bestimmtes Gerät wählen
#
#  BENCHMARK-VERGLEICH (Phase 0/1)
#    Dasselbe Skript mit --sample 180 und unterschiedlichem --label in diesen
#    Zuständen laufen lassen: stock, addons, diplay, diplay-carplay, (später) nova.
#
#  DATENSCHUTZ
#    Die Ausgabe kann WLAN-Namen, Bluetooth-Gerätenamen, installierte Apps und
#    Fahrzeugkennungen enthalten. Standardmäßig werden MAC-Adressen und
#    17-stellige Kennungen (VIN-Format) geschwärzt. Ausgabe nicht öffentlich teilen.
# =============================================================================

set -u

SAMPLE_SECONDS=0
WITH_LOGS=0
DEEP=0
REDACT=1
LABEL="baseline"

while [ $# -gt 0 ]; do
  case "$1" in
    --sample)    SAMPLE_SECONDS="${2:-0}"; shift 2 ;;
    --logs)      WITH_LOGS=1; shift ;;
    --deep)      DEEP=1; shift ;;
    --no-redact) REDACT=0; shift ;;
    --label)     LABEL="${2:-baseline}"; shift 2 ;;
    -h|--help)   sed -n '2,45p' "$0"; exit 0 ;;
    *) echo "Unbekannte Option: $1 (siehe --help)"; exit 2 ;;
  esac
done

command -v adb >/dev/null 2>&1 || { echo "adb nicht gefunden. Android Platform Tools installieren und in PATH aufnehmen."; exit 1; }

ADB=(adb)
[ -n "${ADB_SERIAL:-}" ] && ADB=(adb -s "$ADB_SERIAL")

STATE="$("${ADB[@]}" get-state 2>/dev/null || true)"
if [ "$STATE" != "device" ]; then
  echo "Kein autorisiertes Gerät verbunden (Status: '${STATE:-keins}')."
  echo "Prüfen: 'adb devices' – bei mehreren Geräten ADB_SERIAL setzen."
  exit 1
fi

TS="$(date +%Y%m%d-%H%M%S)"
OUT="nova-diag-${LABEL}-${TS}"
mkdir -p "$OUT"
LOG="$OUT/_ablauf.txt"
echo "NØVA Diagnose ${TS} label=${LABEL} redact=${REDACT}" > "$LOG"

redact() {
  if [ "$REDACT" -eq 1 ]; then
    sed -E \
      -e 's/([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}/XX:XX:XX:XX:XX:XX/g' \
      -e 's/(^|[^A-Za-z0-9])[A-HJ-NPR-Z0-9]{17}([^A-Za-z0-9]|$)/\1<17-ZEICHEN-ID>\2/g'
  else
    cat
  fi
}

# run <datei> <beschreibung> <shell-befehl>
# Führt einen lesenden Befehl auf dem Gerät aus und speichert die Ausgabe.
run() {
  local file="$1" desc="$2" cmd="$3"
  printf '  %-34s ' "$desc"
  {
    echo "### $desc"
    echo "### adb shell $cmd"
    echo
    "${ADB[@]}" shell "$cmd" 2>&1 | tr -d '\r'
  } | redact >> "$OUT/$file"
  echo >> "$OUT/$file"
  echo "ok"
  echo "$file :: $cmd" >> "$LOG"
}

echo "Ausgabe: $OUT"
echo

echo "[1/9] System und Firmware"
run 01-system.txt "Build-Properties"            "getprop"
run 01-system.txt "Kernel"                      "uname -a; cat /proc/version"
run 01-system.txt "Uptime / Bootzeit"           "cat /proc/uptime; getprop | grep -i -E 'boottime|boot_completed|bootanim'"
run 01-system.txt "SELinux-Modus"               "getenforce"
run 01-system.txt "Speicherbelegung Partitionen" "df -h"
run 01-system.txt "Einhängepunkte"              "cat /proc/mounts"

echo "[2/9] CPU, GPU, RAM, Thermik"
run 02-hardware.txt "CPU-Info"                  "cat /proc/cpuinfo"
run 02-hardware.txt "CPU-Frequenzen/Governor"   "for c in /sys/devices/system/cpu/cpu[0-9]*; do echo \"== \$c\"; cat \$c/cpufreq/cpuinfo_min_freq \$c/cpufreq/cpuinfo_max_freq \$c/cpufreq/scaling_cur_freq \$c/cpufreq/scaling_governor \$c/cpufreq/scaling_available_frequencies 2>/dev/null; done"
run 02-hardware.txt "CPU-Cluster/Topologie"     "cat /sys/devices/system/cpu/cpu*/topology/physical_package_id /sys/devices/system/cpu/possible /sys/devices/system/cpu/online 2>/dev/null"
run 02-hardware.txt "SoC-Kennung"               "cat /sys/devices/soc0/machine /sys/devices/soc0/soc_id /sys/devices/soc0/family /sys/devices/soc0/revision 2>/dev/null"
run 02-hardware.txt "GPU (Adreno sysfs)"        "cat /sys/class/kgsl/kgsl-3d0/gpu_model /sys/class/kgsl/kgsl-3d0/max_gpuclk /sys/class/kgsl/kgsl-3d0/gpuclk /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage /sys/class/kgsl/kgsl-3d0/devfreq/governor 2>/dev/null"
run 02-hardware.txt "GLES-Renderer"             "dumpsys SurfaceFlinger | grep -i -E 'GLES|OpenGL|EGL'"
run 02-hardware.txt "Vulkan/Features"           "pm list features | grep -i -E 'vulkan|opengles|automotive|wifi|bluetooth|usb|camera'"
run 02-hardware.txt "RAM"                       "cat /proc/meminfo"
run 02-hardware.txt "Speicherdruck (PSI)"       "cat /proc/pressure/memory /proc/pressure/cpu /proc/pressure/io 2>/dev/null || echo 'PSI nicht verfügbar'"
run 02-hardware.txt "Low Memory Killer"         "getprop | grep -i -E 'lmk|lowmem'; cat /sys/module/lowmemorykiller/parameters/minfree /sys/module/lowmemorykiller/parameters/adj 2>/dev/null"
run 02-hardware.txt "zRAM/Swap"                 "cat /proc/swaps; cat /sys/block/zram0/disksize /sys/block/zram0/comp_algorithm 2>/dev/null"
run 02-hardware.txt "Thermalzonen"              "for z in /sys/class/thermal/thermal_zone*; do echo \"\$(cat \$z/type 2>/dev/null) = \$(cat \$z/temp 2>/dev/null)\"; done"
run 02-hardware.txt "Thermal-Dienst"            "dumpsys thermalservice"

echo "[3/9] Video-Codecs (Hardware-Decoding)"
run 03-codecs.txt "Codec-Konfiguration"         "ls /vendor/etc/media_codecs*.xml /system/etc/media_codecs*.xml /odm/etc/media_codecs*.xml 2>/dev/null; for f in /vendor/etc/media_codecs*.xml /odm/etc/media_codecs*.xml; do echo \"===== \$f\"; cat \$f 2>/dev/null; done"
run 03-codecs.txt "Codec-Leistungsdaten"        "for f in /vendor/etc/media_codecs_performance*.xml; do echo \"===== \$f\"; cat \$f 2>/dev/null; done"
run 03-codecs.txt "Mediadienste"                "dumpsys media.player | head -200"

echo "[4/9] Displays und Fenster (Zentral- und Fahrerdisplay)"
run 04-display.txt "Display-Manager"            "dumpsys display"
run 04-display.txt "Fensterdisplays"            "dumpsys window displays"
run 04-display.txt "Auflösung/Dichte"           "wm size; wm density"
run 04-display.txt "SurfaceFlinger-Displays"    "dumpsys SurfaceFlinger --display-id 2>/dev/null; dumpsys SurfaceFlinger | grep -i -E 'Display|refresh|fps|HWC' | head -120"
run 04-display.txt "Activity-Stacks je Display" "dumpsys activity activities | grep -i -E 'Display #|displayId|mResumedActivity|Stack #|TaskRecord|ActivityRecord' | head -200"
run 04-display.txt "Eingabegeräte (Touch/Lenkrad)" "dumpsys input | head -400"
run 04-display.txt "Cluster: fission-Properties" "getprop | grep -i -E 'fission|container|cluster|xdja|cbox|instrument'"
run 04-display.txt "Cluster: AutoContainer-Dienst" "service list | grep -i -E 'AutoContainer|container|cluster|instrument'"
run 04-display.txt "Cluster: Container-Freigabeliste" "cat /system/etc/container_comm_cfg.json 2>/dev/null || echo 'nicht vorhanden/nicht lesbar'"
run 04-display.txt "Cluster: fission-Display"   "dumpsys display | grep -i -E 'fission|xdja|mDisplayId|DisplayDeviceInfo' | head -60"
run 04-display.txt "Cluster: Qt-OS-Dateien"     "ls -la /system/lib64/libBydCluster.so /system/etc/cluster* /vendor/etc/cluster* 2>/dev/null"

echo "[5/9] Pakete, Dienste, BYD-Schnittstellen"
run 05-packages.txt "Alle Pakete (Pfad, UID)"   "pm list packages -f -U"
run 05-packages.txt "Systempakete"              "pm list packages -s"
run 05-packages.txt "Deaktivierte Pakete"       "pm list packages -d"
run 05-packages.txt "Drittanbieter-Pakete"      "pm list packages -3 -f"
run 05-packages.txt "Shared Libraries"          "pm list libraries"
run 05-packages.txt "Framework-JARs"            "ls -la /system/framework /system/framework/arm64 2>/dev/null"
run 05-packages.txt "Priv-/System-Apps"         "ls /system/priv-app /system/app /vendor/app /product/app /product/priv-app 2>/dev/null"
run 05-packages.txt "Binder-Dienste"            "service list"
run 05-packages.txt "Berechtigungen (gruppiert)" "pm list permissions -g -f"
run 05-packages.txt "BYD-/Auto-Berechtigungen"  "pm list permissions -f | grep -i -E -B1 -A6 'byd|auto|vehicle|car'"
run 05-packages.txt "HOME-Launcher-Kandidaten"  "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
run 05-packages.txt "Aktueller HOME-Launcher"   "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME; cmd role get-role-holders android.app.role.HOME 2>/dev/null"
run 05-packages.txt "BOOT_COMPLETED-Empfänger"  "cmd package query-receivers --brief -a android.intent.action.BOOT_COMPLETED"
run 05-packages.txt "Autostart-Verwaltung BYD"  "pm list packages | grep -i -E 'appstart|startmanage|autostart'; dumpsys package com.byd.appstartmanagement | grep -i -E 'versionName|enabled' | head -5"
run 05-packages.txt "Barrierefreiheitsdienste"  "settings get secure enabled_accessibility_services; settings get secure accessibility_enabled"
run 05-packages.txt "Background-AppOps DiPlay"  "for p in \$(pm list packages | grep -i -E 'diplay|kinex' | cut -d: -f2); do echo \"== \$p\"; cmd appops get \$p 2>/dev/null | grep -i -E 'RUN_IN_BACKGROUND|RUN_ANY_IN_BACKGROUND|SYSTEM_ALERT_WINDOW|GET_USAGE_STATS'; done; dumpsys deviceidle whitelist"
run 05-packages.txt "Sprachassistent-Pakete"    "pm list packages | grep -i -E 'voice|speech|vui|assistant|iflytek|cerence|nuance|aispeech'"
run 05-packages.txt "Standard-Assistent"        "settings get secure assistant; settings get secure voice_interaction_service; settings get secure voice_recognition_service"
run 05-packages.txt "CarPlay-/Projektions-Apps"  "pm list packages | grep -i -E 'diplay|diauto|carplay|carlink|autokit|zlink|projection|kinex|vektra|bydmate'"
run 05-packages.txt "Details DiPlay/DiAuto"     "for p in \$(pm list packages | grep -i -E 'diplay|diauto|kinex|vektra|bydmate' | cut -d: -f2); do echo \"===== \$p\"; dumpsys package \$p | grep -i -E 'versionName|versionCode|targetSdk|minSdk|firstInstall|lastUpdate|permission|granted=|flags=|privateFlags|codePath|primaryCpuAbi' ; done"

echo "[6/9] Audio und Sprachsteuerung"
run 06-audio.txt "Audio-Dienst (Focus, Streams)" "dumpsys audio"
run 06-audio.txt "Audio-Policy"                 "dumpsys media.audio_policy | head -400"
run 06-audio.txt "Audio-Flinger"                "dumpsys media.audio_flinger | head -300"
run 06-audio.txt "Media-Sessions"               "dumpsys media_session"

echo "[7/9] Konnektivität (WLAN, Wi-Fi Direct, Bluetooth, USB)"
run 07-connectivity.txt "Netzwerkschnittstellen" "ls /sys/class/net; for n in /sys/class/net/*; do echo \"== \$n\"; cat \$n/operstate \$n/device/uevent 2>/dev/null; done"
run 07-connectivity.txt "WLAN-Treiber/Firmware"  "getprop | grep -i -E 'wifi|wlan|wcnss|cnss|bt\\.|bluetooth'; cat /proc/net/wireless 2>/dev/null"
run 07-connectivity.txt "WLAN-Dienst"            "dumpsys wifi | head -600"
run 07-connectivity.txt "Wi-Fi Direct"           "dumpsys wifip2p"
run 07-connectivity.txt "Hotspot/Tethering"      "dumpsys tethering 2>/dev/null; dumpsys connectivity | grep -i -E 'tether|softap|hotspot' | head -100"
run 07-connectivity.txt "Bluetooth"              "dumpsys bluetooth_manager | head -600"
run 07-connectivity.txt "USB"                    "dumpsys usb; ls /sys/class/udc 2>/dev/null; getprop | grep -i usb"

echo "[8/9] Laufzeit, Hintergrundlast, Wake Locks"
run 08-runtime.txt "Prozesse"                   "ps -A -o PID,PPID,USER,RSS,VSZ,PRI,NI,PCY,S,NAME"
run 08-runtime.txt "top (einmalig)"             "top -b -n 1 -m 60"
run 08-runtime.txt "CPU-Last (dumpsys)"         "dumpsys cpuinfo"
run 08-runtime.txt "Speicher je Prozess"        "dumpsys meminfo"
run 08-runtime.txt "Prozess-Statistik 3 h"      "dumpsys procstats --hours 3"
run 08-runtime.txt "LRU / oom_adj"              "dumpsys activity lru"
run 08-runtime.txt "Laufende Dienste"           "dumpsys activity services | grep -i -E 'ServiceRecord|app=|isForeground|createTime|lastActivity' | head -500"
run 08-runtime.txt "Power / Wake Locks"         "dumpsys power"
run 08-runtime.txt "Alarme"                     "dumpsys alarm | head -400"
run 08-runtime.txt "JobScheduler"               "dumpsys jobscheduler | head -400"
run 08-runtime.txt "Rendering-Statistik"        "dumpsys gfxinfo"
run 08-runtime.txt "Akku-/Energiestatistik"     "dumpsys batterystats --charged 2>/dev/null | head -300"

echo "[9/9] Systemeinstellungen (nur lesen)"
run 09-settings.txt "settings global"           "settings list global"
run 09-settings.txt "settings system"           "settings list system"
run 09-settings.txt "settings secure"           "settings list secure"
run 09-settings.txt "Entwickleroptionen/ADB"    "settings get global development_settings_enabled; settings get global adb_enabled; getprop service.adb.tcp.port; getprop persist.adb.tcp.port"

if [ "$DEEP" -eq 1 ]; then
  echo "[deep] dumpsys aller BYD-/Auto-Dienste"
  SVCS="$("${ADB[@]}" shell "service list" 2>/dev/null | tr -d '\r' | grep -i -E 'byd|auto|vehicle|car|instrument|cluster|hvac|ac_' | sed -E 's/^[0-9]+[[:space:]]+([^:]+):.*/\1/')"
  for s in $SVCS; do
    run 10-byd-services.txt "dumpsys $s" "dumpsys -t 15 $s"
  done
fi

if [ "$WITH_LOGS" -eq 1 ]; then
  echo "[logs] logcat-Abzug (Puffer wird NICHT gelöscht)"
  run 11-logcat.txt "logcat main/system/events" "logcat -d -b main -b system -b events -v threadtime -t 30000"
  run 11-logcat.txt "logcat crash"              "logcat -d -b crash -v threadtime"
fi

if [ "$SAMPLE_SECONDS" -gt 0 ] 2>/dev/null; then
  echo "[sample] Lastprofil über ${SAMPLE_SECONDS} s (alle 5 s)"
  N=$(( SAMPLE_SECONDS / 5 )); [ "$N" -lt 1 ] && N=1
  for i in $(seq 1 "$N"); do
    {
      echo "### t=$(( (i-1)*5 ))s  $(date +%H:%M:%S)"
      "${ADB[@]}" shell "cat /proc/loadavg; head -1 /proc/stat; grep -E 'MemAvailable|MemFree|Cached|SwapFree' /proc/meminfo; for z in /sys/class/thermal/thermal_zone*; do echo \"\$(cat \$z/type 2>/dev/null)=\$(cat \$z/temp 2>/dev/null)\"; done | grep -i -E 'cpu|gpu|tsens|soc|xo' | head -12; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq /sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq 2>/dev/null; cat /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage 2>/dev/null; top -b -n 1 -m 15" 2>&1 | tr -d '\r'
      echo
    } | redact >> "$OUT/12-sample.txt"
    printf '.'
    sleep 5
  done
  echo " ok"
fi

# Kurzüberblick für den schnellen Blick
{
  echo "NØVA OS Diagnose – Kurzüberblick (${TS}, label=${LABEL})"
  echo
  g() { "${ADB[@]}" shell "getprop $1" 2>/dev/null | tr -d '\r'; }
  echo "Hersteller/Modell : $(g ro.product.manufacturer) / $(g ro.product.model) / $(g ro.product.device)"
  echo "Plattform         : $(g ro.board.platform)  SoC: $(g ro.soc.model) $(g ro.soc.manufacturer)"
  echo "Android           : $(g ro.build.version.release) (API $(g ro.build.version.sdk)), Patch $(g ro.build.version.security_patch)"
  echo "Build             : $(g ro.build.display.id)"
  echo "Fingerprint       : $(g ro.build.fingerprint)"
  echo "Kernel            : $("${ADB[@]}" shell 'uname -r' 2>/dev/null | tr -d '\r')"
  echo "ABI               : $(g ro.product.cpu.abilist)"
  echo "RAM               : $("${ADB[@]}" shell 'grep MemTotal /proc/meminfo' 2>/dev/null | tr -d '\r')"
  echo "CPU max kHz       : $("${ADB[@]}" shell 'cat /sys/devices/system/cpu/cpu*/cpufreq/cpuinfo_max_freq 2>/dev/null | sort -u | tr "\n" " "' 2>/dev/null | tr -d '\r')"
  echo "GPU               : $("${ADB[@]}" shell 'cat /sys/class/kgsl/kgsl-3d0/gpu_model 2>/dev/null' | tr -d '\r')"
  echo "Displays          :"
  "${ADB[@]}" shell "dumpsys display | grep -E 'mDisplayId=|DisplayDeviceInfo\\{' | head -20" 2>/dev/null | tr -d '\r' | sed 's/^/    /'
} | redact > "$OUT/00-kurzueberblick.txt"

echo
echo "Fertig. Ergebnisse in: $OUT"
echo "Bitte den Ordner (oder ein ZIP davon) in den Projektordner legen:"
echo "  NØVA OS/diagnostics-results/"
