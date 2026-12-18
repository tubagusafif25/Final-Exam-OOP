# DuelChat — build & run helpers (PowerShell)

Requires JDK 17+ (`javac` on PATH). No external dependencies.

## Compile everything

```powershell
.\build.ps1
```

## Run the server

```powershell
.\run-server.ps1              # port 50252, database at data\users.db
.\run-server.ps1 50253        # custom port
```

## Run the client (GUI)

```powershell
.\run-client.ps1              # connects to 127.0.0.1:50252
.\run-client.ps1 127.0.0.1 50253
```

## Protocol test harness

```powershell
.\run-server.ps1
.\run-script.ps1              # scripted conversation against the live server
```
