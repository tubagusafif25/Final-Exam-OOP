@echo off
rem Runs all automated tests (unit, multithreaded, integration over TCP, database, accessibility).
cd /d "%~dp0"
call build.bat || exit /b 1
set CP=out;out-test
for %%j in (lib\*.jar) do call set CP=%%CP%%;%%j
java -jar lib\test\junit-platform-console-standalone-6.1.3.jar execute -cp "%CP%" --scan-classpath out-test --details=tree --reports-dir evidence\junit
