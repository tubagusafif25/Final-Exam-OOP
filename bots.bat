@echo off
rem Load test: N bots join a game. Join a room you host:  bots.bat --pin 1234 --bots 30
rem Or let a bot host quiz 1 by itself:                    bots.bat --auto 1 --bots 50
cd /d "%~dp0"
if not exist out call build.bat || exit /b 1
java -cp "out;lib/*" livequiz.tools.BotSwarm %*
