#!/bin/sh
# Builds, tests and validates dashboard.jar against a released HMI+ module set and trip-log.jar.
# Usage: build.sh <HMI+/system/hmi> <factory main JAR> <MIBHMI-DSI.jar> <osgi.jar> <trip-log.jar> <empty output directory>
# JAVAC selects the compiler; it must support --release 8.
set -eu
hmi=$1 main=$2 dsi=$3 osgi=$4 trip=$5 out=$6
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$out/classes" "$out/test" "$out/modules"
[ -z "$(ls -A "$out/classes")" ] || { echo "Output directory is not empty" >&2; exit 1; }
libraries=$(printf '%s:' "$hmi"/modules/*.jar)$trip:$main:$dsi:$osgi
compile() { "${JAVAC:-javac}" --release 8 -encoding UTF-8 -proc:none -implicit:none -sourcepath "$here/src" -Xlint:-options "$@"; }
cp -r "$here/resources" "$out/resources"
compile -cp "$libraries" -d "$out/classes" "$here"/src/moi3/dashboard/*.java
set -- "$here"/tests/*Test.java
if [ -e "$1" ]; then
    compile -cp "$out/classes:$libraries" -d "$out/test" "$@"
    for test in "$@"; do java -cp "$out/classes:$out/resources:$out/test:$libraries" "moi3.dashboard.$(basename "$test" .java)"; done
fi
PYTHONDONTWRITEBYTECODE=1 PYTHONPATH="$here/../hmi-oncar" python3 - "$main" "$out" <<'PY'
import pathlib, sys, zipfile
from module_tools import add, inspect, manifest, sha
main, out = sys.argv[1], pathlib.Path(sys.argv[2])
jar = out / 'modules/dashboard.jar'
with zipfile.ZipFile(jar, 'w') as archive:
    add(archive, 'META-INF/MANIFEST.MF', manifest({
        'Manifest-Version': '1.0', 'Moi3-Module-Id': 'dashboard', 'Moi3-Module-Api': '1',
        'Moi3-Module-Class': 'moi3.dashboard.DashboardModule', 'Moi3-Module-Requires': 'datamonitor,hmi-i18n,trip-log',
        'Moi3-Target-Main-SHA256': sha(main)}))
    for path in sorted((out / 'classes/moi3/dashboard').glob('*.class')):
        add(archive, path.relative_to(out / 'classes').as_posix(), path.read_bytes())
    for path in sorted(p for p in (out / 'resources/moi3/dashboard').rglob('*') if p.suffix in ('.png', '.properties')):
        add(archive, path.relative_to(out / 'resources').as_posix(), path.read_bytes())
inspect(jar, set(), sha(main))
PY
cp "$hmi"/modules/*.jar "$out/modules/"
cp "$trip" "$out/modules/trip-log.jar"
java -cp "$hmi/loader.jar:$main:$dsi:$osgi" moi3.oncar.OnCarMain --discover "$out/modules" "$out/discovery" "$main" >"$out/discovery.log" 2>&1 || { tail -20 "$out/discovery.log" >&2; exit 1; }
if grep '^REJECTED' "$out/discovery/discovery-report.txt"; then exit 1; fi
grep '^ACCEPTED dashboard ' "$out/discovery/discovery-report.txt"
echo "Accepted modules: $(grep -c '^ACCEPTED' "$out/discovery/discovery-report.txt")"
