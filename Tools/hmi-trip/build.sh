#!/bin/sh
# Builds, tests and validates trip-log.jar against a released HMI+ module set.
# Usage: build.sh <HMI+/system/hmi> <factory main JAR> <MIBHMI-DSI.jar> <osgi.jar> <empty output directory>
# JAVAC selects the compiler; it must support --release 8.
set -eu
hmi=$1 main=$2 dsi=$3 osgi=$4 out=$5
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$out/classes" "$out/test" "$out/modules"
[ -z "$(ls -A "$out/classes")" ] || { echo "Output directory is not empty" >&2; exit 1; }
modules=$(printf '%s:' "$hmi"/modules/*.jar)
compile() { "${JAVAC:-javac}" --release 8 -encoding UTF-8 -proc:none -implicit:none -Xlint:-options "$@"; }
compile -cp "$modules$main:$dsi:$osgi" -d "$out/classes" "$here"/src/moi3/trip/*.java
compile -cp "$out/classes:$modules$main:$dsi:$osgi" -d "$out/test" "$here"/tests/*Test.java
for test in "$here"/tests/*Test.java; do java -cp "$out/classes:$out/test:$modules$main:$dsi:$osgi" "moi3.trip.$(basename "$test" .java)"; done
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="$here/../hmi-oncar" python3 - "$main" "$out" <<'PY'
import pathlib, sys, zipfile
from module_tools import add, inspect, manifest, sha
main, out = sys.argv[1], pathlib.Path(sys.argv[2])
jar = out / 'modules/trip-log.jar'
with zipfile.ZipFile(jar, 'w') as archive:
    add(archive, 'META-INF/MANIFEST.MF', manifest({
        'Manifest-Version': '1.0', 'Moi3-Module-Id': 'trip-log', 'Moi3-Module-Api': '1',
        'Moi3-Module-Class': 'moi3.trip.TripModule', 'Moi3-Module-Requires': 'datamonitor',
        'Moi3-Target-Main-SHA256': sha(main)}))
    for path in sorted((out / 'classes').rglob('*.class')):
        add(archive, path.relative_to(out / 'classes').as_posix(), path.read_bytes())
inspect(jar, set(), sha(main))
PY
cp "$hmi"/modules/*.jar "$out/modules/"
java -cp "$hmi/loader.jar:$main:$dsi:$osgi" moi3.oncar.OnCarMain --discover "$out/modules" "$out/discovery" "$main" >"$out/discovery.log" 2>&1 || { tail -20 "$out/discovery.log" >&2; exit 1; }
if grep '^REJECTED' "$out/discovery/discovery-report.txt"; then exit 1; fi
grep '^ACCEPTED trip-log ' "$out/discovery/discovery-report.txt"
echo "Accepted modules: $(grep -c '^ACCEPTED' "$out/discovery/discovery-report.txt")"
