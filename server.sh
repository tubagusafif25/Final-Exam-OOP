#!/usr/bin/env bash
# Starts the liveQuiz server. Extra options: --port 5556 --db FILE --name NAME --console
cd "$(dirname "$0")"
[ -d out ] || ./build.sh
exec java -cp "out:lib/*" livequiz.server.ServerMain "$@"
