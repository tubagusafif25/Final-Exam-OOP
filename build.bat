@echo off
rem Compiles liveQuiz (app and tests). Needs a JDK 17 or newer on the PATH.
setlocal enabledelayedexpansion
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac not found. Install JDK 17+ and add it to PATH. & exit /b 1)
if exist out rmdir /s /q out
if exist out-test rmdir /s /q out-test
rem javac argument files need forward slashes and quotes, so paths with spaces work.
(for /r src %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")) > "%TEMP%\lq-src.txt"
(for /r test %%f in (*.java) do (set "p=%%f" & echo "!p:\=/!")) > "%TEMP%\lq-test.txt"
javac --release 17 -encoding UTF-8 -cp "lib/*" -d out @"%TEMP%\lq-src.txt" || exit /b 1
javac --release 17 -encoding UTF-8 -cp "out;lib/*;lib/test/*" -d out-test @"%TEMP%\lq-test.txt" || exit /b 1
echo Build OK.
