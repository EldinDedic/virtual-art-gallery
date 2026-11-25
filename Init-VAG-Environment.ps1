$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'

function New-LocalPassword {
    $bytes = [byte[]]::new(32)
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $random.GetBytes($bytes)
        return [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
    } finally {
        $random.Dispose()
    }
}

$key = [byte[]]::new(32)
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $random.GetBytes($key)
} finally {
    $random.Dispose()
}

$lines = @(
    'DB_BOOTSTRAP_PASSWORD=' + (New-LocalPassword)
    'DB_PASSWORD=' + (New-LocalPassword)
    'ADMIN_PASSWORD=' + (New-LocalPassword)
    'JWT_SECRET_BASE64=' + [Convert]::ToBase64String($key)
    'DEMO_DATA=false'
)
$encoding = [Text.UTF8Encoding]::new($false)
$stream = [IO.File]::Open($envFile, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
try {
    $writer = [IO.StreamWriter]::new($stream, $encoding)
    try {
        $writer.WriteLine(($lines -join "`n"))
    } finally {
        $writer.Dispose()
    }
} finally {
    $stream.Dispose()
}
Write-Host 'Lokale .env für VAG erstellt.'
