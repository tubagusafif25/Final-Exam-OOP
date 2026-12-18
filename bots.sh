#!/usr/bin/env bash
# Load test: N bots join a game.  ./bots.sh --pin 1234 --bots 30   or   ./bots.sh --auto 1 --bots 50
cd "$(dirname "$0")"
[ -d out ] || ./build.sh
exec java -cp "out:lib/*" livequiz.tools.BotSwarm "$@"
