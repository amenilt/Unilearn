# MS6 Final Individual Evaluation Checklist

**Status date:** 2026-12-31 (final validation pass)  
**Official-source caveat:** Blackboard and Gmail have not been accessed. Exact professor scenarios, deadlines and rubric wording remain UNKNOWN.  
**Detailed evidence:** `docs/MS6_FINAL_VALIDATION_REPORT.md`.

| Criterion | Evidence in checkout / observed run | State | Remaining action |
|---|---|---|---|
| MS6 service implementation | FastAPI app, Dockerfile, port 8086; current source built as `unilearn-ms6-ai:final-validation` and ran ready on temporary validation container | LIVE VERIFIED (new image) | Existing Compose container `unilearn-ms6-ai-1` still runs older `latest` image; rebuild/recreate separately only with approval |
| Code/API quality | Pydantic schemas, typed clients, error responses, dependencies; final suite `94 passed, 0 failed, 0 skipped in 2.01s` | TESTED | Reconcile with official rubric |
| Direct Swagger/OpenAPI | `/docs`, `/openapi.json` (old image); `/api/v1/docs` and `/api/v1/openapi.json` returned `200` on new image | LIVE VERIFIED (new image) | None |
| Documentation through API Gateway | Gateway `GET /api/ai/v1/docs` `200`; `/api/ai/v1/openapi.json` `200` (OpenAPI 3.1.0, server `/api/ai`, 20 paths, `HTTPBearer`) | LIVE VERIFIED (Gateway port 18080) | Use port 18080 in this environment; 8080 is occupied by another app |
| PostgreSQL persistence | Readiness `database: ok`; Alembic `0005_async_analysis_tasks`; 6 public tables; profile PUT/GET/DELETE persisted through Gateway | LIVE VERIFIED for readiness + profile CRUD | Async task persistence live is blocked before queueing by missing MS1 |
| RabbitMQ asynchronous processing | Readiness `rabbitmq: ok`; broker/retry/DLQ tests pass; historical isolated broker evidence exists | PARTIAL — readiness and unit/historical tests verified | Live API -> RabbitMQ -> PostgreSQL blocked: async POST returns `502` because MS1 enrollment verification is unavailable |
| Keycloak authentication | Real Keycloak JWTs (temporary STUDENT users, `sub` present, expected issuer): no token `401`; profile PUT/GET `200`; second user `404` | LIVE VERIFIED | Temporary users deleted; realm back to original 2 users. Async task ownership live still blocked by MS1 |
| Task ownership | Subject-scoped repository and simulated second-student `404` tests | TESTED in TestClient | Live two-student async ownership not executable while async POST is blocked by MS1 |
| MS6 -> MS1 synchronous flow | Catalog/enrollment/content clients and contract tests; live recommendations and async performance returned `502` with MS1 absent | BLOCKED LIVE | Start/validate against existing MS1 only with explicit approval; do not change MS1 |
| MS6 -> MS2 quiz insights | Recommendations/assistant call `/api/quizzes/insights/me`; unit tests use fakes and assert forwarded bearer/courseId/study guidance | TESTED with doubles | MS2 absent; live MS2 calls not exercised |
| MS1 -> MS6 Rabbit flow | No code found | NOT IMPLEMENTED | Requirement UNKNOWN; wait for official contract |
| Professor's exact real-time scenarios | Source materials unavailable | UNKNOWN | Provide Blackboard instructions/email thread |
| Contribution | Commit `f0c353a` (`feat(unilearn): publish MS6 AI and MS2 Quiz integration`) pushed earlier; this pass only updates 3 MS6 test files and MS6 docs | EVIDENCE EXISTS | No commit/push made in this pass |
| Technical question responses | Updated French Q&A draft in `docs/MS6_SOUTENANCE_QA.md` | PREPARED | Add exact professor questions after email/Blackboard review |
| Added educational value | Cited assistant, explainable ranking/risk, learning paths, five async task types | IMPLEMENTED / TESTED | Live full flows depend on MS1/MS2; align presentation to official rubric |

## Before the individual demonstration

- [x] Record current test baseline and final result (`11 failed / 83 passed` -> `94 passed, 0 failed, 0 skipped`).
- [x] Build current MS6 image safely in a separate tag without touching existing containers (`unilearn-ms6-ai:final-validation`).
- [x] Verify health/readiness, Gateway Swagger/OpenAPI, real Keycloak auth and profile isolation through a live Gateway.
- [x] Confirm temporary validation users/profiles were deleted and existing Compose container remained healthy/untouched.
- [ ] Provide the Blackboard project materials, latest announcements, evaluation rubric and original professor email thread.
- [ ] Confirm the exact professor-requested live scenarios and expected outcomes.
- [ ] Decide whether to rebuild/recreate the default MS6 container and enable Eureka for the final demo environment.
- [ ] If MS1/MS2 can be made available without violating scope, validate recommendations, assistant, and async API -> RabbitMQ -> PostgreSQL live.
- [ ] Use only pre-existing valid student tokens for the actual demo; never paste tokens into chat/slides.
- [ ] Rehearse limitations honestly: MS1/MS2 live blockers, no MS1 -> MS6 Rabbit path, no transactional outbox, and submitted scores are not verified against MS2.

No official scenario or full cross-service live demonstration is marked complete without source or runtime evidence.
