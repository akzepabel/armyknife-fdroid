#!/usr/bin/env bash
# The checks every change must pass before it is merged: lint (0 errors) of both editions and the unit tests.
# There is no CI, so run this on the PR branch before `gh pr merge`.
#
#   scripts/check.sh              # lint, then unit tests
#   scripts/check.sh --offline    # extra arguments go to every Gradle call
#
# Each check is its own Gradle run, one after the other: on a low-memory PC a combined run can be
# killed by the out-of-memory guard (earlyoom).
set -uo pipefail

cd "$(dirname "$0")/.."

if [[ ! -f local.properties && -z "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" ]]; then
    echo "check.sh: no Android SDK found. Copy local.properties (sdk.dir=…) into this checkout or set ANDROID_HOME." >&2
    exit 2
fi

failed=()

run() {
    local name=$1; shift
    echo "== $name: ./gradlew $* ${GRADLE_ARGS[*]}"
    if ./gradlew "$@" "${GRADLE_ARGS[@]}"; then
        echo "== $name: passed"
    else
        echo "== $name: FAILED" >&2
        failed+=("$name")
        return 1
    fi
}

GRADLE_ARGS=(-q "$@")

run lint lintDebug
run "unit tests" testDebugUnitTest && tests_ok=1 || tests_ok=0

# Test totals from the JUnit reports, so the count can be compared with the last run (only after a
# passing run: after a failure the reports may be an older run's; Gradle names the failing tests).
results=app/build/test-results/testDebugUnitTest
if ((tests_ok)) && compgen -G "$results/*.xml" > /dev/null; then
    python3 -I - "$results" <<'EOF'
import glob, sys, xml.etree.ElementTree as ET
t = f = s = 0
for p in glob.glob(sys.argv[1] + "/*.xml"):
    r = ET.parse(p).getroot()
    t += int(r.get("tests", 0)); f += int(r.get("failures", 0)) + int(r.get("errors", 0)); s += int(r.get("skipped", 0))
print(f"== unit tests: {t} run, {f} failed, {s} skipped")
EOF
fi

if ((${#failed[@]})); then
    echo "check.sh: FAILED ($(IFS=,; echo "${failed[*]}" | sed 's/,/, /g')). Reports: app/build/reports/" >&2
    exit 1
fi
echo "check.sh: all checks passed"
