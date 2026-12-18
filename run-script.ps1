# Compiles and runs the scripted protocol test against a live server.
param([string]$HostName = "127.0.0.1", [int]$Port = 50252)
$ErrorActionPreference = "Stop"
if (-not (Test-Path "out\duelchat\stubs\ScriptedClient.class")) { .\build.ps1 }
java -cp out duelchat.stubs.ScriptedClient $HostName $Port
