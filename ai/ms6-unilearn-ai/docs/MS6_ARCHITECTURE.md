# MS6 Architecture — Current Checkout

**Status date:** 2026-12-31. This describes repository code and configuration; it is not a claim that all services are currently running.

## Service map

```mermaid
flowchart LR
    Student[Student / API client] -->|Bearer JWT + HTTP| Gateway[Spring API Gateway]
    Gateway -->|/api/ai/v1/** rewrites to /api/v1/**| API[MS6 FastAPI :8086]
    Student -->|Direct Swagger :8086/docs| API
    API -->|JWKS / issuer validation| KC[Keycloak]
    API -->|Synchronous GET: catalog, enrollment, lessons| MS1[MS1 Courses :8081]
    API -->|SQLAlchemy| PG[(MS6 PostgreSQL)]
    API -->|Persistent task + publisher confirm| Rabbit[(RabbitMQ)]
    Rabbit -->|Task queue| Worker[MS6 async consumer]
    Worker -->|Status/result commit| PG
    Rabbit --> Retry[Retry queue / TTL]
    Retry -->|Dead-letter back to task queue| Rabbit
    Rabbit --> DLQ[Dead-letter queue]
    Eureka[Eureka :8761] -. optional discovery .-> API
    Gateway -. service discovery .-> Eureka
```

## Component responsibilities

- **FastAPI routers:** health/readiness, profiles, recommendations, assistant, synchronous analyses/history, asynchronous task submission/status, and learning paths.
- **Pydantic schemas:** validate request bounds and response shapes; OpenAPI includes bearer security and examples.
- **Security dependency:** validates RS256 JWTs with configured JWKS and issuer, then extracts subject/realm roles. Student routes admit `STUDENT` or `ADMIN`.
- **SQLAlchemy repositories/services:** persist owner-keyed profiles, paths/steps, analysis history and asynchronous tasks. Path steps cascade with path deletion.
- **MS1 clients:** use typed JSON GET requests, forward the caller bearer and use a five-second request timeout. Optional Eureka resolution targets service ID `MS1-COURSES`, with a configured URL fallback.
- **RabbitMQ broker/worker:** declare durable task/retry/DLQ topology, publish persistent versioned messages with confirms, consume and ACK successful work, retry transient failures, and route invalid/exhausted messages to DLQ.
- **AI/domain services:** calculate explainable profile-to-course relevance, lesson-based cited answers with optional OpenAI-compatible generation, descriptive student-submitted performance summaries, heuristic risk indicators and personalized learning paths.
- **Alembic:** migrations `0001` through `0005` cover profiles, preferences, paths, analysis records and async tasks.

## Communication paths

```mermaid
sequenceDiagram
    participant C as Client
    participant A as MS6 API
    participant D as PostgreSQL
    participant R as RabbitMQ
    participant W as MS6 Worker
    C->>A: POST /api/v1/analysis/tasks/{type} + bearer
    A->>D: Insert queued task
    A->>R: Publish persistent task message
    R-->>A: Publisher confirm
    A-->>C: 202 + task status URL
    R->>W: Deliver task
    W->>D: Load task, compute, store result/status
    W-->>R: ACK on success
    C->>A: GET status URL + same owner bearer
    A->>D: Read task scoped by subject
    A-->>C: status/result or 404
```

MS6 → MS1 calls are synchronous REST and wait for MS1. No MS1 → MS6 RabbitMQ producer/consumer path was found. RabbitMQ is used for MS6’s own longer-running analyses.

## Reliability and security boundaries

- The broker uses durable exchanges/queues, persistent messages, mandatory publisher confirms, TTL retry and DLQ routing.
- The database commit happens before RabbitMQ publication. There is no transactional outbox, so a process failure between commit and publish can leave a queued row without a message.
- Terminal tasks ignore duplicate delivery. Ownership checks scope reads by authenticated subject.
- User-submitted assessment data is marked unverified against MS2. Risk is advisory, not a calibrated probability.
- JWT audience checking is explicitly disabled in the current decoder; deployment policy should assess this.
- The current local tests use SQLite memory/mocks. Live Keycloak, current PostgreSQL/RabbitMQ runtime and live Gateway flow remain unverified.
