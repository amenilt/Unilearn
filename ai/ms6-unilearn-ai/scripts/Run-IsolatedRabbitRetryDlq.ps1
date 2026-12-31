$ErrorActionPreference = "Stop"
$app = "unilearn-ms6-isolated-validation-ms6-validation-1"
$state = (& docker inspect --format "{{.State.Status}}|{{.Config.Image}}" $app 2>$null)
if ($LASTEXITCODE -ne 0 -or $state -ne "running|unilearn-ms6-ai:isolated-validation") {
    throw "The isolated MS6 validation container is not running; no message was published."
}
$script = Get-Content -LiteralPath (Join-Path $PSScriptRoot "Test-IsolatedRabbitRetryDlq.py") -Raw
$script | & docker exec -i -e MS6_RABBITMQ_HOST=rabbitmq-validation -e MS6_RABBITMQ_PORT=5672 -e MS6_VALIDATION_ISOLATED_BROKER=1 $app python -
if ($LASTEXITCODE -ne 0) { throw "Isolated RabbitMQ retry/DLQ test failed." }
