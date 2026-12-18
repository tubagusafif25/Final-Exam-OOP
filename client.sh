#!/usr/bin/env bash
# Starts the liveQuiz app (host or player). Extra options: --host 192.168.1.10 --port 5555 --reduced-motion
cd "$(dirname "$0")"
[ -d out ] || ./build.sh
exec java -cp "out:lib/*" livequiz.client.ClientMain "$@"
