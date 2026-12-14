$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$mysqlBin = "C:\Program Files\MySQL\MySQL Server 8.4\bin"
$dataDir = Join-Path $PSScriptRoot "mysql-data"

if (-not (Test-Path "$mysqlBin\mysqld.exe")) {
    throw "MySQL 8.4 not found at $mysqlBin"
}

if (-not (Test-Path "$dataDir\mysql")) {
    New-Item -ItemType Directory -Path $dataDir -Force | Out-Null
    & "$mysqlBin\mysqld.exe" --initialize-insecure --datadir="$dataDir" --console
}

$listening = Get-NetTCPConnection -LocalPort 3306 -ErrorAction SilentlyContinue
if (-not $listening) {
    Start-Process -FilePath "$mysqlBin\mysqld.exe" -ArgumentList "--datadir=`"$dataDir`"", "--port=3306", "--bind-address=127.0.0.1" -WindowStyle Hidden
    Start-Sleep -Seconds 3
}

Get-Content -Raw (Join-Path $PSScriptRoot "schema.sql") | & "$mysqlBin\mysql.exe" -u root -h 127.0.0.1
Get-Content -Raw (Join-Path $PSScriptRoot "schema_phase2.sql") | & "$mysqlBin\mysql.exe" -u root -h 127.0.0.1
Get-Content -Raw (Join-Path $PSScriptRoot "seed_data.sql") | & "$mysqlBin\mysql.exe" -u root -h 127.0.0.1
Get-Content -Raw (Join-Path $PSScriptRoot "seed_phase2.sql") | & "$mysqlBin\mysql.exe" -u root -h 127.0.0.1

Write-Host "MySQL 8.4 (dhms_phase1) ready on 127.0.0.1:3306. Starting Spring Boot..."
Set-Location (Join-Path $root "backend")
mvn spring-boot:run "-Dspring-boot.run.arguments=--dhms.demo.auto-seed=true"
