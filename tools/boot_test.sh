#!/bin/sh
# Boots a real NeoForge dedicated server with the built mod jar and a chosen set of optional mods,
# runs the mod's self-test there (see ProductionSelfTest) and reports the result.
#
#   tools/boot_test.sh <none|pg|cee|both>
#
# none  the mod and GeckoLib only            pg    + Create, Architectury, Power Grid 0.6.2
# cee   + Create, Electro Energetics 1.1.3   both  + all of the above
#
# Everything is kept under build/boot-test (downloads are cached there). Run `./gradlew build` first.
set -eu

MODE="${1:-}"
case "$MODE" in none|pg|cee|both) ;; *) echo "usage: $0 <none|pg|cee|both>" >&2; exit 2 ;; esac

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/boot-test"
CACHE="$WORK/cache"
SERVER="$WORK/server"
NEOFORGE=21.1.268
VERSION="$(sed -n 's/^mod_version=//p' "$ROOT/gradle.properties")"
JAR="$ROOT/build/libs/poweredlights-$VERSION.jar"
[ -f "$JAR" ] || { echo "missing $JAR; run ./gradlew build first" >&2; exit 2; }
mkdir -p "$CACHE" "$SERVER"

fetch() { # url filename
    [ -s "$CACHE/$2" ] || curl -fsSL -m 600 -o "$CACHE/$2" "$1"
}
fetch "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEOFORGE/neoforge-$NEOFORGE-installer.jar" neoforge-installer.jar
fetch "https://cdn.modrinth.com/data/8BmcQJ2H/versions/k7D9pAsm/geckolib-neoforge-1.21.1-4.9.6.jar" geckolib-neoforge-1.21.1-4.9.6.jar
if [ "$MODE" != none ]; then
    fetch "https://cdn.modrinth.com/data/LNytGWDc/versions/UjX6dr61/create-1.21.1-6.0.10.jar" create-1.21.1-6.0.10.jar
fi
if [ "$MODE" = pg ] || [ "$MODE" = both ]; then
    fetch "https://cdn.modrinth.com/data/lhGA9TYQ/versions/ZxYGwlk0/architectury-13.0.8-neoforge.jar" architectury-13.0.8-neoforge.jar
    fetch "https://cdn.modrinth.com/data/eWiBLJ9R/versions/jCkPHjmP/powergrid-mc1.21.1-0.6.2.jar" powergrid-mc1.21.1-0.6.2.jar
fi
if [ "$MODE" = cee ] || [ "$MODE" = both ]; then
    fetch "https://cdn.modrinth.com/data/qYJdIoAx/versions/KWxEmmON/electroenergetics-1.21.1-1.1.3.jar" electroenergetics-1.21.1-1.1.3.jar
fi

if [ ! -f "$SERVER/run.sh" ]; then
    (cd "$SERVER" && java -jar "$CACHE/neoforge-installer.jar" --installServer . > "$WORK/install.log" 2>&1)
fi

# A fresh world and mod set for every run.
rm -rf "$SERVER/mods" "$SERVER/world" "$SERVER/logs" "$SERVER/config"
mkdir -p "$SERVER/mods"
cp "$JAR" "$CACHE/geckolib-neoforge-1.21.1-4.9.6.jar" "$SERVER/mods/"
[ "$MODE" = none ] || cp "$CACHE/create-1.21.1-6.0.10.jar" "$SERVER/mods/"
if [ "$MODE" = pg ] || [ "$MODE" = both ]; then
    cp "$CACHE/architectury-13.0.8-neoforge.jar" "$CACHE/powergrid-mc1.21.1-0.6.2.jar" "$SERVER/mods/"
fi
if [ "$MODE" = cee ] || [ "$MODE" = both ]; then
    cp "$CACHE/electroenergetics-1.21.1-1.1.3.jar" "$SERVER/mods/"
fi

echo "eula=true" > "$SERVER/eula.txt"
cat > "$SERVER/server.properties" <<PROPS
online-mode=false
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
server-port=25599
max-tick-time=-1
PROPS
echo "-Xmx3G -Dpoweredlights.selftest=true" > "$SERVER/user_jvm_args.txt"

LOG="$WORK/$MODE.log"
(cd "$SERVER" && timeout 900 sh ./run.sh nogui < /dev/null > "$LOG" 2>&1) || true

fail() { echo "FAIL [$MODE]: $1"; echo "  log: $LOG"; exit 1; }
grep -q "Done (" "$LOG" || fail "the server never finished starting"
grep -q "POWEREDLIGHTS SELF-TEST: all [0-9]* tests passed" "$LOG" || fail "self-test did not pass: $(grep 'POWEREDLIGHTS SELF-TEST' "$LOG" | tail -1)"
# Create, Power Grid and CEE log ClassNotFoundException warnings for their own optional targets
# (Sable, Farmer's Delight, ...). Only a missing class involving this mod is a failure.
grep "NoClassDefFoundError\|ClassNotFoundException" "$LOG" | grep -qi "poweredlights" && fail "a class was missing at runtime"
grep "/ERROR\]" "$LOG" | grep -qi "poweredlights" && fail "the mod logged an error: $(grep '/ERROR\]' "$LOG" | grep -i poweredlights | head -1)"
grep -q "Powered Lights could not hook into" "$LOG" && fail "an integration failed its startup check"
if [ "$MODE" = pg ] || [ "$MODE" = both ]; then
    grep -q "Create: Power Grid .* found: integration enabled" "$LOG" || fail "Power Grid integration did not load"
fi
if [ "$MODE" = cee ] || [ "$MODE" = both ]; then
    grep -q "Create: Electro Energetics .* found: integration enabled" "$LOG" || fail "Electro Energetics integration did not load"
fi
echo "PASS [$MODE]: $(grep -o 'POWEREDLIGHTS SELF-TEST: all [0-9]* tests passed' "$LOG")"
