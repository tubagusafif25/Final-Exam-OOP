# Compiles every .java file under src\ into out\
$ErrorActionPreference = "Stop"
$sources = Get-ChildItem -Path "src" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
if (-not $sources) { Write-Error "No sources found under src\" }
javac -encoding UTF-8 -Xlint:all -d out $sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host "Compiled $($sources.Count) files into out\"
