<#
.SYNOPSIS
    Phase 2 Encrypted MySQL Backup Script (AES-256)
.DESCRIPTION
    Executes mysqldump with single-transaction consistency and encrypts the
    resulting archive using AES-256-CBC with a passphrase from DHMS_BACKUP_PASSPHRASE.
#>

param(
    [string]$BackupDir = "$PSScriptRoot\backups",
    [int]$RetentionDays = 30
)

$ErrorActionPreference = "Stop"

$DbHost = if ($env:DHMS_DB_HOST) { $env:DHMS_DB_HOST } else { "127.0.0.1" }
$DbPort = if ($env:DHMS_DB_PORT) { $env:DHMS_DB_PORT } else { "3306" }
$DbName = if ($env:DHMS_DB_NAME) { $env:DHMS_DB_NAME } else { "dhms_phase1" }
$DbUser = if ($env:DHMS_DB_USER) { $env:DHMS_DB_USER } else { "dhms_user" }
$DbPass = $env:DHMS_DB_PASSWORD
$Passphrase = $env:DHMS_BACKUP_PASSPHRASE

if (-not $DbPass) {
    Write-Error "DHMS_DB_PASSWORD is required."
    exit 1
}
if (-not $Passphrase -or $Passphrase.Length -lt 12) {
    Write-Error "DHMS_BACKUP_PASSPHRASE (min 12 chars) is required for AES-256 encrypted backups."
    exit 1
}
if (-not (Get-Command mysqldump -ErrorAction SilentlyContinue)) {
    Write-Error "mysqldump CLI not found in PATH."
    exit 1
}

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null
}

$Timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$SqlFile = Join-Path $BackupDir "${DbName}_${Timestamp}.sql"
$ZipFile = "${SqlFile}.zip"
$EncFile = "${ZipFile}.enc"

$env:MYSQL_PWD = $DbPass
try {
    & mysqldump --host=$DbHost --port=$DbPort --user=$DbUser `
        --single-transaction --routines --triggers --events `
        --hex-blob $DbName | Out-File -FilePath $SqlFile -Encoding utf8
    if ($LASTEXITCODE -ne 0) { throw "mysqldump failed with exit code $LASTEXITCODE" }

    Compress-Archive -Path $SqlFile -DestinationPath $ZipFile -Force
    Remove-Item -Path $SqlFile -Force

    # AES-256 Encryption using .NET AesManaged with PBKDF2 key derivation
    $Salt = New-Object byte[] 16
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($Salt)
    $Kdf = New-Object System.Security.Cryptography.Rfc2898DeriveBytes($Passphrase, $Salt, 100000, [System.Security.Cryptography.HashAlgorithmName]::SHA256)
    $Aes = [System.Security.Cryptography.Aes]::Create()
    $Aes.KeySize = 256
    $Aes.Mode = [System.Security.Cryptography.CipherMode]::CBC
    $Aes.Key = $Kdf.GetBytes(32)
    $Aes.GenerateIV()

    $PlainBytes = [System.IO.File]::ReadAllBytes($ZipFile)
    $Encryptor = $Aes.CreateEncryptor()
    $CipherBytes = $Encryptor.TransformFinalBlock($PlainBytes, 0, $PlainBytes.Length)

    $OutStream = [System.IO.File]::OpenWrite($EncFile)
    try {
        $OutStream.Write($Salt, 0, $Salt.Length)
        $OutStream.Write($Aes.IV, 0, $Aes.IV.Length)
        $OutStream.Write($CipherBytes, 0, $CipherBytes.Length)
    } finally {
        $OutStream.Dispose()
    }
    Remove-Item -Path $ZipFile -Force
    Write-Output "Encrypted AES-256 backup created: $EncFile"

    $Cutoff = (Get-Date).AddDays(-$RetentionDays)
    Get-ChildItem -Path $BackupDir -Filter "*.enc" | Where-Object { $_.LastWriteTime -lt $Cutoff } | ForEach-Object {
        Remove-Item $_.FullName -Force
    }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
