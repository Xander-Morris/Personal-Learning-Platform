<#
Creates the app's PostgreSQL user plus its development and test databases, and
saves the generated password to backend/application-local.properties (git-ignored).
Safe to run again: existing databases are kept and the app's password is replaced.
#>
param(
    [int]$Port = 5432,
    [string]$AdminUser = 'postgres',
    [string]$SettingsFile = (Join-Path $PSScriptRoot '..\backend\application-local.properties')
)
$ErrorActionPreference = 'Stop'

$psql = Get-Command psql -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $psql) {
    $psql = Get-ChildItem 'C:\Program Files\PostgreSQL\*\bin\psql.exe' -ErrorAction SilentlyContinue |
        Sort-Object { $_.VersionInfo.FileMajorPart } -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $psql) { throw 'Could not find psql. Is PostgreSQL installed?' }

$bytes = New-Object byte[] 24
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$password = -join ($bytes | ForEach-Object { $_.ToString('x2') })

# Sent through stdin so the password never appears in a command line.
$sql = @"
SELECT 'CREATE ROLE learning_platform LOGIN'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'learning_platform')\gexec
ALTER ROLE learning_platform PASSWORD '$password';
SELECT 'CREATE DATABASE learning_platform OWNER learning_platform'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'learning_platform')\gexec
SELECT 'CREATE DATABASE learning_platform_test OWNER learning_platform'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'learning_platform_test')\gexec
"@

Write-Host "If asked, enter the password you chose for '$AdminUser' when installing PostgreSQL."
$sql | & $psql -h localhost -p $Port -U $AdminUser -d postgres -v ON_ERROR_STOP=1 -q
if ($LASTEXITCODE -ne 0) { throw 'Database setup failed; see the message above. No settings were saved.' }

# Keep any other local settings already in the file.
$lines = @()
if (Test-Path $SettingsFile) {
    $lines = @(Get-Content $SettingsFile | Where-Object { $_ -notmatch '^\s*spring\.datasource\.password\s*=' })
}
$lines += "spring.datasource.password=$password"
Set-Content -Path $SettingsFile -Value $lines -Encoding ascii

Write-Host 'Done. Databases are ready and the password was saved to backend/application-local.properties.'
