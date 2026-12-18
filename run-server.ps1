# Starts the DuelChat server in its own window.
param([int]$Port = 50252, [string]$Db = "data\users.db")
$ErrorActionPreference = "Stop"
if (-not (Test-Path "out\duelchat\server\Main.class")) { .\build.ps1 }
Start-Process -FilePath "java" -ArgumentList "-cp", "out", "duelchat.server.Main", "$Port", $Db -WorkingDirectory (Get-Location)
Write-Host "Server starting on port $Port (database: $Db)"
