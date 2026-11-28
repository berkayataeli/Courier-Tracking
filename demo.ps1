# Sends a sample courier route to a running instance and prints the results (Windows PowerShell version of demo.sh).
# Usage: powershell -ExecutionPolicy Bypass -File .\demo.ps1 [-BaseUrl http://localhost:8080]
param([string]$BaseUrl = "http://localhost:8080")

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$courier = "demo-courier-" + [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()

function Send-Location([string]$time, [double]$lat, [string]$note) {
    $body = @{ time = $time; courierId = $courier; lat = $lat; lng = 29.1244229 } | ConvertTo-Json -Compress
    $response = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/couriers/locations" `
        -ContentType "application/json" -Body $body
    Write-Host ("{0}  {1,-45} accepted={2}" -f $time, $note, $response.accepted)
}

try {
    Invoke-RestMethod -Uri "$BaseUrl/api/stores" | Out-Null
} catch {
    Write-Host "Application is not reachable at $BaseUrl. Start it first: .\mvnw.cmd spring-boot:run" -ForegroundColor Red
    exit 1
}

Write-Host "== Sending locations for $courier around Atasehir MMM Migros =="
Send-Location "2026-01-01T10:00:00Z" 40.9943307 "outside (~220 m)"
Send-Location "2026-01-01T10:00:10Z" 40.9927807 "inside -> entrance #1"
Send-Location "2026-01-01T10:00:20Z" 40.9943307 "outside"
Send-Location "2026-01-01T10:00:40Z" 40.9927807 "inside within 1 min -> not counted"
Send-Location "2026-01-01T10:01:00Z" 40.9943307 "outside"
Send-Location "2026-01-01T10:01:40Z" 40.9927807 "inside after 1 min -> entrance #2"

Write-Host ""
Write-Host "== Store entrances (expect 2) =="
Invoke-RestMethod -Uri "$BaseUrl/api/couriers/$courier/store-entrances" | Format-Table storeName, time, distanceMeters

Write-Host "== Total travel distance (expect ~862 m) =="
Invoke-RestMethod -Uri "$BaseUrl/api/couriers/$courier/total-distance" | Format-List
