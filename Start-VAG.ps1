param(
    [ValidateSet('Presentation', 'Development')]
    [string]$Mode = 'Presentation'
)

$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$composeFiles = @('-f', 'compose.yaml')
if ($Mode -eq 'Development') {
    $composeFiles += @('-f', 'compose.dev.yaml')
}
docker compose @composeFiles --profile app up -d --build --wait
if ($LASTEXITCODE -ne 0) { throw 'Docker-Start fehlgeschlagen. Bitte Docker Desktop und die angezeigte Fehlermeldung prüfen.' }
$port = if ($env:VAG_WEB_PORT) { $env:VAG_WEB_PORT } else { 2026 }
Write-Host "Virtual Art Gallery ($Mode): http://localhost:$port"
