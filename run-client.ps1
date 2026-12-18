# Starts the DuelChat client GUI.
param([string]$HostName = "127.0.0.1", [int]$Port = 50252)
$ErrorActionPreference = "Stop"
if (-not (Test-Path "out\duelchat\client\Main.class")) { .\build.ps1 }
Start-Process -FilePath "java" -ArgumentList "-cp", "out", "duelchat.client.Main", $HostName, "$Port" -WorkingDirectory (Get-Location)
