$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
docker compose --profile app up -d --build --wait
if ($LASTEXITCODE -ne 0) { throw 'Docker-Start fehlgeschlagen. Bitte Docker Desktop und die angezeigte Fehlermeldung prüfen.' }
Write-Host 'Virtual Art Gallery: http://localhost:18086'
Write-Host 'Der erste Start kann einige Minuten dauern.'
