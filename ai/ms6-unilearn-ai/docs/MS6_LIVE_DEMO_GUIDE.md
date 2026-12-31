# MS6 Live Demo Guide — Provisional Scenarios

**Important:** These are implementation-driven scenarios, not confirmed professor-requested scenarios. Blackboard and the original professor email have not been accessed. Replace or reorder them after the official scenario list is supplied. No live demonstration is claimed as passed.

## Demo prerequisites

### Direct API documentation

- Direct MS6 Swagger: `http://localhost:8086/docs`
- Gateway Swagger: `http://localhost:8080/api/ai/v1/docs` (new MS6 route; live Gateway path not yet verified)
- Direct liveness: `GET http://localhost:8086/health`
- Readiness: `GET http://localhost:8086/health/ready`

For authenticated scenarios use an existing valid student token supplied locally. Never paste it into a command, transcript or chat. The development synthetic mode bypasses Keycloak and uses in-memory SQLite, but it does not establish real authentication or real RabbitMQ/PostgreSQL behavior.

## Provisional scenario A — Asynchronous performance analysis

- **Business objective:** summarize student-submitted assessment results.
- **Required services:** MS6, PostgreSQL, RabbitMQ, Keycloak for a real authenticated run. MS1 is not called by this analysis task.
- **Request:** `POST /api/v1/analysis/tasks/performance`, bearer token required, JSON body:

```json
{
  "results": [
    {"course_id": 970001, "course_title": "MS6 isolated integration sample", "assessment_id": "sample-1", "score_percent": 64, "completed_at": "2026-12-29T10:00:00Z"},
    {"course_id": 970001, "course_title": "MS6 isolated integration sample", "assessment_id": "sample-2", "score_percent": 82, "completed_at": "2026-12-30T10:00:00Z"}
  ]
}
```

- **Expected:** `202 Accepted`, `status=queued`, task ID and status URL; poll the returned URL until `succeeded`. Result includes a performance summary such as `average_score`; completed task is stored in PostgreSQL. RabbitMQ accepts and consumes one message; the task queue should settle to zero ready/unacknowledged messages.
- **Explain:** API persists a task, publishes a versioned message, and returns before processing completes.
- **Failure cases:** malformed/empty results → `422`; invalid token → `401`; missing task/other student → `404`; unavailable RabbitMQ → `503` and a failed task record.

## Provisional scenario B — Failure-risk analysis

- **Business objective:** show explainable advisory signals from submitted scores, completion and missed-assessment data.
- **Request:** `POST /api/v1/analysis/tasks/failure-risk` with the two result entries above plus `"completion_ratio": 0.75` and `"missed_assessments": 0`.
- **Expected:** `202`, then `succeeded` with `risk_score`, `risk_level` and signals. It is a configurable heuristic indicator, not a calibrated probability or academic decision.
- **Database/broker:** task/request/result persisted in PostgreSQL; one RabbitMQ task consumed.
- **Failure cases:** fewer than two results or invalid ranges → `422`; broker unavailable → `503`.

## Provisional scenario C — Comprehensive task

- **Business objective:** combine the performance summary and risk indicator in one asynchronous job.
- **Request:** `POST /api/v1/analysis/tasks/comprehensive`, same body as failure-risk.
- **Expected:** `202`, then `succeeded` with `performance` and `failure_risk` result sections. PostgreSQL owns status/result; RabbitMQ carries only the task message, not the full business result.

## Provisional scenario D — Ownership isolation

1. Student A submits a task and saves the returned status URL locally.
2. A polls it and receives `200` with its task state/result.
3. Student B requests the same status URL and must receive `404`.
4. Optionally submit a second task as B and verify the reverse direction.

The existing automated test verifies the subject filter with a mocked second identity. Real Keycloak token ownership has not been verified. This scenario requires two already-issued valid student tokens; do not create or reset credentials for the demo.

## Candidate synchronous MS6 scenarios (require MS1)

- Recommendations: `GET /api/v1/recommendations/courses?limit=5` after profile setup; MS6 calls MS1’s published-course and enrollment routes.
- Assistant: `POST /api/v1/assistant/chat` with `course_id`, `question`, and optional `history`; MS6 retrieves MS1 lesson content and returns cited material, optionally grounded by an OpenAI-compatible model.

Both depend on a reachable, authorized MS1 runtime and real course data. They must not be demonstrated as live until that dependency is available. Do not start, rebuild or modify MS1 under this mission.

## Safe execution sequence after approval

1. Confirm Docker, existing isolated project, ports 8090/5434/5675 and external Keycloak reachability.
2. Start only `scripts/Start-IsolatedValidation.ps1`; it builds MS6 and starts isolated tmpfs PostgreSQL/RabbitMQ. It leaves those containers running.
3. Run `scripts/Invoke-IsolatedAsyncWorkflows.ps1` with one existing student token. It checks all three task types, `202`, polling and successful result keys.
4. Perform the two-student ownership check separately with existing tokens.
5. Capture only status codes, safe result field names, task state, attempt count, database row state and queue counts. Redact tokens and credentials.

No command above was run as part of this documentation preparation.
