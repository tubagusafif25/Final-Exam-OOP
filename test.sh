#!/usr/bin/env bash
# Runs all automated tests (unit, multithreaded, integration over TCP, database, accessibility).
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
CP="out:out-test:$(ls lib/*.jar | tr '\n' ':')"
java -jar lib/test/junit-platform-console-standalone-6.1.3.jar execute -cp "$CP" \
    --scan-classpath out-test --details=tree --reports-dir evidence/junit
