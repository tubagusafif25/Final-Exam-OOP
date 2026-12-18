#!/usr/bin/env bash
# Compiles liveQuiz (app and tests). Needs a JDK 17 or newer.
set -euo pipefail
cd "$(dirname "$0")"
command -v javac >/dev/null || { echo "javac not found. Install JDK 17+."; exit 1; }
rm -rf out out-test
javac --release 17 -encoding UTF-8 -cp "lib/*" -d out $(find src -name '*.java')
javac --release 17 -encoding UTF-8 -cp "out:lib/*:lib/test/*" -d out-test $(find test -name '*.java')
echo "Build OK."
