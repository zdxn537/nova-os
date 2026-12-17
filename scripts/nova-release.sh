#!/usr/bin/env bash
# NØVA OS – Release für das Online-Update veröffentlichen.
#
# Baut die signierte Release-APK von nova-app, schreibt SHA256SUMS.txt und legt ein
# GitHub-Release an. Die App im Auto findet es unter System → Software-Update.
#
# Voraussetzungen:
#   - nova-app/keystore.properties mit storeFile, storePassword, keyAlias, keyPassword
#     (gitignoriert; Schlüssel sicher aufbewahren – ohne ihn sind keine Updates möglich)
#   - gh angemeldet, Repository aus UpdateClient.REPOSITORY existiert
#   - versionName/versionCode in nova-app/build.gradle.kts erhöht
#
# Aufruf: scripts/nova-release.sh ["Release-Notizen"]
set -euo pipefail

cd "$(dirname "$0")/.."

repo=$(sed -n 's/.*const val REPOSITORY = "\(.*\)".*/\1/p' nova-app/src/main/java/app/nova/os/update/UpdateClient.kt)
version=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' nova-app/build.gradle.kts)
tag="v$version"
notes="${1:-NØVA OS $tag}"

[ -n "$repo" ] || { echo "Repository nicht gefunden (UpdateClient.REPOSITORY)." >&2; exit 1; }
[ -n "$version" ] || { echo "versionName nicht gefunden." >&2; exit 1; }
[ -f nova-app/keystore.properties ] || { echo "nova-app/keystore.properties fehlt – Release wäre unsigniert." >&2; exit 1; }
if gh release view "$tag" --repo "$repo" >/dev/null 2>&1; then
  echo "Release $tag gibt es schon. Erst versionName/versionCode erhöhen." >&2
  exit 1
fi

./gradlew :engine:test :nova-app:testDebugUnitTest :nova-app:assembleRelease -q

dist="build/nova-release/$tag"
rm -rf "$dist"
mkdir -p "$dist"
apk="nova-os-$tag.apk"
cp nova-app/build/outputs/apk/release/nova-app-release.apk "$dist/$apk"
(cd "$dist" && sha256sum "$apk" > SHA256SUMS.txt)

gh release create "$tag" "$dist/$apk" "$dist/SHA256SUMS.txt" \
  --repo "$repo" --title "NØVA OS $tag" --notes "$notes"

echo "Veröffentlicht: $tag ($repo)"
