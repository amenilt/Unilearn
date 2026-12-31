# MS6 Requirements Compliance — Working Matrix

**Status date:** 2026-12-31  
**Official-source limitation:** Blackboard and Gmail are not connected. Criteria below that come from the user’s mission are labeled as user-provided, not independently verified professor instructions. This matrix must be reconciled against the official course materials before final acceptance.

| Requirement | Source | Current implementation/evidence | Tests | Live status | Gap / priority |
|---|---|---|---|---|---|
| MS6 runs as a separate service on port 8086 | User mission; local Compose and MS6 README | FastAPI app and Dockerfile expose 8086 | Health/API tests | NOT VERIFIED today; Docker unavailable during the 2026-12-30 audit | P0: isolated runtime validation |
| Code/API quality, validation and error responses | User-provided evaluation criterion | Pydantic schemas, typed service clients, explicit HTTP errors, OpenAPI examples | Latest local suite: 93 passed | Unit/TestClient only for this audit | Continue review after official rubric is supplied |
| Swagger/OpenAPI through API Gateway | User-provided evaluation criterion | MS6 now exposes a Gateway-compatible Swagger page/schema at `/api/v1/docs` and `/api/v1/openapi.json`; existing Gateway route rewrites `/api/ai/v1/**` to `/api/v1/**` | Added OpenAPI test; included in 93-pass run | NOT LIVE VERIFIED; Gateway was not running | P0: test at `/api/ai/v1/docs` with live Gateway, Eureka and MS6 |
| Direct Swagger/OpenAPI | Code/README | `/docs` and `/openapi.json` remain available on MS6 | `test_openapi.py` | TestClient verified; runtime unknown | No known code gap |
| Git contribution identifiable | User-provided evaluation criterion; Git | Latest committed MS6 work is `8e1a113 feat(ms6): implement UniLearn AI core MVP`, author field `MedAzizLabidi2024`; subsequent MS6 work remains local/uncommitted | Git history/status inspection | No push/commit in this mission | Review local diff before any future commit |
| Real-time scenarios requested by professor | Official scenario list unavailable | Candidate MS6 capabilities include profile, assistant, recommendations, analysis, async tasks and paths | Unit tests cover these routes | Exact official scenarios and live results UNKNOWN | BLOCKED on Blackboard/email materials |
| PostgreSQL persistence and migrations | User mission; code | SQLAlchemy models and Alembic revisions `0001`–`0005`; separate MS6 database configuration | SQLite in-memory tests; earlier reports record PostgreSQL task persistence | Current PostgreSQL runtime UNKNOWN | P1: isolated PostgreSQL and persistence validation |
| RabbitMQ async processing | User mission; code | Persistent publish, confirms, consumer, ACK/NACK, bounded retry, TTL and DLQ | Broker/processor/API mock tests; prior report records real-broker tests | 93 local tests passed; today’s broker runtime UNKNOWN | P0: isolated API → Rabbit → PostgreSQL run |
| Three async task types | Code and existing validation report | `performance`, `failure_risk`, `comprehensive` | `test_async_analysis.py` | Earlier report has live evidence; latest 15 Dec isolated checkpoint did not submit API tasks | P0: repeat authenticated live workflow |
| JWT authentication and task ownership | User mission; code | RS256/JWKS, issuer, expiry and subject checks; owner-filtered reads | Signed-token and mocked-identity tests | Keycloak route/ownership validation NOT VERIFIED; report records a failed follow-up and lost prior sessions | P0: inspect current fixture state and use existing test identities only |
| Synchronous MS6 → MS1 integration | Code and local contract tests | Catalog, enrollment and lesson GET clients with bearer forwarding, timeout, optional Eureka discovery | Contract/mocked tests | Live MS1/Eureka not verified | P1: validate against existing MS1 without changing it |
| MS1 → MS6 RabbitMQ | Prior audit/code inspection | No inbound MS1 event consumer found | No integration test found | NOT IMPLEMENTED as a capability | Requirement UNKNOWN; do not build until official contract confirms it |
| More than one external microservice | Earlier homework report; exact assignment unavailable | MS6 currently calls MS1 | No second-service contract test found | NOT VERIFIED | Requirement UNKNOWN until Blackboard assignment is provided |
| Oral technical defense | User-provided mission | New French Q&A draft describes actual implementation and limitations | Documentation review | Not assessed by professor | P1: incorporate official questions/rubric |
| Originality / educational value | User-provided evaluation criterion | Grounded cited assistant, explainable recommendations/risk, personalized paths, asynchronous analysis | Unit tests and code inspection | No official scenario/live evaluation evidence | P1: align presentation to professor’s criteria |

## Evidence labels

- **IMPLEMENTED** means code exists in the current checkout.
- **TESTED** means a test covers the behavior; the latest local test run was 93 passed in 1.83 seconds on 2026-12-31.
- **LIVE VERIFIED** is reserved for an observed running service/API result. Gateway, Keycloak and current PostgreSQL/RabbitMQ runtime are not live-verified by this mission.
- Official course requirements and professor scenarios remain **UNKNOWN** until Blackboard and email materials are supplied.
