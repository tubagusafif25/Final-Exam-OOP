@echo off
rem Starts the liveQuiz app (host or player). Extra options: --host 192.168.1.10 --port 5555 --reduced-motion
cd /d "%~dp0"
if not exist out call build.bat || exit /b 1
start "" javaw -cp "out;lib/*" livequiz.client.ClientMain %*
