# Start the local PostgreSQL, Spring Boot and Vite development stack on Windows.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$apiDir = Join-Path $root 'hrms-api'
$webDir = Join-Path $root 'hrms-web'
$logs = Join-Path $apiDir 'target/dev-run'

function Invoke-Docker {
    & docker @args
    if ($LASTEXITCODE -ne 0) { throw 'Docker command failed. Check the output above.' }
}

function Test-Api([string]$url) {
    try {
        return (Invoke-RestMethod -Uri "$url/api/actuator/health" -TimeoutSec 2).status -eq 'UP'
    } catch {
        return $false
    }
}

function Test-Web([string]$url) {
    try {
        return (Invoke-WebRequest -Uri "$url/login" -UseBasicParsing -TimeoutSec 2).Content.Contains('/@vite/client') -and
            (Test-Api $url)
    } catch {
        return $false
    }
}

function Assert-PortFree([int]$port) {
    $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, $port)
    try {
        $listener.Start()
    } catch {
        throw "Port $port is in use and did not respond as HRMS."
    } finally {
        $listener.Stop()
    }
}

function Wait-Ready([string]$name, [scriptblock]$probe, [int]$seconds, $process) {
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        if (& $probe) { return }
        if ($null -ne $process -and $process.HasExited) { break }
        Start-Sleep -Seconds 2
    }
    throw "$name did not start. See logs in $logs."
}

function Start-Logged([string]$name, [string]$dir, [string]$command) {
    Start-Process -FilePath $env:ComSpec -ArgumentList "/d /c $command" `
        -WorkingDirectory $dir -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $logs "$name.log") `
        -RedirectStandardError (Join-Path $logs "$name.err.log")
}

if (!(Test-Path -LiteralPath (Join-Path $root '.env'))) {
    throw 'Create .env from .env.example and configure the development secrets first.'
}
$null = Get-Command docker, java.exe, npm.cmd
$compose = @('--project-directory', $root, '--env-file', (Join-Path $root '.env'),
    '-f', (Join-Path $root 'docker-compose.yml'))
$settings = @{}
Invoke-Docker compose @compose config --environment | ForEach-Object {
    $key, $value = $_ -split '=', 2
    if ($value -ne $null) { $settings[$key] = $value }
}
foreach ($key in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET', 'BIOMETRIC_ENC_KEY')) {
    if ([string]::IsNullOrWhiteSpace($settings[$key])) { throw "Set $key in .env first." }
}
$apiPort = if ($settings.DEV_API_PORT) { [int]$settings.DEV_API_PORT } else { 8081 }
$webPort = if ($settings.DEV_WEB_PORT) { [int]$settings.DEV_WEB_PORT } else { 5173 }
$apiUrl = "http://127.0.0.1:$apiPort"
$webUrl = "http://127.0.0.1:$webPort"

New-Item -ItemType Directory -Path $logs -Force | Out-Null
Write-Host 'Starting PostgreSQL...'
$postgres = Invoke-Docker ps -a --filter 'name=^/hrms-postgres$' --format '{{.Names}}'
if ($postgres -eq 'hrms-postgres') {
    Invoke-Docker start hrms-postgres | Out-Null
} else {
    Invoke-Docker compose @compose up -d postgres
}
Wait-Ready 'PostgreSQL' {
    & docker exec hrms-postgres pg_isready -h 127.0.0.1 *> $null
    return $LASTEXITCODE -eq 0
} 45 $null

$webRunning = Test-Web $webUrl
if (!$webRunning -and !(Test-Api $apiUrl)) {
    Assert-PortFree $apiPort
    foreach ($key in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET',
            'JWT_EXPIRATION', 'BIOMETRIC_ENC_KEY', 'BIOMETRIC_KEY_VERSION',
            'FACE_SERVICE_URL', 'FACE_SERVICE_API_KEY', 'FLYWAY_ADMIN_EMAIL',
            'FLYWAY_ADMIN_PASSWORD_HASH', 'FLYWAY_SEED_LOCATION', 'API_DOCS_ENABLED',
            'APP_FRONTEND_BASE_URL', 'APP_CORS_ALLOWED_ORIGINS')) {
        if ($settings.ContainsKey($key)) {
            [System.Environment]::SetEnvironmentVariable($key, $settings[$key], 'Process')
        }
    }
    $env:SERVER_PORT = [string]$apiPort
    $env:SERVER_ADDRESS = '127.0.0.1'
    $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Duser.timezone=Asia/Ho_Chi_Minh".Trim()
    if (!$env:APP_FRONTEND_BASE_URL) { $env:APP_FRONTEND_BASE_URL = "http://localhost:$webPort" }
    if (!$env:APP_CORS_ALLOWED_ORIGINS) { $env:APP_CORS_ALLOWED_ORIGINS = $env:APP_FRONTEND_BASE_URL }
    Write-Host 'Starting Spring Boot...'
    $api = Start-Logged 'api' $apiDir 'mvnw.cmd spring-boot:run'
    Wait-Ready 'Spring Boot' { Test-Api $apiUrl } 240 $api
}

if (!$webRunning) {
    Assert-PortFree $webPort
    if (!(Test-Path -LiteralPath (Join-Path $webDir 'node_modules/vite/bin/vite.js'))) {
        Write-Host 'Installing web dependencies...'
        Push-Location $webDir
        try {
            & npm.cmd ci
            if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }
        } finally {
            Pop-Location
        }
    }
    $env:VITE_USE_MOCK = 'false'
    $env:VITE_API_BASE_URL = $apiUrl
    Write-Host 'Starting Vite...'
    $web = Start-Logged 'web' $webDir "npm.cmd run dev -- --host 127.0.0.1 --port $webPort --strictPort"
    Wait-Ready 'Vite' { Test-Web $webUrl } 60 $web
}

Write-Host "Web: http://localhost:$webPort/login"
Write-Host "API via Vite: http://localhost:$webPort/api"
Write-Host "Logs: $logs"
