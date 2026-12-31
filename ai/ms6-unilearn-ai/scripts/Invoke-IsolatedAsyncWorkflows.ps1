[CmdletBinding()]
param(
    [string]$BaseUrl = "http://127.0.0.1:8090"
)

$ErrorActionPreference = "Stop"
$uri = [Uri]$BaseUrl
if ($uri.Scheme -ne "http" -or $uri.Host -notin @("127.0.0.1", "localhost") -or $uri.Port -ne 8090) {
    throw "Refusing to submit tasks anywhere except the isolated API at localhost:8090."
}

$secureToken = Read-Host "Existing student bearer token for the isolated demo (input is hidden; do not include 'Bearer')" -AsSecureString
if ($null -eq $secureToken -or $secureToken.Length -eq 0) {
    throw "No token was entered; no request was sent."
}
$tokenPointer = [IntPtr]::Zero
$token = $null
try {
    $tokenPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureToken)
    $token = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($tokenPointer)
} finally {
    if ($tokenPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($tokenPointer)
    }
    $secureToken.Dispose()
}
try {
$headers = @{ Authorization = "Bearer $token"; Accept = "application/json" }
try {
    $health = Invoke-RestMethod -Uri "$($uri.AbsoluteUri.TrimEnd('/'))/health/ready" -Headers $headers -TimeoutSec 5
} catch {
    throw "Isolated API readiness failed; token and response body omitted."
}
if ($health.status -ne "ready") { throw "Isolated MS6 is not ready; no task was submitted." }

$rabbit = "unilearn-ms6-isolated-validation-rabbitmq-validation-1"
$rabbitState = (& docker inspect --format "{{.State.Status}}|{{.Config.Image}}" $rabbit 2>$null)
if ($LASTEXITCODE -ne 0 -or $rabbitState -ne "running|rabbitmq:4.1-management") {
    throw "Isolated RabbitMQ container is unavailable; no task was submitted."
}
$queueRows = docker exec $rabbit rabbitmqctl -q list_queues name messages_ready messages_unacknowledged consumers
$taskQueueRow = $queueRows | Where-Object { $_ -match '^unilearn\.ms6\.analysis\.tasks\s' }
if ($taskQueueRow -notmatch '^unilearn\.ms6\.analysis\.tasks\s+0\s+0\s+1$') {
    throw "Expected one isolated consumer and an empty task queue; no task was submitted."
}

$stamp = [DateTimeOffset]::UtcNow
$nonce = [Guid]::NewGuid().ToString("N").Substring(0, 12)
$results = @(
    @{
        course_id = 970001
        course_title = "MS6 isolated integration sample"
        assessment_id = "ms6-isolated-$nonce-1"
        score_percent = 64
        completed_at = $stamp.AddDays(-2).ToString("o")
    },
    @{
        course_id = 970001
        course_title = "MS6 isolated integration sample"
        assessment_id = "ms6-isolated-$nonce-2"
        score_percent = 82
        completed_at = $stamp.AddDays(-1).ToString("o")
    }
)
$workflows = @(
    @{ Name = "Performance"; Path = "/api/v1/analysis/tasks/performance"; Body = @{ results = $results } },
    @{ Name = "Risk"; Path = "/api/v1/analysis/tasks/failure-risk"; Body = @{ results = $results; completion_ratio = 0.75; missed_assessments = 0 } },
    @{ Name = "Combined"; Path = "/api/v1/analysis/tasks/comprehensive"; Body = @{ results = $results; completion_ratio = 0.75; missed_assessments = 0 } }
)

foreach ($workflow in $workflows) {
    $json = $workflow.Body | ConvertTo-Json -Depth 8 -Compress
    try {
        $acceptedResponse = Invoke-WebRequest -Uri "$($uri.AbsoluteUri.TrimEnd('/'))$($workflow.Path)" -Method Post -Headers $headers -ContentType "application/json" -Body $json -TimeoutSec 15 -UseBasicParsing
    } catch {
        $code = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
        throw "$($workflow.Name) submission failed (HTTP $code); response body and request credentials were omitted."
    }
    if ([int]$acceptedResponse.StatusCode -ne 202) { throw "$($workflow.Name) did not return HTTP 202." }
    $accepted = $acceptedResponse.Content | ConvertFrom-Json
    $statusUri = [Uri]::new($uri, [string]$accepted.status_url)

    $task = $null
    for ($attempt = 0; $attempt -lt 90; $attempt++) {
        try {
            $task = Invoke-RestMethod -Uri $statusUri -Headers $headers -TimeoutSec 10
        } catch {
            throw "$($workflow.Name) status polling failed; response body and request credentials were omitted."
        }
        if ($task.status -in @("succeeded", "failed")) { break }
        Start-Sleep -Milliseconds 500
    }
    if ($null -eq $task -or $task.status -notin @("succeeded", "failed")) {
        throw "$($workflow.Name) task did not reach a terminal state within 45 seconds."
    }
    if ($task.status -ne "succeeded") {
        throw "$($workflow.Name) task reached failed status (error code: $($task.error_code))."
    }
    $resultKeys = if ($task.result_data) { (@($task.result_data.PSObject.Properties.Name) -join ",") } else { "none" }
    "PASS $($workflow.Name): accepted HTTP 202, persisted final status '$($task.status)', attempts=$($task.attempt_count), result_keys=$resultKeys"
}

$token = $null
"All three synthetic workflows completed through isolated MS6 API, RabbitMQ, and PostgreSQL. The bearer token was not displayed."
} finally {
    $headers = $null
    $token = $null
}
