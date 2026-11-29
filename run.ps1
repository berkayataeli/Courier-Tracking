# One command to build, test, start and try the application (Windows). Run it through run.cmd:
#
#   run                run the tests, start the app in the background, send the demo route
#   run --skip-tests   same, without running the tests
#   run stop           stop the app
#   run -Port 9090     use another port (default 8080)
param([string]$Command = "", [switch]$SkipTests, [int]$Port = 8080)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$BaseUrl = "http://localhost:$Port"
$Jar = "target\courier-tracking-1.0.0.jar"
# each port gets its own copy of the jar and its own log, so a rebuild or a second instance
# never touches a running instance's files
$RunJar = "target\run\courier-tracking-$Port.jar"
$LogFile = "target\app-$Port.log"

function Test-PortInUse {
    [bool](Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}

function Test-OurApp {
    try {
        $content = (Invoke-WebRequest "$BaseUrl/api/stores" -UseBasicParsing -TimeoutSec 3).Content
        return $content -match "Migros"
    } catch {
        return $false
    }
}

function Stop-App {
    $connection = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $connection) {
        Write-Host "Courier Tracking is not running on port $Port."
        return
    }
    # on Windows the PID of "java" may belong to a launcher, so stop the process that owns the port,
    # but only if it really is this application
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$($connection.OwningProcess)"
    if (-not (Test-OurApp) -or $process.CommandLine -notmatch "courier-tracking") {
        Write-Host "Port $Port is used by another program ($($process.Name)); not stopping it."
        return
    }
    Stop-Process -Id $process.ProcessId -Force
    Write-Host "Stopped Courier Tracking on port $Port (PID $($process.ProcessId))."
}

switch ($Command) {
    { $_ -in "stop", "--stop" } { Stop-App; exit 0 }
    { $_ -in "--skip-tests", "-skip-tests" } { $SkipTests = $true }
    "" { }
    default { Write-Host "Usage: run [--skip-tests | stop] [-Port 8080]"; exit 1 }
}

$java = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    Join-Path $env:JAVA_HOME "bin\java.exe"
} else {
    (Get-Command java -ErrorAction SilentlyContinue).Source
}
if (-not $java) {
    Write-Host "Java 17+ is required (java not found on PATH or JAVA_HOME)." -ForegroundColor Red
    exit 1
}

if (Test-PortInUse) {
    if (Test-OurApp) {
        Write-Host "Courier Tracking is already running on port $Port. Stop it first: run stop" -ForegroundColor Yellow
    } else {
        Write-Host "Port $Port is used by another program. Use another port: run -Port 9090" -ForegroundColor Yellow
    }
    exit 1
}

function Show-TestSummary {
    $total = 0
    foreach ($report in Get-ChildItem "target\surefire-reports\TEST-*.xml") {
        [xml]$xml = Get-Content $report.FullName -Raw -Encoding UTF8
        $suite = $xml.testsuite
        $total += [int]$suite.tests
        Write-Host ("  {0,-38} {1,3} tests" -f $suite.name.Split(".")[-1], $suite.tests)
    }
    Write-Host "All $total tests passed." -ForegroundColor Green
}

if ($SkipTests) {
    Write-Host "== Building (tests skipped) =="
    & .\mvnw.cmd -q package -DskipTests
} else {
    Write-Host "== Building and running the unit and integration tests =="
    Remove-Item "target\surefire-reports" -Recurse -Force -ErrorAction SilentlyContinue
    & .\mvnw.cmd -q package
}
if ($LASTEXITCODE -ne 0) {
    Write-Host "Build or tests failed: see the output above and target\surefire-reports." -ForegroundColor Red
    exit 1
}
if (-not $SkipTests) { Show-TestSummary }

Write-Host ""
Write-Host "== Starting the application on port $Port =="
# Started through WMI so the app is fully detached: it inherits neither this console nor its output
# handles, keeps running after this script ends, and piping this script's output does not hang.
New-Item -ItemType Directory -Force "target\run" | Out-Null
Copy-Item $Jar $RunJar -Force
$commandLine = "cmd.exe /c `"`"$java`" -jar `"$RunJar`" --server.port=$Port > `"$LogFile`" 2>&1`""
$result = Invoke-CimMethod -ClassName Win32_Process -MethodName Create `
    -Arguments @{ CommandLine = $commandLine; CurrentDirectory = $PSScriptRoot }
if ($result.ReturnValue -ne 0) {
    Write-Host "Could not start the application (error $($result.ReturnValue))." -ForegroundColor Red
    exit 1
}
$started = $false
for ($i = 0; $i -lt 60; $i++) {
    if (Test-OurApp) { $started = $true; break }
    if (-not (Get-Process -Id $result.ProcessId -ErrorAction SilentlyContinue)) { break }
    Start-Sleep -Seconds 1
}
if (-not $started) {
    Write-Host "The application failed to start. Last lines of ${LogFile}:" -ForegroundColor Red
    Get-Content $LogFile -Tail 30 -Encoding UTF8
    exit 1
}
Write-Host "Started."

Write-Host ""
& "$PSScriptRoot\demo.ps1" -BaseUrl $BaseUrl

Write-Host "== Store entrance logs of the application =="
Get-Content $LogFile -Encoding UTF8 | Select-String "entered store" | Select-Object -Last 3 |
    ForEach-Object { $_.Line.Substring($_.Line.IndexOf("Courier ")) }

Write-Host ""
Write-Host "The application keeps running:"
Write-Host "  API      $BaseUrl/api/stores"
Write-Host "  Swagger  $BaseUrl/swagger-ui.html"
Write-Host "  Logs     $LogFile"
$stopCommand = if ($Port -eq 8080) { "run stop" } else { "run stop -Port $Port" }
Write-Host "  Stop     $stopCommand"
