@echo off
rem Starts the liveQuiz server with its monitor window. Extra options: --port 5556 --db FILE --name NAME
cd /d "%~dp0"
if not exist out call build.bat || exit /b 1
java -cp "out;lib/*" livequiz.server.ServerMain --console %*
