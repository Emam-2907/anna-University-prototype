<#
.SYNOPSIS
    Automated MySQL Backup Script for DHMS Phase 1
.DESCRIPTION
    Executes mysqldump with single-transaction consistency for InnoDB,
    compresses the backup archive, and enforces retention cleanup.
    Reads credentials from environment variables (never hardcoded).
#>

param(
    [string]$BackupDir = "$PSScriptRoot\backups",
    [int]$RetentionDays = 14
)

$ErrorActionPreference = "Stop"

$DbHost = if ($env:DHMS_DB_HOST) { $env:DHMS_DB_HOST } else { "127.0.0.1" }
$DbPort = if ($env:DHMS_DB_PORT) { $env:DHMS_DB_PORT } else { "3306" }
$DbName = if ($env:DHMS_DB_NAME) { $env:DHMS_DB_NAME } else { "dhms_phase1" }
$DbUser = if ($env:DHMS_DB_USER) { $env:DHMS_DB_USER } else { "dhms_user" }
$DbPass = $env:DHMS_DB_PASSWORD

if (-not $DbPass) {
    Write-Error "DHMS_DB_PASSWORD environment variable is not set. Refusing to run unauthenticated backup."
    exit 1
}

if (-not (Get-Command mysqldump -ErrorAction SilentlyContinue)) {
    Write-Error "mysqldump CLI not found in PATH. Install MySQL Client / Server tools."
    exit 1
}

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null
}

$Timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$SqlFile = Join-Path $BackupDir "${DbName}_${Timestamp}.sql"
$ZipFile = "${SqlFile}.zip"

$env:MYSQL_PWD = $DbPass
try {
    & mysqldump --host=$DbHost --port=$DbPort --user=$DbUser `
        --single-transaction --routines --triggers --events `
        --hex-blob $DbName | Out-File -FilePath $SqlFile -Encoding utf8

    if ($LASTEXITCODE -ne 0) {
        throw "mysqldump failed with exit code $LASTEXITCODE"
    }

    Compress-Archive -Path $SqlFile -DestinationPath $ZipFile -Force
    Remove-Item -Path $SqlFile -Force
    Write-Output "Backup created successfully: $ZipFile"

    $Cutoff = (Get-Date).AddDays(-$RetentionDays)
    Get-ChildItem -Path $BackupDir -Filter "*.zip" | Where-Object { $_.LastWriteTime -lt $Cutoff } | ForEach-Object {
        Remove-Item $_.FullName -Force
        Write-Output "Removed expired backup: $($_.Name)"
    }
}
finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
