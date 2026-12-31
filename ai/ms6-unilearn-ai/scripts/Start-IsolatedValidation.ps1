[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
$serviceRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$composeFile = Join-Path $serviceRoot "docker-compose.isolated-validation.yml"
$projectName = "unilearn-ms6-isolated-validation"
$ports = @(5434, 5675, 8090)
$environmentNames = @(
    "MS6_VALIDATION_DB_PASSWORD",
    "MS6_VALIDATION_RABBITMQ_PASSWORD",
    "MS6_VALIDATION_API_PORT",
    "MS6_VALIDATION_POSTGRES_PORT",
    "MS6_VALIDATION_AMQP_PORT",
    "MS6_RABBITMQ_HOST",
    "MS6_RABBITMQ_PORT",
    "MS6_RABBITMQ_USER",
    "MS6_RABBITMQ_PASSWORD",
    "MS6_RABBITMQ_VIRTUAL_HOST"
)
$previousEnvironment = @{}

function New-RandomSecret {
    $bytes = [byte[]]::new(48)
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    return [Convert]::ToBase64String($bytes).TrimEnd("=").Replace("+", "-").Replace("/", "_")
}

foreach ($name in $environmentNames) {
    $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, "Process")
}

try {
    $existing = docker ps -a --filter "label=com.docker.compose.project=$projectName" -q
    if ($LASTEXITCODE -ne 0) { throw "Docker is unavailable; no validation resources were created." }
    if ($existing) {
        throw "An isolated validation project already exists. Inspect it first; this script will not recreate it."
    }

    foreach ($port in $ports) {
        $listeners = Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue
        if (@($listeners).Count -gt 0) { throw "Local port $port is already in use; no resources were created." }
    }

    $env:MS6_VALIDATION_DB_PASSWORD = New-RandomSecret
    $env:MS6_VALIDATION_RABBITMQ_PASSWORD = New-RandomSecret
    $env:MS6_VALIDATION_API_PORT = "8090"
    $env:MS6_VALIDATION_POSTGRES_PORT = "5434"
    $env:MS6_VALIDATION_AMQP_PORT = "5675"

    $composeArgs = @(
        "--project-name", $projectName,
        "--project-directory", $serviceRoot,
        "--file", $composeFile
    )
    & docker compose @composeArgs config --quiet
    if ($LASTEXITCODE -ne 0) { throw "Isolated Compose configuration validation failed." }

    & docker compose @composeArgs up --build --detach
    if ($LASTEXITCODE -ne 0) { throw "Isolated validation stack did not start; resources were not removed." }

    $services = @("rabbitmq-validation", "postgres-validation", "ms6-validation")
    $healthy = $false
    for ($attempt = 0; $attempt -lt 120; $attempt++) {
        $allHealthy = $true
        foreach ($service in $services) {
            $container = (& docker compose @composeArgs ps -q $service).Trim()
            if (-not $container) { $allHealthy = $false; continue }
            $state = (& docker inspect --format "{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}" $container).Trim()
            if ($state -eq "exited" -or $state -eq "unhealthy") {
                throw "Isolated service '$service' is $state; inspect its logs before retrying."
            }
            if ($state -ne "healthy") { $allHealthy = $false }
        }
        if ($allHealthy) { $healthy = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $healthy) { throw "Isolated services did not become healthy within four minutes." }

    $rabbit = (& docker compose @composeArgs ps -q rabbitmq-validation).Trim()
    $postgres = (& docker compose @composeArgs ps -q postgres-validation).Trim()
    $queueState = docker exec $rabbit rabbitmqctl list_queues name durable messages_ready messages_unacknowledged consumers arguments
    $queueState
    $taskQueue = $queueState | Where-Object { $_ -match "^unilearn\.ms6\.analysis\.tasks\s" }
    if ($taskQueue -notmatch "true\s+0\s+0\s+1\s+" -and $taskQueue -notmatch "true\s+0\s+0\s+1\s*$") {
        throw "Expected one isolated MS6 consumer with no queued or unacknowledged task messages."
    }

    $dbCheck = docker exec $postgres psql -U ms6_validation -d ms6_validation -Atqc "SELECT 1;"
    if ($LASTEXITCODE -ne 0 -or $dbCheck.Trim() -ne "1") { throw "Read-only SQL check failed on isolated PostgreSQL." }
    "PostgreSQL isolated SELECT 1: PASS"

    & (Join-Path $PSScriptRoot "Run-IsolatedRabbitRetryDlq.ps1")
    if ($LASTEXITCODE -ne 0) { throw "Isolated RabbitMQ retry/DLQ test failed." }

    $ready = Invoke-RestMethod -Uri "http://127.0.0.1:8090/health/ready" -TimeoutSec 5
    "MS6 isolated API readiness: $($ready.status)"
    "Async API submission is opt-in. Invoke Invoke-IsolatedAsyncWorkflows.ps1 when an existing student bearer token is available; its prompt hides input."
    "Isolated demo API: http://127.0.0.1:8090"
    "RabbitMQ and PostgreSQL data use tmpfs; services remain running and no cleanup command was run."
} finally {
    foreach ($name in $environmentNames) {
        $oldValue = $previousEnvironment[$name]
        if ($null -eq $oldValue) {
            Remove-Item "Env:$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $oldValue, "Process")
        }
    }
}
