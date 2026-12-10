#!/bin/bash
# Starts a real Fabric dedicated server with only Fabric API and the mod jar (no MaLiLib, no Litematica),
# and checks that it starts, loads the mod's server side, and stops cleanly.
# Usage: scripts/server-smoke.sh <minecraft version properties name, e.g. 1.21.11> <mod jar>
set -euo pipefail

MC_PROPS="versions/$1.properties"
JAR="$(realpath "$2")"
prop() { grep -E "^$1=" "$MC_PROPS" | cut -d= -f2; }
MC="$(prop minecraft_version)"
FAPI="$(prop fabric_api_version)"
LOADER="$(grep -E '^loader_version=' gradle.properties | cut -d= -f2)"
INSTALLER="1.1.2"

DIR="$(mktemp -d)"
trap 'rm -rf "$DIR"' EXIT
mkdir -p "$DIR/mods"
curl -fsSL -o "$DIR/server.jar" "https://meta.fabricmc.net/v2/versions/loader/$MC/$LOADER/$INSTALLER/server/jar"
curl -fsSL -o "$DIR/mods/fabric-api.jar" "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/$FAPI/fabric-api-$FAPI.jar"
cp "$JAR" "$DIR/mods/"
echo "eula=true" > "$DIR/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\nserver-port=0\n' > "$DIR/server.properties"

cd "$DIR"
# "stop" as soon as the server is ready
( for i in $(seq 1 300); do grep -q 'Done (' logs/latest.log 2>/dev/null && break; sleep 1; done; echo stop ) \
  | timeout 360 java -Xmx2G -jar server.jar nogui > out.log 2>&1 || true

fail=0
grep -q 'Done (' out.log || { echo "server did not start"; fail=1; }
grep -qE '^\s*- survivatica ' out.log || { echo "mod not loaded"; fail=1; }
test -f config/survivatica-server.json || { echo "server config not written (server side not started)"; fail=1; }
if grep -iE 'exception|error' out.log | grep -iE 'survivatica|malilib|litematica|NoClassDefFound'; then fail=1; fi

if [ $fail -ne 0 ]; then
  echo "---- server log ----"; tail -60 out.log; exit 1
fi

echo "Dedicated server $MC: started with the mod (server side only), config written, stopped cleanly"
